package net.maxritter.paperquiet

import android.app.role.RoleManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

@Composable
internal fun MainActivity.WelcomeStyleStep() {
    val c = paper.state
    val effectiveDark = LocalChoices.current.inverted
    var wantCalendar by
        remember(tick) { mutableStateOf(paper.prefs.getBoolean("nextEvent", false)) }

    LiveHomePreview(
        HomePreviewState(
            stock = c.stock,
            align = c.align,
            inverted = effectiveDark,
            showIcons = c.icons,
            showEvent = wantCalendar,
        )
    )
    Spacer(Modifier.height(14.dp))
    StockChoiceRow()
    Spacer(Modifier.height(12.dp))
    ToneSelector()
    Spacer(Modifier.height(12.dp))
    PaperCard {
        SwitchLine(
            word(R.string.next_calendar_event),
            checked = wantCalendar,
            style =
                RowStyle(
                    icon = Mark.Calendar,
                    caption =
                        if (wantCalendar && !hasCalendarAccess)
                            word(R.string.welcome_calendar_next_hint)
                        else "",
                    divider = false,
                ),
        ) { next ->
            wantCalendar = next
            paper.prefs.edit { putBoolean("nextEvent", next) }
        }
    }
}

@Composable
internal fun MainActivity.WelcomeFocusStep(onOpenGrayscale: () -> Unit) {
    val c = paper.state
    val graySummary =
        when (c.grayAppCount) {
            0 -> word(R.string.off)
            1 -> word(R.string.one_app)
            else -> word(R.string.app_count, c.grayAppCount)
        }
    Type(word(R.string.gentle_buzz), 20, face, Modifier.padding(horizontal = 2.dp))
    Hint(word(R.string.buzz_intro))
    Spacer(Modifier.height(6.dp))
    BuzzControls()

    Spacer(Modifier.height(16.dp))
    Type(word(R.string.grayscale), 20, face, Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
    if (supportsSystemGrayscale()) {
        FadeFeedsCard()
        Spacer(Modifier.height(10.dp))
        PaperCard {
            Line(
                word(R.string.choose_individually),
                RowStyle(icon = Mark.AlwaysGray, caption = graySummary, divider = false),
                onTap = onOpenGrayscale,
            )
        }
    } else {
        PaperCard {
            Line(
                word(R.string.grayscale),
                RowStyle(
                    icon = Mark.AlwaysGray,
                    caption = word(R.string.requires_android_15_short),
                    showChevron = false,
                    divider = false,
                ),
            )
        }
    }
}

@Composable
internal fun MainActivity.WelcomePermissionsStep() {
    val needed = neededPermissions()
    val optional = optionalWelcomePermissions()
    val readyCount = needed.count { isAccessReady(it) }
    if (needed.isEmpty()) {
        Hint(word(R.string.permissions_all_ready_optional))
    } else if (readyCount < needed.size) {
        Hint(word(R.string.permissions_step_copy))
    }
    if (needed.isNotEmpty()) {
        SettingsGroup(word(R.string.needed_for_your_choices), "$readyCount / ${needed.size}") {
            needed.forEachIndexed { idx, access ->
                PermissionRow(permissionItem(access), divider = idx < needed.lastIndex)
            }
        }
    }
    if (optional.isNotEmpty()) {
        SettingsGroup(word(R.string.optional)) {
            optional.forEachIndexed { idx, access ->
                PermissionRow(permissionItem(access), divider = idx < optional.lastIndex)
            }
        }
    }
}

@Composable
internal fun MainActivity.WelcomeHomeStep(editedFavorites: Boolean, onEditFavorites: () -> Unit) {
    val c = paper.state
    val effectiveDark = LocalChoices.current.inverted
    val wantCalendar = remember(tick) { paper.prefs.getBoolean("nextEvent", false) }
    val count =
        if (editedFavorites || c.pinned.isNotEmpty()) visibleFavorites(apps, c).size
        else defaults(apps).size

    LiveHomePreview(
        HomePreviewState(
            stock = c.stock,
            align = c.align,
            inverted = effectiveDark,
            showIcons = c.icons,
            showEvent = wantCalendar,
        )
    )
    Spacer(Modifier.height(14.dp))
    if (isHome()) {
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Sign(Mark.Check, 20)
            Spacer(Modifier.width(8.dp))
            Type(word(R.string.paperquiet_is_your_home_app), 16)
        }
    } else {
        Hint(word(R.string.choose_paperquiet_in_android_s_default_home))
    }
    Spacer(Modifier.height(10.dp))
    PaperCard {
        Line(
            word(R.string.favorites),
            RowStyle(
                icon = Mark.Star,
                caption = word(R.string.on_home_count, count),
                divider = false,
            ),
            onTap = onEditFavorites,
        )
    }
    Spacer(Modifier.height(10.dp))
    PaperCard {
        Line(
            word(R.string.swipe_up_hint),
            RowStyle(icon = Mark.Apps, showChevron = false),
        )
        Line(
            word(R.string.hold_app_hint),
            RowStyle(icon = Mark.Settings, showChevron = false, divider = false),
        )
    }
}

@Composable
internal fun MainActivity.WelcomeFooter(
    step: Int,
    onNext: () -> Unit,
    onFinish: () -> Unit,
) {
    when (step) {
        0 -> MainAction(word(R.string.set_up_paperquiet), onNext)
        1 -> MainAction(word(R.string.label_continue), onNext)
        2 -> WelcomePermissionsFooter(onContinue = onNext)
        else -> WelcomeHomeFooter(onFinish)
    }
}

@Composable
private fun MainActivity.WelcomePermissionsFooter(onContinue: () -> Unit) {
    val nextNeeded = neededPermissions().firstOrNull { !isAccessReady(it) }
    if (nextNeeded == null) {
        MainAction(word(R.string.label_continue), onContinue)
        return
    }
    val ctaLabel =
        when (nextNeeded) {
            Access.Modes -> R.string.cta_setup_modes
            Access.Accessibility -> R.string.cta_setup_accessibility
            Access.Calendar -> R.string.cta_allow_calendar
            else -> R.string.label_continue
        }
    MainAction(word(ctaLabel)) { requestAccess(nextNeeded) }
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Action(word(R.string.continue_for_now), onTap = onContinue)
    }
}

@Composable
private fun MainActivity.WelcomeHomeFooter(onFinish: () -> Unit) {
    if (isHome()) {
        MainAction(word(R.string.go_home), onFinish)
        return
    }
    MainAction(word(R.string.set_as_default_launcher)) {
        val roles = service<RoleManager>()
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
            val launched =
                runCatching {
                    requestHomeRole(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) { ok ->
                        if (ok) onFinish()
                    }
                }
            if (launched.isSuccess) return@MainAction
        }
        system(Intent(Settings.ACTION_HOME_SETTINGS))
    }
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Action(word(R.string.keep_current_launcher), onTap = onFinish)
    }
}
