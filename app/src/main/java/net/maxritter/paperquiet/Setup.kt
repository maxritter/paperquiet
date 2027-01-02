package net.maxritter.paperquiet

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.core.net.toUri

private val MainActivity.pkgUri
    get() = "package:$packageName".toUri()

internal fun MainActivity.openPolicy() {
    val detail = Intent("android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS", pkgUri)
    if (runCatching { startActivity(detail) }.isFailure) {
        system(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
    }
}

@Composable
fun MainActivity.SetupScreen() {
    tick
    val graySupported = supportsSystemGrayscale()
    val needed = neededPermissions()
    val missing = needed.count { !isAccessReady(it) }
    val readyCount = needed.size - missing

    Page(word(R.string.permissions), ::back) {
        Hint(
            if (missing > 0) word(R.string.permissions_needed_intro, missing)
            else word(R.string.only_enable_the_controls_you_want_you)
        )

        if (needed.isNotEmpty()) {
            SettingsGroup(word(R.string.needed_for_your_choices), "$readyCount / ${needed.size}") {
                needed.forEachIndexed { idx, access ->
                    PermissionRow(
                        permissionItem(access),
                        allowManageWhenGranted = true,
                        divider = idx < needed.lastIndex,
                    )
                }
            }
        }

        SettingsGroup(word(R.string.home_screen)) {
            PermissionRow(
                permissionItem(Access.Home),
                allowManageWhenGranted = true,
                divider = false,
            )
        }

        if (graySupported) {
            val grayAccess = listOf(Access.Modes, Access.Accessibility).filter { it !in needed }
            if (grayAccess.isNotEmpty()) {
                SettingsGroup(word(R.string.for_app_grayscale)) {
                    grayAccess.forEachIndexed { idx, access ->
                        PermissionRow(
                            permissionItem(access),
                            allowManageWhenGranted = true,
                            divider = idx < grayAccess.lastIndex,
                        )
                    }
                }
            }
        }

        val optionalCandidates =
            if (graySupported) listOf(Access.Calendar)
            else listOf(Access.Accessibility, Access.Calendar)
        val optionalAccess = optionalCandidates.filter { it !in needed }
        if (optionalAccess.isNotEmpty()) {
            SettingsGroup(word(R.string.optional)) {
                optionalAccess.forEachIndexed { idx, access ->
                    PermissionRow(
                        permissionItem(access),
                        allowManageWhenGranted = true,
                        divider = idx < optionalAccess.lastIndex,
                    )
                }
            }
        }

        SettingsGroup(word(R.string.shortcuts)) {
            Line(
                word(R.string.add_quick_settings_tile),
                RowStyle(
                    icon = Mark.Tile,
                    caption = word(R.string.tap_for_15_minutes_of_color),
                    showChevron = false,
                    trailing = {
                        StatusPill(word(R.string.add_action), emphasis = StatusEmphasis.Outlined)
                    },
                ),
            ) {
                requestQuickSettingsTile()
            }
            Line(
                word(R.string.app_info),
                RowStyle(icon = Mark.Info, external = true, divider = false),
            ) {
                system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri))
            }
        }
    }
}

private fun MainActivity.requestQuickSettingsTile() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        tell(word(R.string.add_paperquiet_from_quick_settings_edit))
        return
    }
    service<StatusBarManager>().requestAddTileService(
        ComponentName(this, PaperTile::class.java),
        "Paperquiet",
        Icon.createWithResource(this, R.drawable.tile),
        mainExecutor,
    ) {
        tell(
            when (it) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> word(R.string.tile_added)
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    word(R.string.tile_is_already_available)
                else -> word(R.string.add_paperquiet_from_quick_settings_edit)
            }
        )
    }
}
