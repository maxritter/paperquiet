package net.maxritter.paperquiet

import java.util.ArrayDeque

internal class ScrollStream {
    private val fast = ArrayDeque<Pair<Long, Float>>()
    private val slow = ArrayDeque<Pair<Long, Float>>()
    private val moves = ArrayDeque<Long>()
    private var lastMoveAt = Long.MIN_VALUE
    private var retreat = 0f

    fun clear() {
        fast.clear()
        slow.clear()
        moves.clear()
        lastMoveAt = Long.MIN_VALUE
        retreat = 0f
    }

    fun add(time: Long, screens: Float): Boolean {
        if (screens < 0f) {
            handleRetreat(-screens)
            return false
        }
        if (screens > 0.025f) retreat = 0f
        pruneExpired(time)
        if (screens <= 0f) return false

        val clamped = screens.coerceAtMost(1.25f)
        fast.addLast(time to clamped)
        slow.addLast(time to clamped)
        recordMove(time, clamped)
        return isTriggered(time)
    }

    private fun handleRetreat(amount: Float) {
        retreat += amount
        if (retreat >= 0.8f) {
            fast.clear()
            retreat = 0f
        }
    }

    private fun pruneExpired(time: Long) {
        while (fast.isNotEmpty() && time - fast.first.first > DoomScrollDetector.FAST_WINDOW_MS) {
            fast.removeFirst()
        }
        while (slow.isNotEmpty() && time - slow.first.first > DoomScrollDetector.SLOW_WINDOW_MS) {
            slow.removeFirst()
        }
        while (moves.isNotEmpty() && time - moves.first > DoomScrollDetector.SLOW_WINDOW_MS) {
            moves.removeFirst()
        }
    }

    private fun recordMove(time: Long, clamped: Float) {
        val enoughDistance = clamped >= DoomScrollDetector.MIN_MOVE_SCREENS
        val enoughGap =
            lastMoveAt == Long.MIN_VALUE || time - lastMoveAt >= DoomScrollDetector.MOVE_GAP_MS
        if (enoughDistance && enoughGap) {
            lastMoveAt = time
            moves.addLast(time)
        }
    }

    private fun isTriggered(time: Long): Boolean {
        val fastTriggered =
            fast.size >= 3 &&
                time - fast.first.first >= 650L &&
                fast.sumOf { it.second.toDouble() } >= DoomScrollDetector.FAST_SCREENS
        val slowDistance =
            slow.size >= 4 &&
                time - slow.first.first >= 3_000L &&
                slow.sumOf { it.second.toDouble() } >= DoomScrollDetector.SLOW_SCREENS
        return fastTriggered || slowDistance || moves.size >= DoomScrollDetector.SLOW_MOVES
    }
}
