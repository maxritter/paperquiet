package net.maxritter.paperquiet

import kotlin.math.abs

data class ScrollEvent(
    val pkg: String,
    val at: Long,
    val scrollX: Int = -1,
    val scrollY: Int = -1,
    val deltaX: Int = -1,
    val deltaY: Int = -1,
    val fromIndex: Int = -1,
    val toIndex: Int = -1,
    val itemCount: Int = -1,
    val className: String = "",
    val windowHeight: Int = 2000,
) {
    internal val hasDeltaX: Boolean
        get() = deltaX != 0 && deltaX != -1

    internal val hasDeltaY: Boolean
        get() = deltaY != 0 && deltaY != -1

    internal fun isIgnoredContainer(): Boolean =
        className.contains("HorizontalScrollView", ignoreCase = true) ||
            className.contains("ViewPager", ignoreCase = true) ||
            itemCount in 1..5

    internal fun isHorizontalDelta(): Boolean =
        hasDeltaX && abs(deltaX) > (if (hasDeltaY) abs(deltaY) else 0)
}

internal class ScrollAxisState {
    private var lastX = -1
    private var lastY = -1
    private var lastIndex = -1
    private var lastUnknown = -1L

    fun reset() {
        lastX = -1
        lastY = -1
        lastIndex = -1
        lastUnknown = -1L
    }

    fun isHorizontal(event: ScrollEvent): Boolean {
        if (event.isHorizontalDelta()) {
            if (event.scrollX >= 0) lastX = event.scrollX
            return true
        }
        if (event.scrollX < 0) return false
        val dxCoord = if (lastX >= 0) abs(event.scrollX - lastX) else 0
        val dyCoord = if (event.scrollY >= 0 && lastY >= 0) abs(event.scrollY - lastY) else 0
        lastX = event.scrollX
        if (dxCoord > 0 && dxCoord > dyCoord) {
            if (event.scrollY >= 0) lastY = event.scrollY
            return true
        }
        return false
    }

    fun measureCoordinates(event: ScrollEvent, height: Int): Float? {
        if (event.scrollY < 0 || (event.scrollY == 0 && event.hasDeltaY)) return null
        val prev = lastY
        lastY = event.scrollY
        return if (prev >= 0) (event.scrollY.toLong() - prev).toFloat() / height else null
    }

    fun measureItems(event: ScrollEvent): Float? {
        if (event.fromIndex < 0) return null
        val prev = lastIndex
        lastIndex = event.fromIndex
        if (prev < 0) return null
        val visible = (event.toIndex - event.fromIndex + 1).coerceAtLeast(1)
        return (event.fromIndex - prev).toFloat() / visible
    }

    fun measureFallbackPulse(event: ScrollEvent): Float? {
        if (event.scrollY >= 0 || event.fromIndex >= 0 || event.hasDeltaY) return null
        if (lastUnknown >= 0 && event.at - lastUnknown <= 580L) return null
        lastUnknown = event.at
        return 0.45f
    }
}
