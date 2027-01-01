package net.maxritter.paperquiet

import android.content.Intent
import android.provider.AlarmClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

enum class TapSlot(val prefKey: String, private val titleId: Int, val icon: Mark) {
    Clock("tapApp.clock", R.string.clock_slot, Mark.Clock),
    Calendar("tapApp.calendar", R.string.calendar, Mark.Calendar),
    Weather("tapApp.weather", R.string.weather, Mark.SunCloud);

    val title
        get() = word(titleId)
}

internal fun resolveTapApp(customPkg: String?, apps: List<Entry>): Entry? {
    val pkg = customPkg?.trim().orEmpty()
    if (pkg.isEmpty()) return null
    return apps.firstOrNull { it.pkg == pkg }
}

internal fun MainActivity.selectedTapApp(slot: TapSlot): Entry? =
    resolveTapApp(paper.prefs.getString(slot.prefKey, null), apps)

internal fun MainActivity.tapAppDisplayName(entry: Entry): String =
    paper.prefs.getString("label.${entry.id}", "").orEmpty().ifBlank { entry.label }

internal fun MainActivity.tapAppLabel(slot: TapSlot): String =
    selectedTapApp(slot)?.let { tapAppDisplayName(it) } ?: word(R.string.tap_app_automatic)

internal fun MainActivity.tapClickLabel(slot: TapSlot, defaultLabelId: Int): String =
    selectedTapApp(slot)?.let { word(R.string.open_app_action, tapAppDisplayName(it)) }
        ?: word(defaultLabelId)

internal fun MainActivity.setTapApp(slot: TapSlot, pkg: String?) {
    paper.prefs.edit {
        if (pkg.isNullOrBlank()) remove(slot.prefKey) else putString(slot.prefKey, pkg)
    }
    tick++
}

internal fun MainActivity.homeShortcutsSummary(): String {
    val custom = TapSlot.entries.count { selectedTapApp(it) != null }
    return if (custom == 0) word(R.string.tap_app_automatic) else word(R.string.custom_choice)
}

fun MainActivity.openClock() {
    selectedTapApp(TapSlot.Clock)?.let {
        launch(it)
        return
    }
    openDestination(Intent(AlarmClock.ACTION_SHOW_ALARMS))
}

fun MainActivity.openWeather() {
    selectedTapApp(TapSlot.Weather)?.let {
        launch(it)
        return
    }
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_WEATHER)
    val pkg = intent.resolveActivity(packageManager)?.packageName
    val app = pkg?.let { p -> apps.firstOrNull { it.pkg == p } }
    if (app != null) {
        launch(app)
        return
    }
    if (runCatching { startActivity(intent) }.isFailure) {
        go(Screen.Weather)
    }
}

@Composable
fun MainActivity.HomeShortcutsScreen() {
    tick
    var picking by remember { mutableStateOf<TapSlot?>(null) }

    val activeSlot = picking
    if (activeSlot != null) {
        TapAppPicker(
            slot = activeSlot,
            onBack = { picking = null },
            onSelect = { pkg ->
                setTapApp(activeSlot, pkg)
                picking = null
            },
        )
        return
    }

    Page(word(R.string.home_shortcuts), ::back) {
        Hint(word(R.string.home_shortcuts_hint))
        Spacer(Modifier.height(6.dp))
        PaperCard {
            TapSlot.entries.forEachIndexed { idx, slot ->
                Line(
                    slot.title,
                    RowStyle(
                        icon = slot.icon,
                        caption = tapAppLabel(slot),
                        divider = idx < TapSlot.entries.lastIndex,
                    ),
                ) {
                    picking = slot
                }
            }
        }
    }
}

@Composable
internal fun MainActivity.TapAppPicker(
    slot: TapSlot,
    onBack: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    val focus = LocalFocusManager.current
    var query by rememberSaveable(slot.name) { mutableStateOf("") }
    val listState = rememberSaveable(slot.name, saver = LazyListState.Saver) { LazyListState() }
    val selectedPkg = selectedTapApp(slot)?.pkg
    val candidates =
        remember(apps, tick) {
            buildAppIndex(
                entries = apps,
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = true,
            )
        }
    val filtered = remember(query, candidates) { filterIndexedApps(candidates, query) }
    val sections = remember(candidates) { lettersFor(candidates.map { it.displayLabel }) }
    val showAutomatic = query.isBlank()

    BackHandler {
        if (query.isNotEmpty()) {
            focus.clearFocus()
            query = ""
        } else {
            onBack()
        }
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(slot.title, onBack)
        SearchField(value = query, onValueChange = { query = it }, onSearch = { focus.clearFocus() })
        if (filtered.isEmpty() && !showAutomatic) {
            Hint(word(R.string.no_matching_apps))
            return
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (showAutomatic) {
                    item("tap_slot_automatic") {
                        AutomaticTapRow(selected = selectedPkg == null) { onSelect(null) }
                    }
                }
                items(filtered, key = { it.key }) { item ->
                    SelectableTapAppRow(
                        item = item,
                        selected = item.entry.pkg == selectedPkg,
                    ) {
                        onSelect(item.entry.pkg)
                    }
                }
            }
            if (query.isEmpty() && sections.size > 1) {
                Spacer(Modifier.width(6.dp))
                LetterRail(sections, listState, indexOffset = if (showAutomatic) 1 else 0)
            }
        }
    }
}

@Composable
private fun SelectableTapAppRow(item: IndexedApp, selected: Boolean, onClick: () -> Unit) {
    val maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1
    val subtitle = if (item.displayLabel != item.originalLabel) item.originalLabel else ""
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(item.entry, 24)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Type(item.displayLabel, 18, TypeSpec(lines = maxLines))
            if (subtitle.isNotEmpty()) {
                Type(subtitle, 14, TypeSpec(color = ink.copy(alpha = 0.74f), lines = 1))
            }
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Sign(Mark.Check, 18)
        }
    }
    CardDivider(38.dp)
}

@Composable
private fun AutomaticTapRow(selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Sign(Mark.Reset, 22)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Type(word(R.string.tap_app_automatic), 18, TypeSpec(lines = 1))
            Type(
                word(R.string.tap_app_automatic_hint),
                14,
                TypeSpec(color = ink.copy(alpha = 0.74f), lines = 1),
            )
        }
        if (selected) {
            Spacer(Modifier.width(10.dp))
            Sign(Mark.Check, 18)
        }
    }
    CardDivider(38.dp)
}
