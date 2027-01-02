package net.maxritter.paperquiet

import android.app.KeyguardManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

internal enum class Front(val counts: Boolean) {
    Paperquiet(false),
    Quiet(false),
    Buzz(true),
    Unknown(true),
}

internal data class FrontContext(
    val inLauncher: Boolean,
    val ownPackage: String,
    val guarding: Boolean,
    val visiblePkg: String,
    val launchedPkg: String,
)

internal fun resolveFront(ctx: FrontContext, buzzes: (String) -> Boolean): Front {
    if (ctx.inLauncher || ctx.visiblePkg == ctx.ownPackage) return Front.Paperquiet
    val pkg = if (ctx.guarding) ctx.visiblePkg else ctx.launchedPkg
    if (pkg.isEmpty()) return if (ctx.guarding) Front.Quiet else Front.Unknown
    return if (buzzes(pkg)) Front.Buzz else Front.Quiet
}

internal fun shortDurationSegment(seconds: Int): String =
    when {
        seconds == 0 -> word(R.string.off)
        seconds < 60 -> "${seconds}s"
        else -> "${seconds / 60}m"
    }

internal fun durationAccessibilityLabel(seconds: Int): String =
    when {
        seconds == 0 -> word(R.string.off)
        seconds < 60 -> word(R.string.duration_seconds, seconds)
        seconds == 60 -> word(R.string.duration_one_minute)
        else -> word(R.string.duration_minutes, seconds / 60)
    }

internal fun buzzIntervalLabel(seconds: Int): String =
    when {
        seconds == 0 -> word(R.string.off)
        seconds < 60 -> word(R.string.buzz_every_n_sec, seconds)
        seconds == 60 -> word(R.string.buzz_every_one_min)
        else -> word(R.string.buzz_every_n_min, seconds / 60)
    }

class ReminderTimer(private val app: PaperApp) : Runnable {
    private val clock = ReminderClock()
    private val handler = Handler(Looper.getMainLooper())
    private val power = app.service<PowerManager>()
    private val lock = app.service<KeyguardManager>()

    fun pause() {
        handler.removeCallbacks(this)
        clock.update(SystemClock.elapsedRealtime(), app.reminderSeconds, counting = false)
    }

    fun stop() {
        handler.removeCallbacks(this)
        clock.reset()
    }

    override fun run() {
        handler.removeCallbacks(this)
        if (!canRunReminder()) {
            stop()
            return
        }
        if (handleBuzzPause()) return
        val now = SystemClock.elapsedRealtime()
        val interactive = power.isInteractive
        val locked = lock.isKeyguardLocked
        val counting = interactive && !locked && app.currentFront().counts
        if (clock.update(now, app.reminderSeconds, counting)) {
            app.playPulse(app.reminderPulse)
        }
        when {
            counting && clock.next > 0L ->
                handler.postDelayed(this, (clock.next - now).coerceAtLeast(1L))
            interactive && locked -> handler.postDelayed(this, 1_000L)
        }
    }

    private fun canRunReminder(): Boolean {
        if ((!app.serviceRunning && !app.guarding) || app.reminderSeconds == 0) return false
        return app.purchase.available && app.isForegroundUser()
    }

    private fun handleBuzzPause(): Boolean {
        val nowWall = System.currentTimeMillis()
        val pausedUntil = app.state.focusPausedUntil
        if (pausedUntil > nowWall) {
            clock.reset()
            handler.postDelayed(this, (pausedUntil - nowWall).coerceAtLeast(1000L))
            return true
        }
        if (pausedUntil > 0L) {
            app.resumeFocus()
            return true
        }
        return false
    }
}
