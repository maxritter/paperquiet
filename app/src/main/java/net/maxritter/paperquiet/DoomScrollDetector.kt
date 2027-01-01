package net.maxritter.paperquiet

/**
 * Adaptive vertical doom-scroll detector with two regimes and calm-restore hysteresis.
 *
 * - Ignores horizontal scrolling (ViewPager / HorizontalScrollView / deltaX > deltaY)
 * - Ignores tiny finite lists (itemCount in 1..5)
 * - Separates coordinate, delta, item, and fallback pulse streams so alternating events never double-count
 * - Fast burst regime: >= 4.0 vertical screens in 20 s (>= 3 events, >= 650 ms span)
 * - Sustained feed regime (Reels/Shorts/TikTok): >= 6.0 screens or >= 8 distinct forward moves in 45 s
 *   (tolerating 10-12 s viewing pauses between clips)
 * - Hysteresis: holds grayscale >= 15 s once triggered, restores color after >= 25 s without
 *   meaningful vertical scrolling, or immediately on reset() (leaving app / locking screen).
 */
class DoomScrollDetector {
    companion object {
        const val FAST_WINDOW_MS = 20_000L
        const val SLOW_WINDOW_MS = 45_000L
        const val FAST_SCREENS = 4.0f
        const val SLOW_SCREENS = 6.0f
        const val SLOW_MOVES = 8
        const val MOVE_GAP_MS = 400L
        const val MIN_MOVE_SCREENS = 0.25f
        const val HOLD_MS = 15_000L
        const val CALM_RESET_MS = 25_000L
    }

    private val coordinates = ScrollStream()
    private val deltas = ScrollStream()
    private val items = ScrollStream()
    private val pulses = ScrollStream()
    private val axis = ScrollAxisState()

    private var owner = ""
    private var lastTime = 0L

    var active: Boolean = false
        private set

    private var triggeredAt = 0L
    private var lastMeaningfulScrollAt = 0L

    fun reset() {
        coordinates.clear()
        deltas.clear()
        items.clear()
        pulses.clear()
        axis.reset()
        owner = ""
        lastTime = 0L
        active = false
        triggeredAt = 0L
        lastMeaningfulScrollAt = 0L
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

    fun onScroll(event: ScrollEvent): Boolean {
        syncSession(event.pkg, event.at)
        if (event.isIgnoredContainer() || axis.isHorizontal(event)) return active

        lastTime = event.at
        val (triggered, maxVertical) = measureVertical(event)
        return settle(event.at, triggered, maxVertical)
    }

    private fun syncSession(pkg: String, at: Long) {
        val expired = !active && at - lastTime > CALM_RESET_MS
        if (owner != pkg || at < lastTime || expired || (active && !checkCalm(at))) {
            reset()
        }
        owner = pkg
    }

    private fun measureVertical(event: ScrollEvent): Pair<Boolean, Float> {
        val height = event.windowHeight.coerceAtLeast(1)
        var triggered = false
        var maxVertical = 0f

        fun record(stream: ScrollStream, screens: Float) {
            maxVertical = maxOf(maxVertical, screens)
            if (stream.add(event.at, screens)) triggered = true
        }

        axis.measureCoordinates(event, height)?.let { record(coordinates, it) }
        if (event.hasDeltaY) record(deltas, event.deltaY.toFloat() / height)
        axis.measureItems(event)?.let { record(items, it) }
        axis.measureFallbackPulse(event)?.let { record(pulses, it) }

        return triggered to maxVertical
    }

    private fun settle(at: Long, triggered: Boolean, maxVertical: Float): Boolean {
        if (active) {
            if (maxVertical >= 0.15f) lastMeaningfulScrollAt = at
            return true
        }
        if (triggered) {
            active = true
            triggeredAt = at
            lastMeaningfulScrollAt = at
            return true
        }
        return false
    }
}
