package net.maxritter.paperquiet

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class Screen {
    Home,
    Apps,
    Settings,
    Favorites,
    Appearance,
    Weather,
    HomeShortcuts,
    Buzz,
    BuzzApps,
    Grayscale,
    HiddenApps,
    Setup,
}

class MainActivity : ComponentActivity() {
    var page by mutableStateOf(Screen.Home)
    private var stack = mutableListOf<Screen>()
    var apps by mutableStateOf(listOf<Entry>())
    var chosen by mutableStateOf<Entry?>(null)
    var showWelcome by mutableStateOf(false)
    var showAbout by mutableStateOf(false)
    var showLicense by mutableStateOf(false)
    var tick by mutableIntStateOf(0)
    var directoryQuery by mutableStateOf("")
    var directoryLetter by mutableStateOf<String?>(null)
    var directoryScroll = LazyListState()
    var triedAccessibility by mutableStateOf(false)
    var started by mutableStateOf(false)
        private set

    internal var disclosure by mutableStateOf<Intent?>(null)

    private var onHomeRoleResult: ((Boolean) -> Unit)? = null
    private var onCalendarResult: ((Boolean) -> Unit)? = null
    private var onLocationResult: ((Boolean) -> Unit)? = null
    private var launchHomeRole: ((Intent) -> Unit)? = null
    private var launchNotifRequest: ((String) -> Unit)? = null
    private var launchCalendarRequest: ((String) -> Unit)? = null
    private var launchLocationRequest: ((String) -> Unit)? = null

    fun requestHomeRole(intent: Intent, onDone: ((Boolean) -> Unit)? = null) {
        onHomeRoleResult = onDone
        checkNotNull(launchHomeRole).invoke(intent)
    }

    fun requestNotificationsPermission() {
        launchNotifRequest?.invoke(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun requestCalendarPermission(onDone: ((Boolean) -> Unit)? = null) {
        onCalendarResult = onDone
        launchCalendarRequest?.invoke(Manifest.permission.READ_CALENDAR)
    }

    fun requestLocationPermission(onDone: ((Boolean) -> Unit)? = null) {
        onLocationResult = onDone
        launchLocationRequest?.invoke(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    fun openAccessibilitySetup() {
        disclosure = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }

    private val cb =
        object : LauncherApps.Callback() {
            override fun onPackageAdded(pkg: String, user: UserHandle) = reload()

            override fun onPackageRemoved(pkg: String, user: UserHandle) = reload()

            override fun onPackageChanged(pkg: String, user: UserHandle) = reload()

            override fun onPackagesAvailable(
                pkgs: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) = reload()

            override fun onPackagesUnavailable(
                pkgs: Array<String>,
                user: UserHandle,
                replacing: Boolean,
            ) = reload()
        }

    private fun reload() {
        val loaded = catalog()
        apps = loaded
        paper.refreshAppKinds(loaded)
        tick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Words.configure(this)
        enableEdgeToEdge()
        service<LauncherApps>().registerCallback(cb)
        route(intent)
        setContent { MainContent() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        tick++
        paper.sync(true)
    }

    override fun onDestroy() {
        service<LauncherApps>().unregisterCallback(cb)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && started) {
            Margin.current?.onLauncher() ?: paper.showing(packageName, immediate = true)
        }
    }

    override fun onResume() {
        super.onResume()
        paper.setLauncherActive(true)
        paper.purchase.refresh()
        paper.purchase.billing?.refresh()
        if (apps.isEmpty()) reload() else tick++
        paper.sync(true)
        if (paper.reminderMinutes > 0 && !paper.serviceRunning) paper.updateBuzzService()
        started = true
    }

    override fun onPause() {
        started = false
        paper.setLauncherActive(false)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    private fun route(intent: Intent) {
        home()
        when (intent.action) {
            "net.maxritter.paperquiet.BUZZ" -> go(Screen.Buzz)
            "net.maxritter.paperquiet.SETUP" ->
                if (paper.state.ready) {
                    paper.prefs.edit { putInt("setupStep", 0) }
                    showWelcome = true
                }
            "modes",
            "android.app.action.AUTOMATIC_ZEN_RULE" -> go(Screen.Grayscale)
        }
    }

    fun home() {
        directoryQuery = ""
        directoryLetter = null
        directoryScroll = LazyListState()
        paper.gate = null
        chosen = null
        showAbout = false
        showLicense = false
        showWelcome = false
        stack.clear()
        page = Screen.Home
    }

    fun go(next: Screen) {
        stack.add(page)
        page = next
    }

    fun back() {
        page = stack.removeLastOrNull() ?: Screen.Home
    }

    fun isHome() = service<RoleManager>().isRoleHeld(RoleManager.ROLE_HOME)

    fun system(intent: Intent) {
        if (intent.action == Settings.ACTION_ACCESSIBILITY_SETTINGS) {
            triedAccessibility = true
            if (PLAY_EDITION) {
                disclosure = intent
                return
            }
        }
        launchSystem(intent)
    }

    internal fun launchSystem(intent: Intent) {
        runCatching { startActivity(intent) }
            .onFailure { tell(word(R.string.open_android_settings_to_change_this_option)) }
    }

    fun openDestination(intent: Intent) {
        val target = intent.resolveActivity(packageManager)
        val app = apps.firstOrNull { it.pkg == target?.packageName }
        if (app != null) launch(app, destination = intent.setPackage(app.pkg))
        else {
            runCatching { startActivity(intent) }
                .onFailure { tell(word(R.string.no_app_can_open_this)) }
        }
    }

    fun launch(
        app: Entry,
        shortcut: android.content.pm.ShortcutInfo? = null,
        confirmed: Boolean = false,
        destination: Intent? = null,
    ) {
        paper.sync()
        if (!confirmed && !paper.protected(app.pkg) && paper.state.pauseBeforeOpen(app.pkg)) {
            paper.gate = PendingOpen(app, shortcut, destination)
            return
        }
        runCatching {
            if (isHome()) paper.noteLaunched(app.pkg)
            if (destination != null) startActivity(destination)
            else if (shortcut != null) service<LauncherApps>().startShortcut(shortcut, null, null)
            else {
                service<LauncherApps>()
                    .startMainActivity(checkNotNull(app.component), Process.myUserHandle(), null, null)
            }
            home()
        }
            .onFailure {
                Margin.current?.atHome()
                tell(word(R.string.could_not_open_check_app_info, app.label))
                reload()
            }
    }

    fun details(app: Entry) {
        chosen = app
    }

    @Composable
    internal fun RegisterPermissionLaunchers() {
        val homeRoleLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                tick++
                val cb = onHomeRoleResult
                onHomeRoleResult = null
                cb?.invoke(isHome())
            }
        val notifLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                granted ->
                tick++
                if (granted && paper.reminderMinutes > 0) paper.updateBuzzService()
            }
        val calendarLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                granted ->
                tick++
                val cb = onCalendarResult
                onCalendarResult = null
                cb?.invoke(granted)
            }
        val locationLauncher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                granted ->
                tick++
                val cb = onLocationResult
                onLocationResult = null
                cb?.invoke(granted)
            }
        SideEffect {
            launchHomeRole = homeRoleLauncher::launch
            launchNotifRequest = notifLauncher::launch
            launchCalendarRequest = calendarLauncher::launch
            launchLocationRequest = locationLauncher::launch
        }
    }
}
