package net.maxritter.paperquiet

import android.app.KeyguardManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserManager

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

internal fun buzzIntervalLabel(minutes: Int): String =
    when (minutes) {
        0 -> word(R.string.off)
        1 -> word(R.string.buzz_every_one_min)
        else -> word(R.string.buzz_every_n_min, minutes)
    }

class ReminderTimer(private val app: PaperApp) : Runnable {
    private val clock = ReminderClock()
    private val handler = Handler(Looper.getMainLooper())
    private val power = app.service<PowerManager>()
    private val lock = app.service<KeyguardManager>()

    fun pause() {
        handler.removeCallbacks(this)
        clock.update(SystemClock.elapsedRealtime(), app.reminderMinutes, counting = false)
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
        if (clock.update(now, app.reminderMinutes, counting)) {
            app.playPulse(app.reminderPulse)
        }
        when {
            counting && clock.next > 0L ->
                handler.postDelayed(this, (clock.next - now).coerceAtLeast(1L))
            interactive && locked -> handler.postDelayed(this, 1_000L)
        }
    }

    private fun canRunReminder(): Boolean =
        app.serviceRunning &&
            app.reminderMinutes != 0 &&
            app.purchase.available &&
            app.service<UserManager>().isUserForeground

    private fun handleBuzzPause(): Boolean {
        val nowWall = System.currentTimeMillis()
        if (app.buzzPausedUntil > nowWall) {
            clock.reset()
            handler.postDelayed(this, (app.buzzPausedUntil - nowWall).coerceAtLeast(1000L))
            return true
        }
        if (app.buzzPausedUntil > 0L) {
            app.resumeBuzz()
            return true
        }
        return false
    }
}
