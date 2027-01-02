package net.maxritter.paperquiet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun cardFill() = ink.copy(alpha = if (LocalChoices.current.inverted) 0.06f else 0.04f)

@Composable
internal fun trackFill() = ink.copy(alpha = if (LocalChoices.current.inverted) 0.09f else 0.06f)

@Composable
internal fun selectedWash() = ink.copy(alpha = if (LocalChoices.current.inverted) 0.11f else 0.08f)

@Composable
internal fun insetDividerColor() =
    ink.copy(alpha = if (LocalChoices.current.inverted) 0.14f else 0.12f)

@Composable
fun PaperCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val borderAlpha = if (LocalChoices.current.inverted) 0.14f else 0.12f
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill(), shape)
            .border(0.8.dp, ink.copy(alpha = borderAlpha), shape),
        content = content,
    )
}

@Composable
fun SettingsGroup(title: String, count: String = "", content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(18.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Type(title, 20, face, Modifier.weight(1f).semantics { heading() })
        if (count.isNotEmpty()) {
            Type(count, 14, TypeSpec(color = ink.copy(alpha = 0.74f), lines = 1))
        }
    }
    PaperCard(content = content)
}

@Composable
fun CardDivider(startInset: Dp = 16.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startInset),
        thickness = Dp.Hairline,
        color = insetDividerColor(),
    )
}

enum class StatusEmphasis {
    Plain,
    Outlined,
    Filled,
}

@Composable
fun StatusPill(label: String, icon: Mark? = null, emphasis: StatusEmphasis = StatusEmphasis.Plain) {
    val shape = RoundedCornerShape(8.dp)
    val fg = if (emphasis == StatusEmphasis.Filled) sheet else ink
    val textColor = if (emphasis == StatusEmphasis.Plain) ink.copy(alpha = 0.74f) else fg
    val boxMod =
        when (emphasis) {
            StatusEmphasis.Filled -> Modifier.background(ink, shape).padding(horizontal = 10.dp, vertical = 5.dp)
            StatusEmphasis.Outlined ->
                Modifier.border(1.dp, ink.copy(alpha = 0.38f), shape)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            StatusEmphasis.Plain -> Modifier
        }
    Row(boxMod, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Sign(icon, 14, textColor)
            Spacer(Modifier.width(5.dp))
        }
        Type(label, 14, TypeSpec(color = textColor, lines = 1))
    }
}

data class RowStyle(
    val icon: Mark? = null,
    val caption: String = "",
    val showChevron: Boolean = true,
    val external: Boolean = false,
    val divider: Boolean = true,
    val minHeight: Dp = 58.dp,
    val trailing: (@Composable () -> Unit)? = null,
)

@Composable
private fun RowScope.RowLead(label: String, style: RowStyle) {
    if (style.icon != null) {
        Sign(style.icon, 22)
        Spacer(Modifier.width(14.dp))
    }
    Column(Modifier.weight(1f)) {
        Type(label, 17)
        if (style.caption.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Type(style.caption, 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
        }
    }
}

@Composable
fun Line(label: String, style: RowStyle = RowStyle(), onTap: (() -> Unit)? = null) {
    val mod =
        Modifier.fillMaxWidth()
            .heightIn(min = style.minHeight)
            .then(if (onTap != null) Modifier.clickable(role = Role.Button, onClick = onTap) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    Row(mod, verticalAlignment = Alignment.CenterVertically) {
        RowLead(label, style)
        style.trailing?.let {
            Spacer(Modifier.width(10.dp))
            it()
        }
        val arrow =
            when {
                style.external -> Mark.External
                style.showChevron && onTap != null -> Mark.Next
                else -> null
            }
        if (arrow != null) {
            Spacer(Modifier.width(8.dp))
            Sign(arrow, 17, ink.copy(alpha = 0.65f))
        }
    }
    if (style.divider) CardDivider(if (style.icon != null) 52.dp else 16.dp)
}

@Composable
fun SwitchLine(
    label: String,
    checked: Boolean,
    style: RowStyle = RowStyle(showChevron = false),
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = style.minHeight)
            .toggleable(checked, role = Role.Switch) { onToggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLead(label, style)
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = sheet,
                    checkedTrackColor = ink,
                    checkedBorderColor = ink,
                    uncheckedThumbColor = ink.copy(alpha = 0.58f),
                    uncheckedTrackColor = ink.copy(alpha = 0.08f),
                    uncheckedBorderColor = ink.copy(alpha = 0.30f),
                ),
        )
    }
    if (style.divider) CardDivider(if (style.icon != null) 52.dp else 16.dp)
}

@Composable
fun CheckLine(
    label: String,
    checked: Boolean,
    style: RowStyle = RowStyle(showChevron = false),
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Checkbox) { onToggle(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLead(label, style)
        Spacer(Modifier.width(10.dp))
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors =
                CheckboxDefaults.colors(
                    checkedColor = ink,
                    checkmarkColor = sheet,
                    uncheckedColor = ink.copy(alpha = 0.55f),
                ),
        )
    }
    if (style.divider) CardDivider(if (style.icon != null) 52.dp else 16.dp)
}

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSearch: (() -> Unit)? = null,
    placeholder: String = word(R.string.search_apps),
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = ink.copy(alpha = if (focused) 0.45f else 0.14f)
    Row(
        Modifier.fillMaxWidth()
            .padding(vertical = 8.dp)
            .heightIn(min = 54.dp)
            .clip(shape)
            .background(trackFill(), shape)
            .border(1.dp, borderColor, shape)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Sign(Mark.Search, 20, ink.copy(alpha = 0.72f))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            textStyle = TextStyle(fontFamily = Sans, color = ink, fontSize = 18.sp),
            cursorBrush = SolidColor(ink),
            modifier =
                Modifier.weight(1f)
                    .padding(vertical = 12.dp)
                    .onFocusChanged { focused = it.isFocused },
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isBlank()) {
                        Type(placeholder, 18, TypeSpec(color = ink.copy(alpha = 0.72f), lines = 1))
                    }
                    field()
                }
            },
        )
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(48.dp)
                    .clickable { onValueChange("") }
                    .semantics { contentDescription = word(R.string.clear_query) },
                contentAlignment = Alignment.Center,
            ) {
                Sign(Mark.Close, 18, ink.copy(alpha = 0.74f))
            }
        }
    }
}
