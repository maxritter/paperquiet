package net.maxritter.paperquiet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private data class WideFavParams(
    val selected: List<Entry>,
    val broad: Boolean,
    val scale: Float,
    val index: Int,
    val onIndexChange: (Int) -> Unit,
)

@Composable
internal fun MainActivity.WideHome(now: ZonedDateTime, selected: List<Entry>, scale: Float) {
    val c = paper.state
    var index by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val broad = maxWidth > 630.dp && maxHeight > 490.dp
        val verticalPad =
            if (broad) ((maxHeight - 470.dp) / 4).coerceIn(28.dp, 110.dp) else 0.dp
        Column(Modifier.fillMaxSize().padding(vertical = verticalPad)) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WideClockColumn(now, broad, c.stock != Stock.Bare, Modifier.weight(1f))
                Spacer(Modifier.width(if (broad) 68.dp else 22.dp))
                WideFavoritesContent(
                    WideFavParams(selected, broad, scale, index) { index = it },
                    Modifier.weight(1.03f),
                )
            }
            if (c.stock != Stock.Bare) Rule(true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HomeButton(word(R.string.all_apps), Mark.Apps, scale > 1.3f) { go(Screen.Apps) }
                HomeButton(word(R.string.settings), Mark.Settings, scale > 1.3f) { go(Screen.Settings) }
            }
        }
    }
}

@Composable
private fun MainActivity.WideClockColumn(
    now: ZonedDateTime,
    broad: Boolean,
    showOrnament: Boolean,
    modifier: Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Type(
                now.format(DateTimeFormatter.ofPattern("HH:mm")),
                if (broad) 67 else 34,
                TypeSpec(font = face, lines = 1),
                Modifier.weight(1f).clickable(
                    onClickLabel = tapClickLabel(TapSlot.Clock, R.string.alarms)
                ) {
                    openClock()
                },
            )
            if (broad && showOrnament) {
                Horizon(now.hour, now.minute, Modifier.width(110.dp).height(66.dp))
            }
        }
        if (showOrnament) Rule()
        HomeFolioRow(now, !broad, centered = false)
        HomeEvent(now, centered = false)
        if (paper.issue != null) {
            Action(word(R.string.check_grayscale_settings), Mark.AlwaysGray) { go(Screen.Grayscale) }
        }
    }
}

@Composable
private fun MainActivity.WideFavoritesContent(params: WideFavParams, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val rowHeight = (if (params.broad) 60.dp else 52.dp) * params.scale.coerceIn(1f, 1.3f)
        val count = ((maxHeight - 58.dp) / rowHeight).toInt().coerceAtLeast(1)
        val total = ((params.selected.size + count - 1) / count).coerceAtLeast(1)
        val page = params.index.coerceAtMost(total - 1)
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                if (params.selected.isEmpty()) {
                    Action(word(R.string.choose_favorite_apps), Mark.Star) { go(Screen.Favorites) }
                }
                params.selected.drop(page * count).take(count).forEach {
                    AppName(it, params.broad, rowHeight)
                }
            }
            if (total > 1) WidePagerRow(page, total, params.onIndexChange)
        }
    }
}

@Composable
private fun WidePagerRow(page: Int, total: Int, onIndexChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (page > 0) PageStep(false) { onIndexChange(page - 1) } else Spacer(Modifier.width(48.dp))
        Type("${page + 1} / $total", 14)
        if (page < total - 1) PageStep(true) { onIndexChange(page + 1) }
        else Spacer(Modifier.width(48.dp))
    }
}
