package net.maxritter.paperquiet

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.ActivityCompat
import androidx.core.content.edit
import androidx.core.net.toUri

enum class Access {
    Home,
    Notifications,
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

internal fun Context.areNotificationsReady(): Boolean {
    val granted =
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    if (!granted) return false
    val nm = service<NotificationManager>()
    if (!nm.areNotificationsEnabled()) return false
    val channel = nm.getNotificationChannel("gentle_buzz")
    return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
}

private fun MainActivity.runtimeState(permission: String, askedKey: String): AccessState {
    val asked = paper.prefs.getBoolean(askedKey, false)
    val canAsk = !asked || ActivityCompat.shouldShowRequestPermissionRationale(this, permission)
    return if (canAsk) AccessState.Available else AccessState.SettingsRequired
}

private fun MainActivity.notificationAccessState(): AccessState {
    if (areNotificationsReady()) return AccessState.Granted
    val granted =
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    return if (granted) AccessState.SettingsRequired
    else runtimeState(Manifest.permission.POST_NOTIFICATIONS, "askedNotif")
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
        Access.Notifications -> notificationAccessState()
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
            Access.Notifications -> R.string.notifications to R.string.perm_notifications_why
            Access.Modes -> R.string.android_modes to R.string.perm_modes_why
            Access.Accessibility -> R.string.accessibility to R.string.perm_accessibility_why
            Access.Calendar -> R.string.calendar to R.string.perm_calendar_why
            Access.Location -> R.string.approximate_location to R.string.perm_location_why
        }
    return PermissionItem(access, accessState(access), word(titleId), word(whyId))
}

fun MainActivity.neededPermissions(): List<Access> = buildList {
    if (paper.state.hasGrayRules) {
        add(Access.Modes)
        add(Access.Accessibility)
    }
    if (paper.prefs.getBoolean("nextEvent", false)) add(Access.Calendar)
    if (paper.weather.usesArea) add(Access.Location)
}

fun MainActivity.isAccessReady(access: Access): Boolean {
    val s = accessState(access)
    return s == AccessState.Granted || s == AccessState.Connecting
}

fun MainActivity.missingNeededCount(): Int = neededPermissions().count { !isAccessReady(it) }

fun MainActivity.settingsPermissionsSummary(): String {
    val missing = missingNeededCount()
    if (missing > 0) return word(R.string.permissions_to_set_up, missing)
    val buzzNeedsNotif =
        paper.reminderMinutes > 0 && accessState(Access.Notifications) != AccessState.Granted
    return word(if (buzzNeedsNotif) R.string.notifications_off else R.string.all_set)
}

fun MainActivity.openNotificationSettings() {
    val nm = service<NotificationManager>()
    val channel = nm.getNotificationChannel("gentle_buzz")
    val channelBlocked =
        nm.areNotificationsEnabled() &&
            channel?.importance == NotificationManager.IMPORTANCE_NONE
    val intent =
        if (channelBlocked)
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, "gentle_buzz")
        else
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    if (runCatching { startActivity(intent) }.isFailure) openAppInfo()
}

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

private fun MainActivity.requestNotificationAccess(state: AccessState) {
    if (state == AccessState.Available) {
        paper.prefs.edit { putBoolean("askedNotif", true) }
        requestNotificationsPermission()
    } else {
        openNotificationSettings()
    }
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
        Access.Notifications -> requestNotificationAccess(state)
        Access.Modes -> openPolicy()
        Access.Accessibility ->
            if (state == AccessState.Granted) system(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            else openAccessibilitySetup()
        Access.Calendar -> requestCalendarAccess(state)
        Access.Location -> requestLocationAccess(state)
    }
}
