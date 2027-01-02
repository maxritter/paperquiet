package net.maxritter.paperquiet

import android.app.AlertDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

enum class Section(private val titleId: Int) {
    Home(R.string.home_screen),
    Focus(R.string.focus),
    Setup(R.string.setup);

    val title
        get() = word(titleId)
}

private fun howMany(n: Int) =
    when (n) {
        0 -> word(R.string.off)
        1 -> word(R.string.one_app)
        else -> word(R.string.app_count, n)
    }

@Composable
fun MainActivity.SettingsSheet() {
    tick
    val c = paper.state
    val favCount = remember(apps, c.pinned, c.hidden) { visibleFavorites(apps, c).size }
    val hiddenCount =
        remember(apps, c.hidden) {
            apps.distinctBy { it.pkg }.filterNot { paper.protected(it.pkg) }.count { it.pkg in c.hidden }
        }
    val buzzSummary =
        when {
            paper.reminderSeconds == 0 -> word(R.string.off)
            c.hasCustomBuzz -> buzzIntervalLabel(paper.reminderSeconds)
            else -> "${buzzIntervalLabel(paper.reminderSeconds)} · ${word(R.string.smart_short)}"
        }
    val graySummary =
        if (!supportsSystemGrayscale()) word(R.string.requires_android_15_short)
        else howMany(c.grayAppCount)

    Page(word(R.string.settings), ::back) {
        SettingsAttentionCard()
        FocusPauseCard()

        SettingsGroup(Section.Home.title) {
            Line(
                word(R.string.favorites),
                RowStyle(icon = Mark.Star, caption = word(R.string.on_home_count, favCount)),
            ) {
                go(Screen.Favorites)
            }
            Line(
                word(R.string.appearance),
                RowStyle(
                    icon = Mark.Paper,
                    caption = "${c.stock.displayName} · ${c.toneMode().label}",
                ),
            ) {
                go(Screen.Appearance)
            }
            CalendarSettingsToggle()
            Line(
                word(R.string.weather),
                RowStyle(icon = Mark.SunCloud, caption = paper.weather.settingsCaption()),
            ) {
                go(Screen.Weather)
            }
            Line(
                word(R.string.home_shortcuts),
                RowStyle(icon = Mark.External, caption = word(R.string.home_shortcuts_caption)),
            ) {
                go(Screen.HomeShortcuts)
            }
            Line(
                word(R.string.hidden_apps),
                RowStyle(
                    icon = Mark.Eye,
                    caption = if (hiddenCount == 0) word(R.string.none) else howMany(hiddenCount),
                    divider = false,
                ),
            ) {
                go(Screen.HiddenApps)
            }
        }

        SettingsGroup(Section.Focus.title) {
            Line(
                word(R.string.gentle_buzz),
                RowStyle(icon = Mark.Waves, caption = buzzSummary),
            ) {
                go(Screen.Buzz)
            }
            if (supportsSystemGrayscale()) {
                Line(
                    word(R.string.grayscale),
                    RowStyle(icon = Mark.AlwaysGray, caption = graySummary, divider = false),
                ) {
                    go(Screen.Grayscale)
                }
            } else {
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

        SettingsSetupGroup()

        Spacer(Modifier.height(16.dp))
        PaperCard {
            Line(
                word(R.string.turn_off_all_controls),
                RowStyle(icon = Mark.Power, showChevron = false, divider = false),
            ) {
                confirmReset()
            }
        }
    }
}

@Composable
private fun MainActivity.SettingsAttentionCard() {
    val needHome = !isHome()
    val missing = missingNeededCount()
    if (!needHome && missing == 0) return
    Spacer(Modifier.height(14.dp))
    PaperCard {
        if (needHome) {
            Line(
                word(R.string.set_as_default_launcher),
                RowStyle(icon = Mark.Home, divider = missing > 0),
            ) {
                requestAccess(Access.Home)
            }
        }
        if (missing > 0) {
            Line(
                word(R.string.permissions),
                RowStyle(
                    icon = Mark.Key,
                    caption = word(R.string.permissions_to_set_up, missing),
                    showChevron = false,
                    divider = false,
                    trailing = {
                        StatusPill(word(R.string.set_up), Mark.Next, StatusEmphasis.Filled)
                    },
                ),
            ) {
                go(Screen.Setup)
            }
        }
    }
}

@Composable
private fun MainActivity.SettingsSetupGroup() {
    val missing = missingNeededCount()
    SettingsGroup(Section.Setup.title) {
        if (missing == 0) {
            Line(
                word(R.string.permissions),
                RowStyle(
                    icon = Mark.Key,
                    trailing = { Sign(Mark.Check, 16, ink.copy(alpha = 0.74f)) },
                ),
            ) {
                go(Screen.Setup)
            }
        }
        if (isHome()) {
            Line(
                word(R.string.default_launcher),
                RowStyle(icon = Mark.Home, caption = "Paperquiet"),
            ) {
                requestAccess(Access.Home, allowManageWhenGranted = true)
            }
        }
        LanguageRow()
        if (paper.purchase.direct) {
            Line(
                word(R.string.trial_and_license),
                RowStyle(icon = Mark.Card, caption = paper.purchase.label),
            ) {
                showLicense = true
            }
        }
        Line(word(R.string.setup_guide), RowStyle(icon = Mark.Tasks)) {
            paper.prefs.edit { putInt("setupStep", 0) }
            showWelcome = true
        }
        Line(word(R.string.about_paperquiet), RowStyle(icon = Mark.Info)) { showAbout = true }
        Line(
            word(R.string.android_settings),
            RowStyle(icon = Mark.Settings, external = true, divider = false),
        ) {
            system(Intent(Settings.ACTION_SETTINGS))
        }
    }
}

@Composable
private fun MainActivity.LanguageRow() {
    val selected = Words.selectedLanguageTag(this)
    val reduced = rememberReducedMotion()
    var expanded by remember { mutableStateOf(false) }
    val chevronAngle by
        animateFloatAsState(
            targetValue = if (expanded) 180f else 0f,
            animationSpec = tween(motionMs(PAPER_FAST_MS, reduced), easing = PaperEase),
            label = "langChevron",
        )
    val currentLabel =
        when (selected) {
            "de" -> "Deutsch"
            "en" -> "English"
            else -> word(R.string.system)
        }
    Line(
        word(R.string.language),
        RowStyle(
            icon = Mark.Translate,
            caption = currentLabel,
            showChevron = false,
            divider = !expanded,
            trailing = {
                androidx.compose.foundation.layout.Box(Modifier.rotate(chevronAngle)) {
                    Sign(Mark.Down, 18, ink.copy(alpha = 0.65f))
                }
            },
        ),
    ) {
        expanded = !expanded
    }
    val expandMs = motionMs(160, reduced)
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(expandMs)) + expandVertically(tween(expandMs)),
        exit = fadeOut(tween(expandMs)) + shrinkVertically(tween(expandMs)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                SegmentedControl(
                    listOf(
                        Segment("", word(R.string.system)),
                        Segment("de", "Deutsch"),
                        Segment("en", "English"),
                    ),
                    selected = selected,
                ) { next ->
                    if (next != selected) {
                        Words.setLanguageTag(this@LanguageRow, next)
                    }
                }
            }
            CardDivider(52.dp)
        }
    }
}

fun MainActivity.confirmReset() {
    AlertDialog.Builder(this)
        .setTitle(word(R.string.confirm_controls_off))
        .setMessage(word(R.string.clear_controls_message))
        .setNegativeButton(word(R.string.cancel), null)
        .setPositiveButton(word(R.string.turn_off)) { _, _ ->
            paper.reset()
            home()
        }
        .show()
}
