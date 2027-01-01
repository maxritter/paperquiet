package net.maxritter.paperquiet

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MainActivity.BuzzControls() {
    var pulseTrigger by remember { mutableIntStateOf(0) }
    var triggeredPulse by remember { mutableStateOf(paper.reminderPulse) }
    val segments =
        BUZZ_INTERVALS.map { mins ->
            Segment(mins, if (mins == 0) word(R.string.off) else "$mins min")
        }

    fun triggerPulse(pulse: Pulse) {
        triggeredPulse = pulse
        pulseTrigger++
        paper.playPulse(pulse, preview = true)
    }

    Type(word(R.string.buzz_interval), 20, face, Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
    SegmentedControl(segments, selected = paper.reminderMinutes) { paper.setReminder(it) }
    Hint(
        if (paper.reminderMinutes == 0) word(R.string.buzz_off_hint)
        else word(R.string.buzz_on_hint, buzzIntervalLabel(paper.reminderMinutes))
    )

    Spacer(Modifier.height(10.dp))
    Type(
        word(R.string.reminder_strength),
        20,
        face,
        Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
    )
    PulseStrengthCards(
        selected = paper.reminderPulse,
        triggeredPulse = triggeredPulse,
        pulseTrigger = pulseTrigger,
        onSelect = { pulse ->
            paper.reminderPulse = pulse
            paper.prefs.edit { putString("reminderPulse", pulse.name) }
            triggerPulse(pulse)
        },
    )
    Spacer(Modifier.height(4.dp))
    Action(word(R.string.feel_a_pulse), Mark.Waves) { triggerPulse(paper.reminderPulse) }
}

@Composable
fun MainActivity.BuzzScreen() {
    tick
    val c = paper.state
    val buzzCount =
        remember(apps, c.buzzOn, c.buzzOff, tick) {
            apps
                .distinctBy { it.pkg }
                .filterNot { paper.protected(it.pkg) }
                .count { paper.appBuzzes(it.pkg) }
        }
    val buzzAppsCaption =
        when {
            buzzCount == 0 -> word(R.string.none)
            c.hasCustomBuzz ->
                if (buzzCount == 1) word(R.string.one_app) else word(R.string.app_count, buzzCount)
            buzzCount == 1 -> word(R.string.smart_buzz_summary_one)
            else -> word(R.string.smart_buzz_summary, buzzCount)
        }

    Page(word(R.string.gentle_buzz), ::back) {
        Hint(word(R.string.buzz_intro))
        BuzzStatusCard()
        Spacer(Modifier.height(10.dp))
        BuzzControls()
        SettingsGroup(word(R.string.where_it_buzzes)) {
            Line(
                word(R.string.buzz_apps),
                RowStyle(icon = Mark.Apps, caption = buzzAppsCaption),
            ) {
                go(Screen.BuzzApps)
            }
            Line(
                word(R.string.always_quiet),
                RowStyle(
                    icon = Mark.BellOff,
                    caption = word(R.string.always_quiet_detail),
                    showChevron = false,
                    divider = false,
                ),
            )
        }
        if (paper.reminderMinutes > 0 && accessState(Access.Notifications) != AccessState.Granted) {
            Spacer(Modifier.height(14.dp))
            PaperCard { PermissionRow(permissionItem(Access.Notifications), divider = false) }
        }
    }
}

@Composable
private fun MainActivity.BuzzStatusCard() {
    if (paper.reminderMinutes <= 0) return
    val paused = paper.buzzPausedUntil > System.currentTimeMillis()
    PaperCard(Modifier.padding(top = 6.dp)) {
        if (paused) {
            val until =
                Instant.ofEpochMilli(paper.buzzPausedUntil)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            Line(
                word(R.string.resume),
                RowStyle(
                    icon = Mark.Play,
                    caption = word(R.string.buzz_paused_until, until),
                    showChevron = false,
                    divider = false,
                ),
            ) {
                paper.resumeBuzz()
            }
        } else {
            Line(
                word(R.string.pause_one_hour),
                RowStyle(
                    icon = Mark.Pause,
                    showChevron = false,
                    divider = false,
                ),
            ) {
                paper.pauseBuzz(BUZZ_PAUSE_MS)
            }
        }
    }
}
