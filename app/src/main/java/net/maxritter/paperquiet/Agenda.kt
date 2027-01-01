package net.maxritter.paperquiet

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*

internal const val SHOW_ALL_DAY = "showAllDayEvents"

data class AgendaItem(val start: Long, val allDay: Boolean, val title: String) {
    fun label(now: ZonedDateTime, includeAllDay: Boolean = false): String? {
        if (allDay && !includeAllDay) return null
        val time = Instant.ofEpochMilli(start).atZone(if (allDay) ZoneOffset.UTC else now.zone)
        val day = time.toLocalDate()
        if (day < now.toLocalDate() || day > now.toLocalDate().plusDays(1)) return null
        if (!allDay && start < now.toInstant().toEpochMilli()) return null
        val prefix = if (day > now.toLocalDate()) word(R.string.tomorrow_prefix) else ""
        val hour =
            if (allDay) word(R.string.all_day)
            else time.format(DateTimeFormatter.ofPattern("HH:mm"))
        return "$prefix$hour  ·  $title"
    }
}

private fun Context.nextEvent(now: ZonedDateTime, includeAllDay: Boolean): String? {
    if (!hasCalendarAccess) return null
    val date = now.toLocalDate()
    // All-day dates use UTC midnight, even for calendars in other time zones.
    val from = minOf(date.atStartOfDay(ZoneOffset.UTC).toInstant(), now.toInstant())
    val end = date.plusDays(2)
    val until =
        maxOf(end.atStartOfDay(ZoneOffset.UTC).toInstant(), end.atStartOfDay(now.zone).toInstant())
    val uri = Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(uri, from.toEpochMilli())
    ContentUris.appendId(uri, until.toEpochMilli())
    val fields =
        arrayOf(Instances.BEGIN, Instances.ALL_DAY, Instances.TITLE, Instances.ACCESS_LEVEL)
    val where =
        "${Instances.VISIBLE}=1 AND " +
            "(${Instances.STATUS} IS NULL OR ${Instances.STATUS} != ${Instances.STATUS_CANCELED}) AND " +
            "(${Instances.SELF_ATTENDEE_STATUS} IS NULL OR ${Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})"
    return contentResolver.query(uri.build(), fields, where, null, "${Instances.BEGIN} ASC")?.use {
        cursor ->
        var earliest: Pair<Long, String>? = null
        while (cursor.moveToNext()) {
            val hidden =
                cursor.getInt(3) == Instances.ACCESS_PRIVATE ||
                    cursor.getInt(3) == Instances.ACCESS_CONFIDENTIAL
            val title =
                if (hidden) word(R.string.busy)
                else cursor.getString(2).orEmpty().trim().ifBlank { word(R.string.event) }
            val item = AgendaItem(cursor.getLong(0), cursor.getInt(1) != 0, title)
            val label = item.label(now, includeAllDay) ?: continue
            val sort =
                if (item.allDay)
                    Instant.ofEpochMilli(item.start)
                        .atZone(ZoneOffset.UTC)
                        .toLocalDate()
                        .atStartOfDay(now.zone)
                        .toInstant()
                        .toEpochMilli()
                else item.start
            if (earliest == null || sort < earliest.first) earliest = sort to label
        }
        earliest?.second
    }
}

@Composable
fun MainActivity.HomeEvent(now: ZonedDateTime, centered: Boolean = false) {
    if (!paper.prefs.getBoolean("nextEvent", false) || !started || !hasCalendarAccess) return
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    revision++
                }
            }
        runCatching {
            contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        }
        onDispose { contentResolver.unregisterContentObserver(observer) }
    }
    val includeAllDay = paper.prefs.getBoolean(SHOW_ALL_DAY, false)
    val event by
        produceState<String?>(null, now.withSecond(0).withNano(0), tick, revision, includeAllDay) {
            value =
                withContext(Dispatchers.IO) {
                    try {
                        nextEvent(ZonedDateTime.now(), includeAllDay)
                    } catch (_: SecurityException) {
                        null
                    } catch (e: RuntimeException) {
                        android.util.Log.w(
                            "Paperquiet",
                            "Calendar provider unavailable: " + e.javaClass.simpleName,
                        )
                        null
                    }
                }
        }
    event?.let { text ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(
                onClickLabel = tapClickLabel(TapSlot.Calendar, R.string.open_calendar)
            ) {
                openCalendar()
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        ) {
            Sign(Mark.Calendar, 18)
            Spacer(Modifier.width(10.dp))
            Type(text, 16, TypeSpec(lines = 1))
        }
    }
}
