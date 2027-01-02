package net.maxritter.paperquiet

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.ZonedDateTime

private const val SWITCH_DEBOUNCE_MS = 150L

class PaperApp : Application() {
    val prefs by lazy { getSharedPreferences("paper", MODE_PRIVATE) }
    internal val purchase by lazy { Purchase(this) }
    internal val weather by lazy { WeatherStore(this) }

    var state by mutableStateOf(Choices())
        private set

    var clockVersion by mutableIntStateOf(0)
    var issue by mutableStateOf<String?>(null)
    var gate by mutableStateOf<PendingOpen?>(null)

    var visiblePackage = ""
        private set

    var doomActive = false
        private set

    var inLauncher = false
        private set

    var launchedPkg = ""
        private set

    private var cachedKinds: Map<String, AppKind> = emptyMap()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val applyPending = Runnable { applyEffects(state, state, false) }

    fun refreshAppKinds(entries: List<Entry> = catalog()) {
        cachedKinds = classifyInstalledApps(entries)
    }

    fun kindOf(pkg: String): AppKind {
        if (pkg.isEmpty() || protected(pkg)) return AppKind.Other
        if (cachedKinds.isEmpty()) refreshAppKinds()
        return cachedKinds[pkg] ?: AppKind.Other
    }

    fun appBuzzes(pkg: String): Boolean = state.buzzes(pkg, kindOf(pkg), protected(pkg))

    internal fun currentFront(): Front =
        resolveFront(
            FrontContext(
                inLauncher = inLauncher,
                ownPackage = packageName,
                guarding = guarding,
                visiblePkg = visiblePackage,
                launchedPkg = launchedPkg,
            ),
            ::appBuzzes,
        )

    fun setLauncherActive(active: Boolean) {
        if (inLauncher == active) return
        inLauncher = active
        if (active) launchedPkg = ""
        refreshReminder()
    }

    fun noteLaunched(pkg: String) {
        launchedPkg = pkg
        refreshReminder()
    }

    fun refreshReminder() {
        if (serviceRunning || guarding) usageTimer.run()
    }

    fun showing(pkg: String, immediate: Boolean = false) {
        if (visiblePackage == pkg && !immediate) return
        visiblePackage = pkg
        doomActive = false
        refreshReminder()
        mainHandler.removeCallbacks(applyPending)
        if (immediate || pkg.isEmpty() || pkg == packageName) {
            applyEffects(state, state, false)
        } else {
            mainHandler.postDelayed(applyPending, SWITCH_DEBOUNCE_MS)
        }
    }

    fun setDoomActive(active: Boolean) {
        if (doomActive == active) return
        doomActive = active
        mainHandler.removeCallbacks(applyPending)
        applyEffects(state, state, false)
    }

    var reminderSeconds by mutableIntStateOf(0)
    var reminderPulse by mutableStateOf(Pulse.Clear)
    val usageTimer by lazy { ReminderTimer(this) }
    var serviceRunning = false

    val hasFocusFeatures: Boolean
        get() =
            reminderSeconds > 0 ||
                (supportsSystemGrayscale() && state.hasGrayRules) ||
                state.pausedOpen.isNotEmpty()

    val focusPaused: Boolean
        get() = state.focusPausedUntil > System.currentTimeMillis()

    fun setReminder(seconds: Int) {
        val valid = if (seconds in BUZZ_INTERVALS) seconds else 0
        reminderSeconds = valid
        prefs.edit {
            putInt("reminderSec", valid)
            remove("reminder")
        }
        if (!hasFocusFeatures && state.focusPaused) {
            change(state.copy(focusPausedUntil = 0L), force = true)
        }
        updateBuzzService()
    }

    fun pauseFocus(durationMs: Long = FOCUS_PAUSE_SHORT_MS, notify: Boolean = true) {
        if (!hasFocusFeatures) return
        change(state.copy(focusPausedUntil = System.currentTimeMillis() + durationMs), force = true)
        refreshReminder()
        if (notify) updateBuzzService()
    }

