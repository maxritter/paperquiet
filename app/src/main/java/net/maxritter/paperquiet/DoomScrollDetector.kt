package net.maxritter.paperquiet

/**
 * Time-based vertical doom-scroll detector with calm-restore hysteresis.
 *
 * - Ignores horizontal scrolling (ViewPager / HorizontalScrollView / deltaX > deltaY)
 * - Ignores tiny finite lists (itemCount in 1..5)
 * - Separates coordinate, delta, item, and fallback pulse streams so alternating events never double-count
 * - Triggers grayscale only after sustained vertical scrolling lasts at least `triggerAfterMs`
 *   (default 2 minutes, configurable to 1/2/5/10 minutes) with real vertical movement
 * - Resets the scroll session if the user stops scrolling for `CALM_RESET_MS` (25 s) before triggering
 * - Restores color automatically after `CALM_RESET_MS` (25 s) without meaningful vertical scrolling
 *   (and ignores synthetic fallback ticks on apps that report real coordinates/deltas so color always returns),
 *   or immediately on `reset()` (leaving app / locking screen).
 */
class DoomScrollDetector {
    companion object {
        const val DEFAULT_TRIGGER_AFTER_MS = DEFAULT_DOOM_GRAY_MINUTES * 60_000L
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
        coordinates.clear()
        deltas.clear()
        items.clear()
        pulses.clear()
        sessionStartAt = Long.MIN_VALUE
        lastMeaningfulScrollAt = Long.MIN_VALUE
        lastKeepaliveAt = Long.MIN_VALUE
        sawExplicitStream = false
    }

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
        if (owner != pkg || (lastTime != Long.MIN_VALUE && at < lastTime)) {
            reset()
        } else if (active) {
            checkCalm(at)
        } else if (
            sessionStartAt != Long.MIN_VALUE &&
                at - lastMeaningfulScrollAt >= CALM_RESET_MS
        ) {
            clearSession()
            axis.reset()
        }
        owner = pkg
    }

    private fun measureVertical(event: ScrollEvent): Pair<Float, Float> {
        val height = event.windowHeight.coerceAtLeast(1)
        var explicitVertical = 0f
        var fallbackVertical = 0f

        axis.measureCoordinates(event, height)?.let { delta ->
            sawExplicitStream = true
            if (delta > 0f) {
                explicitVertical = maxOf(explicitVertical, delta)
                coordinates.record(event.at, delta)
            }
        }
        if (event.hasDeltaY) {
            sawExplicitStream = true
            val delta = event.deltaY.toFloat() / height
            if (delta > 0f) {
                explicitVertical = maxOf(explicitVertical, delta)
                deltas.record(event.at, delta)
            }
        }
        axis.measureItems(event)?.let { delta ->
            sawExplicitStream = true
            if (delta > 0f) {
                explicitVertical = maxOf(explicitVertical, delta)
                items.record(event.at, delta)
            }
        }
        axis.measureFallbackPulse(event)?.let { delta ->
            fallbackVertical = maxOf(fallbackVertical, delta)
            if (!sawExplicitStream) pulses.record(event.at, delta)
        }

        return explicitVertical to fallbackVertical
    }

    private fun settle(
        at: Long,
        explicitVertical: Float,
        fallbackVertical: Float,
        triggerAfterMs: Long,
    ): Boolean {
        if (active) {
            val realKeepalive =
                explicitVertical >= ACTIVE_KEEPALIVE_SCREENS &&
                    (lastKeepaliveAt == Long.MIN_VALUE || at - lastKeepaliveAt >= MOVE_GAP_MS)
            val fallbackKeepalive =
                !sawExplicitStream &&
                    fallbackVertical >= ACTIVE_KEEPALIVE_SCREENS &&
                    (lastKeepaliveAt == Long.MIN_VALUE ||
                        at - lastKeepaliveAt >= FALLBACK_KEEPALIVE_GAP_MS)
            if (realKeepalive || fallbackKeepalive) {
                lastMeaningfulScrollAt = at
                lastKeepaliveAt = at
            }
            return true
        }

        val meaningful =
            explicitVertical >= 0.12f || (!sawExplicitStream && fallbackVertical >= 0.20f)
        if (!meaningful) return false

        if (sessionStartAt == Long.MIN_VALUE) sessionStartAt = at
        lastMeaningfulScrollAt = at

        val maxScreens = maxOf(coordinates.screens, deltas.screens, items.screens, pulses.screens)
        val maxMoves = maxOf(coordinates.moves, deltas.moves, items.moves, pulses.moves)
        val longEnough = at - sessionStartAt >= triggerAfterMs
        val scrolledEnough = maxScreens >= MIN_SESSION_SCREENS || maxMoves >= MIN_SESSION_MOVES

        if (longEnough && scrolledEnough) {
            active = true
            triggeredAt = at
            lastMeaningfulScrollAt = at
            lastKeepaliveAt = at
            return true
        }
        return false
    }
}
