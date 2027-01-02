package net.maxritter.paperquiet

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

@Composable
fun MainActivity.AppOptionsSheet(app: Entry, close: () -> Unit) {
    tick
    val c = paper.state
    val pkg = app.pkg
    val isProtected = paper.protected(pkg)
    val alias = paper.prefs.getString("label.${app.id}", "").orEmpty()
    val isOnHome = app.id in c.pinned && pkg !in c.hidden
    var replacing by remember(app.id) { mutableStateOf(false) }

    if (replacing) {
        ReplaceFavoritePicker(
            target = app,
            displayTitle = alias.ifEmpty { app.label },
            onBack = { replacing = false },
            onPick = { replacement ->
                paper.change(c.replacePinned(app.id, replacement))
                close()
            },
        )
        return
    }

    Page(word(R.string.app_options), close) {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(app, 32)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Type(alias.ifEmpty { app.label }, 24, face)
                if (alias.isNotEmpty() && alias != app.label) {
                    Type(app.label, 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
                }
            }
        }

        if (isProtected) {
            Spacer(Modifier.height(10.dp))
            PaperCard {
                Line(
                    word(R.string.always_quiet_and_color),
                    RowStyle(icon = Mark.Shield, showChevron = false, divider = false),
                )
            }
        } else {
            AppFocusOptions(c, pkg)
        }

        SettingsGroup(word(R.string.home_screen)) {
            Personalize(app)
            if (isOnHome) {
                Line(
                    word(R.string.replace_on_home),
                    RowStyle(icon = Mark.Reorder),
                ) {
                    replacing = true
                }
            }
            SwitchLine(
                word(R.string.favorite),
                checked = isOnHome,
                style = RowStyle(icon = Mark.Star, divider = !isProtected),
            ) {
                paper.change(c.toggleFavorite(app))
            }
            if (!isProtected) {
                SwitchLine(
                    word(R.string.hide_from_home),
                    checked = pkg in c.hidden,
                    style = RowStyle(icon = Mark.Eye, divider = false),
                ) {
                    paper.change(c.copy(hidden = c.hidden.flip(pkg)))
                }
            }
        }

        ShortcutList(app)

        Spacer(Modifier.height(16.dp))
        PaperCard {
            Line(
                word(R.string.app_info),
                RowStyle(icon = Mark.Info, external = true, divider = false),
            ) {
                system(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri()))
            }
        }
    }
}

@Composable
private fun MainActivity.ReplaceFavoritePicker(
    target: Entry,
    displayTitle: String,
    onBack: () -> Unit,
    onPick: (Entry) -> Unit,
) {
    val c = paper.state
    val haptic = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    var query by rememberSaveable(target.id) { mutableStateOf("") }
    val listState = rememberSaveable(target.id, saver = LazyListState.Saver) { LazyListState() }
    val candidates =
        remember(apps, target.id, tick) {
            buildAppIndex(
                entries = apps.filterNot { it.id == target.id },
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = false,
            )
        }
    val filtered = remember(query, candidates) { filterIndexedApps(candidates, query) }
    val sections = remember(candidates) { lettersFor(candidates.map { it.displayLabel }) }

    BackHandler {
        if (query.isNotEmpty()) {
            focus.clearFocus()
            query = ""
        } else {
            onBack()
        }
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(word(R.string.replace_with_app, displayTitle), onBack)
        SearchField(value = query, onValueChange = { query = it }, onSearch = { focus.clearFocus() })
        if (filtered.isEmpty()) {
            Hint(word(R.string.no_matching_apps))
            return
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.key }) { item ->
                    ReplaceFavoriteRow(item, c) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPick(item.entry)
                    }
                }
            }
            if (query.isEmpty() && sections.size > 1) LetterRail(sections, listState)
        }
    }
}

@Composable
private fun ReplaceFavoriteRow(item: IndexedApp, c: Choices, onClick: () -> Unit) {
    val alreadyPinned = item.entry.id in c.pinned && item.entry.pkg !in c.hidden
    val subtitle =
        when {
            item.entry.pkg in c.hidden -> word(R.string.hidden_caption)
            item.displayLabel != item.originalLabel -> item.originalLabel
            else -> ""
        }
    AppPickerRow(
        PickerRowSpec(
            item = item,
            subtitle = subtitle,
            role = Role.Button,
            onClick = onClick,
            trailing = {
                if (alreadyPinned) StatusPill(word(R.string.swap_action))
            },
        )
    )
}

@Composable
private fun MainActivity.AppFocusOptions(c: Choices, pkg: String) {
    val kind = paper.kindOf(pkg)
    val buzzing = c.buzzes(pkg, kind)
    val customBuzz = c.buzzIsCustom(pkg)
    val graySupported = supportsSystemGrayscale()
    val mode = c.grayMode(pkg)
    val modesMissing =
        graySupported && mode != AppGray.Color && accessState(Access.Modes) != AccessState.Granted
    val a11yMissing =
        graySupported && mode != AppGray.Color && !isAccessReady(Access.Accessibility)

    SettingsGroup(word(R.string.focus)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Type(word(R.string.gentle_buzz), 17, Modifier.weight(1f))
                if (customBuzz) {
                    Action(word(R.string.reset), Mark.Reset) {
                        paper.change(c.withBuzz(pkg, kind.buzz, kind))
                    }
                } else {
                    Type(word(R.string.smart_default), 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedControl(
                listOf(
                    Segment(true, word(R.string.buzz_on), Mark.Waves),
                    Segment(false, word(R.string.buzz_quiet), Mark.BellOff),
                ),
                selected = buzzing,
            ) { on ->
                paper.change(c.withBuzz(pkg, on, kind))
            }
        }
        CardDivider(16.dp)
        if (graySupported) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Type(word(R.string.grayscale), 17)
                Spacer(Modifier.height(8.dp))
                GrayscaleVisualCue(mode)
                Spacer(Modifier.height(8.dp))
                SegmentedControl(graySegments(), selected = mode) { next ->
                    paper.change(c.withGrayMode(pkg, next))
                }
                Hint(grayModeHint(mode))
            }
            if (modesMissing) {
                CardDivider(16.dp)
                PermissionRow(permissionItem(Access.Modes), divider = a11yMissing)
            }
            if (a11yMissing) {
                if (!modesMissing) CardDivider(16.dp)
                PermissionRow(permissionItem(Access.Accessibility), divider = false)
            }
            CardDivider(16.dp)
        } else {
            Line(
                word(R.string.grayscale),
                RowStyle(
                    icon = Mark.AlwaysGray,
                    caption = word(R.string.requires_android_15_short),
                    showChevron = false,
                ),
            )
        }
        SwitchLine(
            word(R.string.pause_before_opening),
            checked = c.pauseBeforeOpen(pkg),
            style =
                RowStyle(
                    icon = Mark.Pause,
                    caption = word(R.string.pause_before_opening_hint),
                    divider = false,
                ),
        ) {
            paper.change(c.copy(pausedOpen = c.pausedOpen.flip(pkg)))
        }
    }
}

internal fun grayModeHint(mode: AppGray): String =
    when (mode) {
        AppGray.Color -> word(R.string.gray_mode_color_hint)
        AppGray.Always -> word(R.string.gray_mode_always_hint)
        AppGray.DoomScroll -> word(R.string.gray_mode_doom_hint)
    }
