package net.maxritter.paperquiet

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.net.toUri

private val CALENDAR_PACKAGES =
    listOf(
        "com.google.android.calendar",
        "com.android.calendar",
        "com.samsung.android.calendar",
        "org.fossify.calendar",
    )

private val CALENDAR_WORDS = listOf("calendar", "kalender", "agenda")

fun MainActivity.defaultCalendarApp(): Entry? {
    val pkg =
        Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_APP_CALENDAR)
            .resolveActivity(packageManager)
            ?.packageName
    if (pkg != null) apps.firstOrNull { it.pkg == pkg }?.let { return it }
    return CALENDAR_PACKAGES.firstNotNullOfOrNull { p -> apps.firstOrNull { it.pkg == p } }
        ?: apps.firstOrNull { entry -> CALENDAR_WORDS.any { entry.label.contains(it, true) } }
}

fun MainActivity.openCalendar() {
    selectedTapApp(TapSlot.Calendar)?.let {
        launch(it)
        return
    }
    val app = defaultCalendarApp()
    if (app != null) launch(app)
    else {
        runCatching {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
        }
            .onFailure { tell(word(R.string.no_app_can_open_this)) }
    }
}

@Composable
fun MainActivity.CalendarSettingsToggle() {
    val granted = hasCalendarAccess
    var opted by remember(tick) { mutableStateOf(paper.prefs.getBoolean("nextEvent", false)) }
    var denied by remember { mutableStateOf(false) }
    fun save(on: Boolean) {
        opted = on
        paper.prefs.edit { putBoolean("nextEvent", on) }
    }
    val request =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            save(ok)
            denied = !ok
            tick++
        }
    val showDenied = denied || (opted && !granted)
    SwitchLine(
        word(R.string.next_calendar_event),
        checked = opted && granted,
        style =
            RowStyle(
                icon = Mark.Calendar,
                caption = if (showDenied) word(R.string.calendar_access_needed) else "",
            ),
    ) {
        if (granted) save(!opted)
        else {
            paper.prefs.edit { putBoolean("askedCalendar", true) }
            request.launch(Manifest.permission.READ_CALENDAR)
        }
    }
    if (opted && granted) {
        var allDay by remember { mutableStateOf(paper.prefs.getBoolean(SHOW_ALL_DAY, false)) }
        SwitchLine(
            word(R.string.show_all_day_events),
            checked = allDay,
            style = RowStyle(icon = Mark.Full),
        ) { next ->
            allDay = next
            paper.prefs.edit { putBoolean(SHOW_ALL_DAY, next) }
        }
    }
    if (showDenied) {
        Line(
            word(R.string.app_permissions),
            RowStyle(icon = Mark.Key, external = true),
        ) {
            system(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
            )
        }
    }
}

val Context.hasCalendarAccess
    get() =
        checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
