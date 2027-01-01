package net.maxritter.paperquiet

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
fun MainActivity.BuzzAppsScreen() {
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
    val buzzing = remember(allRows, c.buzzOn, c.buzzOff) {
        allRows.filter { paper.appBuzzes(it.entry.pkg) }
    }
    val tabLabel = "${word(R.string.buzzing_tab)} · ${buzzing.size}"

    AppPicker(
        PickerConfig(
            title = word(R.string.buzz_apps),
            allRows = allRows,
            selectedRows = buzzing,
            selectedTabLabel = tabLabel,
            onBack = ::back,
            notice = { BuzzAppsNotice(c) },
            rowContent = { item ->
                val pkg = item.entry.pkg
                val kind = paper.kindOf(pkg)
                val active = c.buzzes(pkg, kind)
                val subtitle =
                    word(
                        if (c.buzzIsCustom(pkg)) R.string.custom_choice
                        else R.string.smart_default
                    )
                AppPickerRow(
                    PickerRowSpec(
                        item = item,
                        subtitle = subtitle,
                        role = Role.Checkbox,
                        onClick = { paper.change(c.withBuzz(pkg, !active, kind)) },
                        onLongClick = { details(item.entry) },
                        trailing = {
                            Checkbox(
                                checked = active,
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

@Composable
private fun MainActivity.BuzzAppsNotice(c: Choices) {
    Column(Modifier.fillMaxWidth()) {
        if (!paper.guarding) {
            PaperCard(Modifier.padding(top = 8.dp)) {
                Line(
                    word(R.string.accessibility),
                    RowStyle(
                        icon = Mark.Accessibility,
                        caption = word(R.string.buzz_accessibility_hint),
                        divider = false,
                        trailing = { StatusPill(word(R.string.set_up), emphasis = StatusEmphasis.Outlined) },
                    ),
                ) {
                    requestAccess(Access.Accessibility)
                }
            }
        }
        if (c.hasCustomBuzz) {
            Action(word(R.string.reset_to_smart_defaults), Mark.Reset) {
                paper.change(c.smartBuzz())
            }
        }
    }
}
