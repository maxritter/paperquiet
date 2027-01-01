package net.maxritter.paperquiet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private fun accessIcon(access: Access): Mark =
    when (access) {
        Access.Home -> Mark.Home
        Access.Notifications -> Mark.Bell
        Access.Modes -> Mark.AlwaysGray
        Access.Accessibility -> Mark.Accessibility
        Access.Calendar -> Mark.Calendar
        Access.Location -> Mark.Pin
    }

private fun statusLabel(item: PermissionItem): String =
    when (item.state) {
        AccessState.Granted ->
            word(if (item.access == Access.Home) R.string.status_default else R.string.status_allowed)
        AccessState.Connecting -> word(R.string.status_connecting)
        AccessState.Available -> word(R.string.action_allow)
        AccessState.SettingsRequired -> {
            val isRuntime =
                item.access in listOf(Access.Notifications, Access.Calendar, Access.Location)
            word(if (isRuntime) R.string.open_settings else R.string.set_up)
        }
    }

private fun MainActivity.shouldShowRestrictedHelp(item: PermissionItem): Boolean {
    if (PLAY_EDITION || !triedAccessibility) return false
    return item.access == Access.Accessibility && item.state == AccessState.SettingsRequired
}

@Composable
fun MainActivity.PermissionRow(
    item: PermissionItem,
    allowManageWhenGranted: Boolean = false,
    divider: Boolean = true,
) {
    val statusText = statusLabel(item)
    val needed = item.access in neededPermissions()
    val clickable = item.state != AccessState.Granted || allowManageWhenGranted
    val stacked =
        LocalDensity.current.fontScale > 1.25f || item.title.length + statusText.length > 26
    val rowModifier =
        Modifier.fillMaxWidth()
            .heightIn(min = 60.dp)
            .then(
                if (clickable)
                    Modifier.clickable(role = Role.Button) {
                        requestAccess(item.access, allowManageWhenGranted)
                    }
                else Modifier
            )
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 16.dp, vertical = 12.dp)

    Column(Modifier.fillMaxWidth()) {
        Row(rowModifier, verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 2.dp)) { Sign(accessIcon(item.access), 22) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                PermissionRowHeader(item, statusText, needed, stacked)
                Spacer(Modifier.height(4.dp))
                Type(item.explanation, 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
            }
        }
        if (shouldShowRestrictedHelp(item)) RestrictedSettingsHelp()
        if (divider) CardDivider(52.dp)
    }
}

@Composable
private fun PermissionRowHeader(
    item: PermissionItem,
    statusText: String,
    needed: Boolean,
    stacked: Boolean,
) {
    if (stacked) {
        Type(item.title, 17)
        Spacer(Modifier.height(6.dp))
        PermissionStatusBadge(item.state, statusText, needed)
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Type(item.title, 17, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            PermissionStatusBadge(item.state, statusText, needed)
        }
    }
}

@Composable
private fun PermissionStatusBadge(state: AccessState, label: String, needed: Boolean) {
    when (state) {
        AccessState.Granted -> StatusPill(label, Mark.Check, StatusEmphasis.Plain)
        AccessState.Connecting -> StatusPill(label, Mark.Clock, StatusEmphasis.Outlined)
        else ->
            StatusPill(
                label,
                emphasis = if (needed) StatusEmphasis.Filled else StatusEmphasis.Outlined,
            )
    }
}

@Composable
private fun MainActivity.RestrictedSettingsHelp() {
    val reduced = rememberReducedMotion()
    var expanded by remember { mutableStateOf(false) }
    val chevronAngle by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = tween(motionMs(PAPER_FAST_MS, reduced), easing = PaperEase),
            label = "helpChevron",
        )
    val expandMs = motionMs(160, reduced)
    Column(Modifier.fillMaxWidth().padding(start = 52.dp, end = 16.dp, bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Type(
                word(R.string.cant_enable_accessibility),
                15,
                TypeSpec(color = ink.copy(alpha = 0.82f)),
                Modifier.weight(1f),
            )
            Box(Modifier.rotate(chevronAngle)) {
                Sign(Mark.Down, 18, ink.copy(alpha = 0.74f))
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(expandMs)) + expandVertically(tween(expandMs)),
            exit = fadeOut(tween(expandMs)) + shrinkVertically(tween(expandMs)),
        ) {
            Column(Modifier.fillMaxWidth()) {
                Type(
                    word(R.string.restricted_settings_steps),
                    14,
                    TypeSpec(color = ink.copy(alpha = 0.76f)),
                    Modifier.padding(top = 4.dp, bottom = 8.dp),
                )
                Action(word(R.string.open_app_info), Mark.Info) { openAppInfo() }
            }
        }
    }
}
