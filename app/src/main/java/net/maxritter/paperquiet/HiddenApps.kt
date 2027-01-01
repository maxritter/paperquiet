package net.maxritter.paperquiet

import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.Role

@Composable
fun MainActivity.HiddenAppsScreen() {
    tick
    val c = paper.state
    val allRows =
        remember(apps, tick) {
            buildAppIndex(
                entries = apps.filterNot { paper.protected(it.pkg) },
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = true,
            )
        }
    val hidden = remember(allRows, c.hidden) { allRows.filter { it.entry.pkg in c.hidden } }
    val tabLabel = "${word(R.string.hidden_caption)} · ${hidden.size}"

    AppPicker(
        PickerConfig(
            title = word(R.string.hidden_apps),
            allRows = allRows,
            selectedRows = hidden,
            selectedTabLabel = tabLabel,
            onBack = ::back,
            notice = { Hint(word(R.string.hidden_apps_hint)) },
            rowContent = { item ->
                val pkg = item.entry.pkg
                val isHidden = pkg in c.hidden
                AppPickerRow(
                    PickerRowSpec(
                        item = item,
                        subtitle = if (item.displayLabel != item.originalLabel) item.originalLabel else "",
                        role = Role.Checkbox,
                        onClick = { paper.change(c.copy(hidden = c.hidden.flip(pkg))) },
                        onLongClick = { details(item.entry) },
                        trailing = {
                            Checkbox(
                                checked = isHidden,
                                onCheckedChange = null,
                                colors =
                                    CheckboxDefaults.colors(
                                        checkedColor = ink,
                                        checkmarkColor = sheet,
                                        uncheckedColor = ink.copy(alpha = 0.55f),
                                    ),
                            )
                        },
                    )
                )
            },
        )
    )
}
