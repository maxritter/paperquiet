package net.maxritter.paperquiet

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.core.net.toUri

enum class Access {
    Home,
    Modes,
    Accessibility,
    Calendar,
    Location,
}

enum class AccessState {
    Granted,
    Connecting,
    Available,
    SettingsRequired,
}

data class PermissionItem(
    val access: Access,
    val state: AccessState,
    val title: String,
    val explanation: String,
)

internal fun Context.isMarginAccessibilityEnabled(): Boolean {
    val manager = service<AccessibilityManager>()
    val enabled =
        runCatching {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }
            .getOrDefault(emptyList())
    return enabled.any { info ->
        val si = info.resolveInfo?.serviceInfo
        si != null && si.packageName == packageName && si.name == Margin::class.java.name
    }
}

private fun MainActivity.runtimeState(permission: String, askedKey: String): AccessState {
    val asked = paper.prefs.getBoolean(askedKey, false)
    val canAsk = !asked || ActivityCompat.shouldShowRequestPermissionRationale(this, permission)
    return if (canAsk) AccessState.Available else AccessState.SettingsRequired
}

private fun MainActivity.accessibilityAccessState(): AccessState =
    when {
        paper.guarding -> AccessState.Granted
        isMarginAccessibilityEnabled() -> AccessState.Connecting
        else -> AccessState.SettingsRequired
    }

private fun MainActivity.calendarAccessState(): AccessState =
    if (hasCalendarAccess) AccessState.Granted
    else runtimeState(Manifest.permission.READ_CALENDAR, "askedCalendar")

private fun MainActivity.locationAccessState(): AccessState =
    if (hasCoarseLocation) AccessState.Granted
    else runtimeState(Manifest.permission.ACCESS_COARSE_LOCATION, "askedLocation")

fun MainActivity.accessState(access: Access): AccessState =
    when (access) {
        Access.Home -> if (isHome()) AccessState.Granted else AccessState.Available
        Access.Modes ->
            if (service<NotificationManager>().isNotificationPolicyAccessGranted)
                AccessState.Granted
            else AccessState.SettingsRequired
        Access.Accessibility -> accessibilityAccessState()
        Access.Calendar -> calendarAccessState()
        Access.Location -> locationAccessState()
    }

fun MainActivity.permissionItem(access: Access): PermissionItem {
    val (titleId, whyId) =
        when (access) {
            Access.Home -> R.string.default_launcher to R.string.perm_home_why
            Access.Modes -> R.string.android_modes to R.string.perm_modes_why
            Access.Accessibility ->
                R.string.accessibility to
                    if (supportsSystemGrayscale() && paper.state.hasGrayRules)
                        R.string.perm_accessibility_why
                    else R.string.perm_accessibility_buzz_why
            Access.Calendar -> R.string.calendar to R.string.perm_calendar_why
            Access.Location -> R.string.approximate_location to R.string.perm_location_why
        }
    return PermissionItem(access, accessState(access), word(titleId), word(whyId))
}

fun MainActivity.neededPermissions(): List<Access> = buildList {
    if (supportsSystemGrayscale() && paper.state.hasGrayRules) {
        add(Access.Modes)
        add(Access.Accessibility)
    }
    if (paper.prefs.getBoolean("nextEvent", false)) add(Access.Calendar)
    if (paper.weather.usesArea) add(Access.Location)
}

fun MainActivity.optionalWelcomePermissions(): List<Access> = buildList {
    val needed = neededPermissions()
    if (paper.reminderSeconds > 0 && Access.Accessibility !in needed) {
        add(Access.Accessibility)
    }
}

fun MainActivity.hasWelcomePermissionsStep(): Boolean =
    neededPermissions().isNotEmpty() || optionalWelcomePermissions().isNotEmpty()

fun MainActivity.isAccessReady(access: Access): Boolean {
    val s = accessState(access)
    return s == AccessState.Granted || s == AccessState.Connecting
}

fun MainActivity.missingNeededCount(): Int = neededPermissions().count { !isAccessReady(it) }

internal fun MainActivity.openAppInfo() {
    system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
}

private fun MainActivity.requestHomeAccess() {
    val roles = service<RoleManager>()
    val useRole = !isHome() && roles.isRoleAvailable(RoleManager.ROLE_HOME)
    if (useRole) {
        val launched =
            runCatching { requestHomeRole(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
        if (launched.isSuccess) return
    }
    system(Intent(Settings.ACTION_HOME_SETTINGS))
}

private fun MainActivity.requestCalendarAccess(state: AccessState) {
    if (state == AccessState.Available) {
        paper.prefs.edit { putBoolean("askedCalendar", true) }
        requestCalendarPermission()
    } else {
        openAppInfo()
    }
}

private fun MainActivity.requestLocationAccess(state: AccessState) {
    if (state == AccessState.Available) {
        paper.prefs.edit { putBoolean("askedLocation", true) }
        requestLocationPermission { granted ->
            if (granted && paper.weather.usesArea) paper.weather.refresh()
        }
    } else {
        openAppInfo()
    }
}

fun MainActivity.requestAccess(access: Access, allowManageWhenGranted: Boolean = false) {
    val state = accessState(access)
    if (state == AccessState.Granted && !allowManageWhenGranted) return
    when (access) {
        Access.Home -> requestHomeAccess()
        Access.Modes -> openPolicy()
        Access.Accessibility ->
            if (state == AccessState.Granted) system(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            else openAccessibilitySetup()
        Access.Calendar -> requestCalendarAccess(state)
        Access.Location -> requestLocationAccess(state)
    }
}
