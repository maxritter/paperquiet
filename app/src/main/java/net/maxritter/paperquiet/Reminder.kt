package net.maxritter.paperquiet

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.UserManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

internal val BUZZ_INTERVALS = listOf(0, 30, 60, 120, 300, 600)
internal const val DEFAULT_BUZZ_SECONDS = 60
internal const val FOCUS_PAUSE_SHORT_MS = 900_000L
internal const val BUZZ_PAUSE_MS = 3_600_000L
internal const val SESSION_RESET_MS = 120_000L
internal const val RESUME_SETTLE_MS = 20_000L

internal fun Context.isForegroundUser(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) service<UserManager>().isUserForeground
    else true

enum class Pulse(
    private val labelId: Int,
    private val ms: LongArray,
    private val levels: IntArray,
    private val fallbackMs: Long,
) {
    Soft(
        R.string.soft,
        longArrayOf(24, 34, 48, 34),
        intArrayOf(72, 132, 154, 68),
        110L,
    ),
    Clear(
        R.string.clear_feedback,
        longArrayOf(32, 44, 96, 52, 36),
        intArrayOf(96, 174, 216, 142, 62),
        210L,
    );

    val label
        get() = word(labelId)

    fun durations() = ms.copyOf()

    fun amplitudes() = levels.copyOf()

    fun simple(): LongArray = longArrayOf(0L, fallbackMs)

    fun effect(variable: Boolean): VibrationEffect =
        if (variable) VibrationEffect.createWaveform(ms, levels, -1)
        else VibrationEffect.createWaveform(simple(), -1)
}

internal data class PulseConditions(
    val filter: Int,
    val audioMode: Int,
    val currentUser: Boolean,
    val front: Front = Front.Buzz,
    val musicActive: Boolean = false,
    val recordingActive: Boolean = false,
    val paused: Boolean = false,
)

private fun allowsInterruptionFilter(filter: Int): Boolean =
    filter == NotificationManager.INTERRUPTION_FILTER_ALL ||
        filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY

// Always silent on Paperquiet/Quiet apps, during calls, Alarms/Total-silence DND,
// background Android user, 1h pause, and active audio recording.
// Music playback only silences when the active app is Unknown (Accessibility off, not launched from Home).
internal fun allowsPulse(conditions: PulseConditions): Boolean {
    if (!conditions.currentUser || conditions.paused || !conditions.front.counts) return false
    if (conditions.audioMode != AudioManager.MODE_NORMAL) return false
    if (!allowsInterruptionFilter(conditions.filter)) return false
    if (conditions.recordingActive) return false
    return !(conditions.front == Front.Unknown && conditions.musicActive)
}

@Suppress("DEPRECATION")
private fun Context.defaultVibrator(): Vibrator =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) service<VibratorManager>().defaultVibrator
    else service<Vibrator>()

fun PaperApp.playPulse(strength: Pulse, preview: Boolean = false): Boolean {
    if (!preview && !allowsPulse(currentPulseConditions())) return false
    val motor = defaultVibrator()
    if (!motor.hasVibrator()) return false
    val effect = strength.effect(motor.hasAmplitudeControl())
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        motor.vibrate(
            effect,
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
        )
    } else {
        motor.vibrate(effect)
    }
    return true
}

private fun PaperApp.currentPulseConditions(): PulseConditions {
    val audio = service<AudioManager>()
    return PulseConditions(
        filter = service<NotificationManager>().currentInterruptionFilter,
        audioMode = audio.mode,
        currentUser = isForegroundUser(),
        front = currentFront(),
        musicActive = audio.isMusicActive,
        recordingActive = audio.activeRecordingConfigurations.isNotEmpty(),
        paused = focusPaused,
    )
}

/**
 * Elapsed-realtime cadence tracker for Smart Gentle Buzz:
 * - Counts ONLY while unlocked and in a Buzz-eligible app.
 * - Pauses immediately on Home, Quiet apps (Maps, Camera, etc.), or screen lock.
 * - Discards an overdue pulse on pause so returning never fires a 1 ms surprise buzz.
 * - Uses a single continuous absence window across Quiet -> Home -> Lock; resets after 2 min.
 * - Applies a 20 s settle floor when resuming a partially elapsed period.
 */
class ReminderClock {
    private var period = 0L
    private var elapsed = 0L
    private var activeSince = -1L
    private var pausedAt = -1L
    var next = 0L
        private set

    fun reset() {
        period = 0L
        elapsed = 0L
        activeSince = -1L
        pausedAt = -1L
        next = 0L
    }

    fun update(now: Long, seconds: Int, counting: Boolean): Boolean {
        val interval = if (seconds in BUZZ_INTERVALS && seconds > 0) seconds * 1_000L else 0L
        if (interval == 0L) {
            reset()
            return false
        }
        if (period != interval) {
            startPeriod(now, interval, counting)
            return false
        }
        if (!counting) {
            pauseAt(now)
            return false
        }
        return advanceCounting(now)
    }

    private fun startPeriod(now: Long, interval: Long, counting: Boolean) {
        period = interval
        elapsed = 0L
        pausedAt = -1L
        activeSince = if (counting) now else -1L
        next = if (counting) now + interval else 0L
    }

    private fun pauseAt(now: Long) {
        if (activeSince >= 0L) {
            val total = elapsed + (now - activeSince).coerceAtLeast(0L)
            elapsed = if (total >= period) 0L else total
            activeSince = -1L
            pausedAt = now
        } else if (pausedAt >= 0L && now - pausedAt >= SESSION_RESET_MS) {
            elapsed = 0L
        }
        next = 0L
    }

    private fun advanceCounting(now: Long): Boolean {
        if (pausedAt >= 0L) {
            if (now - pausedAt >= SESSION_RESET_MS) {
                elapsed = 0L
            } else {
                val maxResumeElapsed = (period - RESUME_SETTLE_MS).coerceAtLeast(0L)
                elapsed = elapsed.coerceAtMost(maxResumeElapsed)
            }
            pausedAt = -1L
        }
        if (activeSince < 0L) {
            activeSince = now
            next = now + (period - elapsed).coerceAtLeast(1L)
            return false
        }
        val total = elapsed + (now - activeSince).coerceAtLeast(0L)
        if (total < period) {
            next = activeSince + (period - elapsed)
            return false
        }
        elapsed = 0L
        activeSince = now
        next = now + period
        return true
    }
}
