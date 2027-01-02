package net.maxritter.paperquiet

/**
 * Time-based vertical doom-scroll detector with calm-restore hysteresis.
 *
 * - Ignores horizontal scrolling (ViewPager / HorizontalScrollView / deltaX > deltaY)
 * - Ignores tiny finite lists (itemCount in 1..5)
 * - Separates coordinate, delta, item, and fallback pulse streams so alternating events never double-count
 * - Triggers grayscale only after sustained vertical scrolling lasts at least `triggerAfterMs`
 *   (default 30 seconds, configurable to 30 s / 1 / 2 / 5 / 10 minutes) with real vertical movement
 * - Resets the scroll session if the user stops scrolling for `CALM_RESET_MS` (25 s) before triggering
 * - Restores color automatically after `CALM_RESET_MS` (25 s) without meaningful vertical scrolling
 *   (and ignores synthetic fallback ticks on apps that report real coordinates/deltas so color always returns),
 *   or immediately on `reset()` (leaving app / locking screen).
 */
class DoomScrollDetector {
    companion object {
        const val DEFAULT_TRIGGER_AFTER_MS = DEFAULT_DOOM_GRAY_SECONDS * 1_000L
        const val MIN_SESSION_SCREENS = 4.0f
        const val MIN_SESSION_MOVES = 4
        const val MOVE_GAP_MS = 400L
        const val MIN_MOVE_SCREENS = 0.20f
        const val ACTIVE_KEEPALIVE_SCREENS = 0.20f
        const val FALLBACK_KEEPALIVE_GAP_MS = 1_500L
        const val HOLD_MS = 10_000L
        const val CALM_RESET_MS = 25_000L
    }

    private class StreamCounter {
        var screens = 0f
        var moves = 0
        var lastMoveAt = Long.MIN_VALUE

        fun clear() {
            screens = 0f
            moves = 0
            lastMoveAt = Long.MIN_VALUE
        }

        fun record(at: Long, delta: Float) {
            if (delta <= 0f) return
            val clamped = delta.coerceAtMost(1.25f)
            screens += clamped
            val gapOk = lastMoveAt == Long.MIN_VALUE || at - lastMoveAt >= MOVE_GAP_MS
            if (clamped >= MIN_MOVE_SCREENS && gapOk) {
                moves++
                lastMoveAt = at
            }
        }
    }

    private val coordinates = StreamCounter()
    private val deltas = StreamCounter()
    private val items = StreamCounter()
    private val pulses = StreamCounter()
    private val counters = listOf(coordinates, deltas, items, pulses)
    private val axis = ScrollAxisState()

    private var owner = ""
    private var lastTime = Long.MIN_VALUE
    private var sessionStartAt = Long.MIN_VALUE
    private var lastMeaningfulScrollAt = Long.MIN_VALUE
    private var lastKeepaliveAt = Long.MIN_VALUE
    private var sawExplicitStream = false

    var active: Boolean = false
        private set

    private var triggeredAt = Long.MIN_VALUE

    fun reset() {
        clearSession()
        axis.reset()
        owner = ""
        lastTime = Long.MIN_VALUE
        active = false
        triggeredAt = Long.MIN_VALUE
    }

    private fun clearSession() {
        counters.forEach { it.clear() }
        sessionStartAt = Long.MIN_VALUE
        lastMeaningfulScrollAt = Long.MIN_VALUE
        lastKeepaliveAt = Long.MIN_VALUE
        sawExplicitStream = false
    }

    private fun gapElapsed(since: Long, at: Long, gapMs: Long): Boolean =
        since == Long.MIN_VALUE || at - since >= gapMs

    fun checkCalm(now: Long): Boolean {
        if (!active) return false
        if (now < triggeredAt || now - triggeredAt < HOLD_MS) return true
        if (now - lastMeaningfulScrollAt >= CALM_RESET_MS) {
            reset()
            return false
        }
        return true
    }

    fun nextCalmDelay(now: Long): Long? {
        if (!active) return null
        val target = maxOf(triggeredAt + HOLD_MS, lastMeaningfulScrollAt + CALM_RESET_MS)
        return (target - now).coerceAtLeast(1L)
    }

    fun onScroll(event: ScrollEvent, triggerAfterMs: Long = DEFAULT_TRIGGER_AFTER_MS): Boolean {
        syncSession(event.pkg, event.at)
        if (event.isIgnoredContainer() || axis.isHorizontal(event)) return active

        lastTime = event.at
        val (explicitVertical, fallbackVertical) = measureVertical(event)
        return settle(event.at, explicitVertical, fallbackVertical, triggerAfterMs.coerceAtLeast(1_000L))
    }

    private fun syncSession(pkg: String, at: Long) {
        val expiredIdle =
            sessionStartAt != Long.MIN_VALUE && at - lastMeaningfulScrollAt >= CALM_RESET_MS
        when {
            owner != pkg || (lastTime != Long.MIN_VALUE && at < lastTime) -> reset()
            active -> checkCalm(at)
            expiredIdle -> {
                clearSession()
                axis.reset()
            }
        }
        owner = pkg
    }

    private fun recordExplicit(counter: StreamCounter, at: Long, delta: Float?): Float {
        if (delta == null) return 0f
        sawExplicitStream = true
        counter.record(at, delta)
        return delta.coerceAtLeast(0f)
    }

    private fun measureVertical(event: ScrollEvent): Pair<Float, Float> {
        val height = event.windowHeight.coerceAtLeast(1)
        val deltaY = if (event.hasDeltaY) event.deltaY.toFloat() / height else null
        val explicitVertical = maxOf(
            recordExplicit(coordinates, event.at, axis.measureCoordinates(event, height)),
            recordExplicit(deltas, event.at, deltaY),
            recordExplicit(items, event.at, axis.measureItems(event)),
        )
        val fallbackVertical = axis.measureFallbackPulse(event) ?: 0f
        if (!sawExplicitStream) pulses.record(event.at, fallbackVertical)
        return explicitVertical to fallbackVertical
    }

    private fun updateActiveKeepalive(at: Long, explicitVertical: Float, fallbackVertical: Float) {
        val signal = if (sawExplicitStream) explicitVertical else fallbackVertical
        val minGap = if (sawExplicitStream) MOVE_GAP_MS else FALLBACK_KEEPALIVE_GAP_MS
        if (signal >= ACTIVE_KEEPALIVE_SCREENS && gapElapsed(lastKeepaliveAt, at, minGap)) {
            lastMeaningfulScrollAt = at
            lastKeepaliveAt = at
        }
    }

    private fun settle(
        at: Long,
        explicitVertical: Float,
        fallbackVertical: Float,
        triggerAfterMs: Long,
    ): Boolean {
        if (active) {
            updateActiveKeepalive(at, explicitVertical, fallbackVertical)
            return true
        }

        val signal = if (sawExplicitStream) explicitVertical else fallbackVertical
        val threshold = if (sawExplicitStream) 0.12f else 0.20f
        if (signal < threshold) return false

        if (sessionStartAt == Long.MIN_VALUE) sessionStartAt = at
        lastMeaningfulScrollAt = at

        val scrolledEnough =
            counters.maxOf { it.screens } >= MIN_SESSION_SCREENS ||
                counters.maxOf { it.moves } >= MIN_SESSION_MOVES
        if (at - sessionStartAt < triggerAfterMs || !scrolledEnough) return false

        active = true
        triggeredAt = at
        lastKeepaliveAt = at
        return true
    }
}
