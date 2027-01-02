package net.maxritter.paperquiet

import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

enum class ToneMode(private val labelId: Int, val icon: Mark) {
    Light(R.string.light, Mark.Full),
    Dark(R.string.dark, Mark.Quiet),
    System(R.string.system, Mark.Device);

    val label
        get() = word(labelId)
}

internal fun Choices.toneMode(): ToneMode =
    when {
        followSystem -> ToneMode.System
        inverted -> ToneMode.Dark
        else -> ToneMode.Light
    }

@Composable
fun MainActivity.StockChoiceRow() {
    val c = paper.state
    val stacked = LocalDensity.current.fontScale > 1.5f
    if (stacked) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (stock in Stock.entries) {
                StockOptionCard(stock, selected = stock == c.stock, Modifier.fillMaxWidth()) {
                    paper.change(c.withStock(stock))
                }
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Max).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (stock in Stock.entries) {
                StockOptionCard(
                    stock = stock,
                    selected = stock == c.stock,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    paper.change(c.withStock(stock))
                }
            }
        }
    }
}

@Composable
private fun StockOptionCard(stock: Stock, selected: Boolean, modifier: Modifier, onSelect: () -> Unit) {
    ChoiceCard(selected = selected, onSelect = onSelect, modifier = modifier.heightIn(min = 56.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Type(stock.displayName, 20, stock.face, Modifier.weight(1f))
            if (selected) Sign(Mark.Check, 18)
        }
    }
}

@Composable
fun MainActivity.AlignSelector() {
    val c = paper.state
    val segments = HomeAlign.entries.map { Segment(it, it.label, it.icon) }
    SegmentedControl(segments, selected = c.align) { align ->
        paper.change(c.copy(align = align))
    }
}

@Composable
fun MainActivity.ToneSelector() {
    val c = paper.state
    val segments = ToneMode.entries.map { Segment(it, it.label, it.icon) }
    SegmentedControl(segments, selected = c.toneMode()) { mode ->
        paper.change(
            c.copy(
                followSystem = mode == ToneMode.System,
                inverted = mode == ToneMode.Dark,
            )
        )
    }
}

@Composable
fun MainActivity.AppearanceScreen() {
    val c = paper.state
    val effectiveDark = LocalChoices.current.inverted
    var hideBar by remember { mutableStateOf(paper.prefs.getBoolean("hideBar", true)) }
    val showEvent = remember(tick) { paper.prefs.getBoolean("nextEvent", false) }
    val showWeather = paper.weather.config.configured

    Page(word(R.string.appearance), ::back) {
        Spacer(Modifier.height(14.dp))
        LiveHomePreview(
            HomePreviewState(
                stock = c.stock,
                align = c.align,
                inverted = effectiveDark,
                showIcons = c.icons,
                showEvent = showEvent,
                showWeather = showWeather,
            )
        )

        Spacer(Modifier.height(16.dp))
        Type(word(R.string.paper_style), 20, face, Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
        StockChoiceRow()

        Spacer(Modifier.height(16.dp))
        Type(word(R.string.alignment), 20, face, Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
        AlignSelector()

        Spacer(Modifier.height(16.dp))
        Type(word(R.string.light_and_dark), 20, face, Modifier.padding(horizontal = 2.dp, vertical = 6.dp))
        ToneSelector()

        SettingsGroup(word(R.string.display)) {
            val iconLabel =
                word(
                    if (c.align == HomeAlign.Center) R.string.icons_in_all_apps
                    else R.string.app_icons
                )
            SwitchLine(iconLabel, checked = c.icons, style = RowStyle(icon = Mark.Apps)) {
                paper.change(c.copy(icons = it))
            }
            SwitchLine(
                word(R.string.hide_status_bar),
                checked = hideBar,
                style = RowStyle(icon = Mark.StatusBar, divider = false),
            ) { next ->
                hideBar = next
                paper.prefs.edit { putBoolean("hideBar", next) }
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                val mask = WindowInsetsCompat.Type.statusBars()
                if (next) bars.hide(mask) else bars.show(mask)
            }
        }
    }
}