    fun resumeFocus(notify: Boolean = true) {
        if (state.focusPausedUntil != 0L) {
            change(state.copy(focusPausedUntil = 0L), force = true)
        }
        refreshReminder()
        if (notify) updateBuzzService()
    }

    var guarding by mutableStateOf(false)
    private var dialer: String? = null

    override fun onCreate() {
        super.onCreate()
        Words.configure(this)
        dialer = service<TelecomManager>().defaultDialerPackage
        restoreLegacySecureSettings()
        if (purchase.available) loadPersonalSettings()
        purchase.refresh()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Words.configure(this)
    }

    private fun loadPersonalSettings() {
        state = prefs.load()
        reminderSeconds =
            when {
                prefs.contains("reminderSec") ->
                    prefs.getInt("reminderSec", 0).takeIf { it in BUZZ_INTERVALS } ?: 0
                prefs.contains("reminder") -> {
                    val migrated = (prefs.getInt("reminder", 0) * 60).takeIf { it in BUZZ_INTERVALS } ?: 0
                    prefs.edit {
                        putInt("reminderSec", migrated)
                        remove("reminder")
                    }
                    migrated
                }
                state.ready -> DEFAULT_BUZZ_SECONDS
                else -> 0
            }
        reminderPulse =
            Pulse.entries.find { it.name == prefs.getString("reminderPulse", null) } ?: Pulse.Clear
    }

    // Suspend effects when the trial ends. Keep the person's settings intact.
    internal fun accessChanged() {
        val old = state
        if (purchase.available) loadPersonalSettings()
        else {
            state = Choices()
            reminderSeconds = 0
            gate = null
            doomActive = false
            usageTimer.stop()
        }
        mainHandler.removeCallbacks(applyPending)
        applyEffects(old, state, true)
        updateBuzzService()
    }

    val night
        get() =
            if (state.followSystem)
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            else state.inverted

    fun protected(pkg: String) = pkg == packageName || pkg == dialer || pkg in PROTECTED_PACKAGES

    fun change(next: Choices, force: Boolean = false) {
        if (!purchase.available) {
            if (force) applyEffects(state, Choices(), true)
            return
        }
        val reconciled = next.reconcile(ZonedDateTime.now())
        val stillHasFocus =
            reminderSeconds > 0 ||
                (supportsSystemGrayscale() && reconciled.hasGrayRules) ||
                reconciled.pausedOpen.isNotEmpty()
        val active = if (!stillHasFocus && reconciled.focusPaused) reconciled.copy(focusPausedUntil = 0L) else reconciled
        val old = state
        if (!force && active == old) return
        state = active
        if (active != old) prefs.save(active)
        if (!active.hasGrayRules || active.focusPaused) doomActive = false
        if (
            old.buzzOn != active.buzzOn ||
                old.buzzOff != active.buzzOff ||
                old.focusPausedUntil != active.focusPausedUntil
        ) {
            refreshReminder()
        }
        mainHandler.removeCallbacks(applyPending)
        applyEffects(old, active, force)
        schedule(active.deadline())
    }

    fun sync(force: Boolean = false) = change(state, force)

    fun reset() {
        reminderSeconds = 0
        prefs.edit {
            putInt("reminderSec", 0)
            remove("reminder")
            remove("buzzPausedUntil")
            putBoolean("nextEvent", false)
            remove(SHOW_ALL_DAY)
        }
        updateBuzzService()
        gate = null
        doomActive = false
        change(
            state.copy(
                grayAlways = emptySet(),
                grayDoom = emptySet(),
                grayExplicitColor = emptySet(),
                doomSeconds = DEFAULT_DOOM_GRAY_SECONDS,
                pausedOpen = emptySet(),
                buzzOn = emptySet(),
                buzzOff = emptySet(),
                focusPausedUntil = 0L,
            ),
            true,
        )
    }

    private fun schedule(time: Long?) {
        val manager = service<AlarmManager>()
        val pending =
            PendingIntent.getBroadcast(
                this,
                0,
                Intent(this, Wake::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        manager.cancel(pending)
        if (time == null) return
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
    }
}
