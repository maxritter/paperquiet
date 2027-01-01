package net.maxritter.paperquiet

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlinx.coroutines.delay

@Composable
private fun clock(revision: Int, refresh: Int): ZonedDateTime {
    var now by remember(revision, refresh) { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(revision, refresh) {
        while (true) {
            now = ZonedDateTime.now()
            delay(60_000 - System.currentTimeMillis() % 60_000)
        }
    }
    return now
}

@Composable
fun MainActivity.Home() {
    val c = paper.state
    val now = clock(paper.clockVersion, tick)
    val selected = visibleFavorites(apps, c)
    val bare = c.stock == Stock.Bare
    val centered = c.align == HomeAlign.Center
    LaunchedEffect(started, paper.weather.config, tick) {
        if (!started || !paper.weather.config.configured) return@LaunchedEffect
        while (true) {
            paper.weather.refreshIfDue()
            delay(paper.weather.nextRefreshDelayMs())
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = LocalDensity.current.fontScale
        if (isWideHomeLayout(maxWidth, maxHeight)) {
            WideHome(now, selected, scale)
            return@BoxWithConstraints
        }
        val compact = maxHeight < 635.dp || maxHeight / scale < 525.dp
        val small = maxWidth / scale < 310.dp
        val rowHeight = (if (bare) 72 else if (compact) 48 else 57).dp * maxOf(1f, scale)
        val scroll = remember(maxWidth, maxHeight, scale) { ScrollState(0) }
        PortraitHome(
            now = now,
            selected = selected,
            metrics = PortraitMetrics(bare, centered, compact, small, scale, rowHeight),
            scroll = scroll,
        )
    }
}

private fun isWideHomeLayout(maxWidth: Dp, maxHeight: Dp): Boolean =
    maxWidth > maxHeight || (maxHeight < 465.dp && maxWidth > 420.dp) || maxWidth > 560.dp

private fun minFavoritesHeight(count: Int, metrics: PortraitMetrics): Dp =
    when (count) {
        0 -> 56.dp
        1 -> metrics.rowHeight + 1.dp
        else ->
            if (metrics.scale <= 1.35f && !metrics.centered) metrics.rowHeight + 1.dp
            else metrics.rowHeight + 56.dp
    }

@Composable
private fun MainActivity.PortraitHome(
    now: ZonedDateTime,
    selected: List<Entry>,
    metrics: PortraitMetrics,
    scroll: ScrollState,
) {
    var index by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }
    val hasOverflow by
        remember(scroll) {
            derivedStateOf { scroll.maxValue != Int.MAX_VALUE && scroll.maxValue > 0 }
        }
    fun turn(dx: Float) {
        index = (index + if (dx < 0) 1 else -1).coerceIn(0, pageCount - 1)
    }
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val minList = minFavoritesHeight(selected.size, metrics)
            PortraitSplitLayout(
                minHeight = maxHeight,
                minList = minList,
                modifier =
                    Modifier.fillMaxWidth()
                        .homeSwipeGestures(pageCount, hasOverflow, ::turn) { go(Screen.Apps) }
                        .verticalScroll(scroll, enabled = hasOverflow),
                header = { HomeRunningHead(now, metrics) },
                favorites = {
                    HomeFavoritesBody(
                        FavoritesZoneState(
                            selected = selected,
                            rowHeight = metrics.rowHeight,
                            index = index,
                            onStateSync = { pages, current ->
                                if (pageCount != pages) pageCount = pages
                                if (current != index) index = current
                            },
                            onIndexChange = { index = it },
                        )
                    )
                },
            )
        }
        if (!metrics.bare) Rule(true)
        Row(
            Modifier.fillMaxWidth().padding(vertical = if (metrics.compact) 0.dp else 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HomeButton(word(R.string.all_apps), Mark.Apps, metrics.small) { go(Screen.Apps) }
            HomeButton(word(R.string.settings), Mark.Settings, metrics.small) { go(Screen.Settings) }
        }
    }
}

private fun Modifier.homeSwipeGestures(
    pageCount: Int,
    hasOverflow: Boolean,
    onTurn: (Float) -> Unit,
    onOpenApps: () -> Unit,
): Modifier =
    pointerInput(pageCount, hasOverflow) {
        var drag = Offset.Zero
        if (hasOverflow) {
            detectHorizontalDragGestures(
                onDragStart = { drag = Offset.Zero },
                onDragEnd = { if (abs(drag.x) > 60.dp.toPx()) onTurn(drag.x) },
            ) { _, delta ->
                drag += Offset(delta, 0f)
            }
        } else {
            detectDragGestures(
                onDragStart = { drag = Offset.Zero },
                onDragEnd = {
                    if (abs(drag.y) > abs(drag.x) && drag.y < -64.dp.toPx()) onOpenApps()
                    else if (abs(drag.x) > 60.dp.toPx()) onTurn(drag.x)
                },
            ) { _, delta ->
                drag += delta
            }
        }
    }

@Composable
private fun PortraitSplitLayout(
    minHeight: Dp,
    minList: Dp,
    modifier: Modifier,
    header: @Composable () -> Unit,
    favorites: @Composable () -> Unit,
) {
    Layout(modifier = modifier.heightIn(min = minHeight), content = { header(); favorites() }) {
        children,
        constraints ->
        val headerPlaceable = children[0].measure(constraints.copy(minHeight = 0))
        val available =
            (constraints.minHeight - headerPlaceable.height).coerceAtLeast(minList.roundToPx())
        val favPlaceable =
            children[1].measure(constraints.copy(minHeight = available, maxHeight = available))
        layout(constraints.maxWidth, headerPlaceable.height + favPlaceable.height) {
            headerPlaceable.placeRelative(0, 0)
            favPlaceable.placeRelative(0, headerPlaceable.height)
        }
    }
}
