package net.maxritter.paperquiet

import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import java.text.Normalizer
import java.util.Locale

private val accentMarks = Regex("\\p{M}+")

fun String.lookup() =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(accentMarks, "")
        .replace("ß", "ss")
        .trim()

fun MainActivity.shortcuts(app: Entry): List<ShortcutInfo> = runCatching {
    val launcher = service<LauncherApps>()
    if (!launcher.hasShortcutHostPermission()) return emptyList()
    launcher
        .getShortcuts(
            LauncherApps.ShortcutQuery()
                .setPackage(app.pkg)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST),
            Process.myUserHandle(),
        )
        .orEmpty()
        .filter { it.isEnabled && !it.shortLabel.isNullOrBlank() }
        .sortedBy { it.rank }
}
    .getOrDefault(emptyList())

@Composable
fun MainActivity.Personalize(app: Entry) {
    val key = "label.${app.id}"
    var draft by remember(app.id) { mutableStateOf(paper.prefs.getString(key, "").orEmpty()) }
    var editing by remember { mutableStateOf(false) }
    if (!editing) {
        Line(
            word(R.string.name_on_home),
            RowStyle(icon = Mark.Pencil, caption = draft.ifEmpty { app.label }),
        ) {
            editing = true
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            BasicTextField(
                draft,
                { draft = it.take(32) },
                singleLine = true,
                modifier =
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).semantics {
                        contentDescription = word(R.string.name_on_home)
                    },
                cursorBrush = SolidColor(ink),
                textStyle = TextStyle(fontSize = 21.sp, fontFamily = face, color = ink),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (draft.isBlank()) {
                            Type(app.label, 21, TypeSpec(font = face, color = ink.copy(alpha = .6f)))
                        }
                        field()
                    }
                },
            )
            Rule()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Action(word(R.string.reset), Mark.Reset) { draft = "" }
                Action(word(R.string.save), Mark.Check) {
                    draft = draft.trim()
                    paper.prefs.edit { if (draft.isEmpty()) remove(key) else putString(key, draft) }
                    editing = false
                }
            }
        }
        CardDivider(52.dp)
    }
}

@Composable
fun MainActivity.ShortcutList(app: Entry) {
    // Declared actions only. No recent contacts, suggested conversations or history.
    val actions = remember(app.id, tick) { shortcuts(app) }
    if (actions.isEmpty()) return
    SettingsGroup(word(R.string.shortcuts)) {
        actions.forEachIndexed { idx, action ->
            Line(
                action.shortLabel.toString(),
                RowStyle(icon = Mark.External, divider = idx < actions.lastIndex),
            ) {
                launch(app, action)
            }
        }
    }
}
