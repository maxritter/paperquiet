package net.maxritter.paperquiet

import android.content.Intent
import android.provider.Settings
import android.view.WindowInsets
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

@Composable
internal fun MainActivity.MainContent() {
    RegisterPermissionLaunchers()
    val stateHolder = rememberSaveableStateHolder()
    val base = paper.state
    val c = if (base.followSystem) base.copy(inverted = isSystemInDarkTheme()) else base
    val gate = paper.gate
    val inWelcome = !paper.state.ready || showWelcome
    val hasSheet = showAbout || showLicense || chosen != null
    val hasOverlay = inWelcome || hasSheet || gate != null
    val homeVisible = page == Screen.Home && !hasOverlay && paper.purchase.available

    ApplySystemBars(c.inverted)
    HandleBackPress(inWelcome, hasSheet, gate)
    SyncFocusPauseDeadline(c.focusPausedUntil)
    Paper(c, home = homeVisible) { ScreenContent(stateHolder, inWelcome, gate) }
}

@Composable
private fun MainActivity.ApplySystemBars(inverted: Boolean) {
    SideEffect {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        val mask = WindowInsetsCompat.Type.statusBars()
        if (paper.prefs.getBoolean("hideBar", true)) bars.hide(mask) else bars.show(mask)
        bars.isAppearanceLightStatusBars = !inverted
        bars.isAppearanceLightNavigationBars = !inverted
    }
}

@Composable
private fun MainActivity.SyncFocusPauseDeadline(focusPausedUntil: Long) {
    if (!started) return
    LaunchedEffect(focusPausedUntil, started) {
        while (true) {
            val deadline = paper.state.deadline() ?: break
            delay((deadline - System.currentTimeMillis()).coerceAtLeast(50))
            paper.sync()
        }
    }
}

@Composable
private fun MainActivity.HandleBackPress(inWelcome: Boolean, hasSheet: Boolean, gate: PendingOpen?) {
    val hasModal = showWelcome || hasSheet || gate != null
    val intercept = !inWelcome || hasModal || !paper.purchase.available
    BackHandler(enabled = intercept) {
        when {
            gate != null -> paper.gate = null
            !paper.purchase.available ->
                if (isHome()) system(Intent(Settings.ACTION_HOME_SETTINGS)) else finish()
            chosen != null -> chosen = null
            showAbout -> showAbout = false
            showLicense -> showLicense = false
            showWelcome -> showWelcome = false
            page == Screen.Home && !isHome() -> finish()
            else -> back()
        }
    }
}

@Composable
private fun MainActivity.ScreenContent(
    stateHolder: SaveableStateHolder,
    inWelcome: Boolean,
    gate: PendingOpen?,
) {
    val reduced = rememberReducedMotion()
    when {
        disclosure != null -> DisclosurePage(checkNotNull(disclosure)) { disclosure = null }
        !paper.purchase.available || (paper.purchase.direct && showLicense) -> PurchasePage()
        gate != null -> Break(gate)
        inWelcome -> Welcome()
        showAbout -> About { showAbout = false }
        chosen != null -> AppOptionsSheet(checkNotNull(chosen)) { chosen = null }
        else -> {
            Box(Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = { routeTransition(targetState, reduced) },
                    label = "pageRoute",
                ) { target ->
                    stateHolder.SaveableStateProvider(target) { PageRoute(target) }
                }
            }
        }
    }
}

private fun routeTransition(to: Screen, reduced: Boolean) =
    if (reduced || to == Screen.Home) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        (fadeIn(tween(170, easing = PaperEase)) +
            slideInVertically(tween(170, easing = PaperEase)) { it / 32 }) togetherWith
            fadeOut(tween(80, easing = PaperEase))
    }

@Composable
private fun MainActivity.PageRoute(target: Screen) {
    when (target) {
        Screen.Home -> Home()
        Screen.Apps -> Directory()
        Screen.Settings -> SettingsSheet()
        Screen.Favorites -> FavoritesScreen()
        Screen.Appearance -> AppearanceScreen()
        Screen.Weather -> WeatherScreen()
        Screen.HomeShortcuts -> HomeShortcutsScreen()
        Screen.Buzz -> BuzzScreen()
        Screen.BuzzApps -> BuzzAppsScreen()
        Screen.Grayscale -> GrayscaleScreen()
        Screen.HiddenApps -> HiddenAppsScreen()
        Screen.Setup -> SetupScreen()
    }
}

@Composable
private fun MainActivity.DisclosurePage(target: Intent, cancel: () -> Unit) {
    BackHandler { cancel() }
    Page(word(R.string.play_limits), cancel) {
        Hint(word(R.string.play_access))
        Spacer(Modifier.height(18.dp))
        val label =
            if (PLAY_EDITION) R.string.play_consent else R.string.open_accessibility_settings
        MainAction(word(label)) {
            cancel()
            triedAccessibility = true
            launchSystem(target)
        }
        Spacer(Modifier.height(8.dp))
        Action(word(R.string.play_skip)) { cancel() }
    }
}
