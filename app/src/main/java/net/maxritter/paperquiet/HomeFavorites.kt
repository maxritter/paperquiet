package net.maxritter.paperquiet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal data class FavoritesZoneState(
    val selected: List<Entry>,
    val rowHeight: Dp,
    val index: Int,
    val onStateSync: (Int, Int) -> Unit,
    val onIndexChange: (Int) -> Unit,
)

@Composable
internal fun MainActivity.HomeFavoritesBody(state: FavoritesZoneState) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = pageCapacity(maxHeight.value, state.rowHeight.value, state.selected.size)
        val available = maxHeight
        val pages = maxOf(1, (state.selected.size + count - 1) / count)
        val current = state.index.coerceAtMost(pages - 1)
        SideEffect { state.onStateSync(pages, current) }
        if (pages > 1 && available < state.rowHeight + 52.dp) {
            CompactFavoritesPager(
                state.selected[current],
                current,
                pages,
                state.rowHeight,
                state.onIndexChange,
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (state.selected.isEmpty()) {
                        Action(word(R.string.choose_favorite_apps), Mark.Star) { go(Screen.Favorites) }
                    }
                    state.selected.drop(current * count).take(count).forEach { app ->
                        AppName(app, true, minOf(state.rowHeight, available / count))
                    }
                }
                if (pages > 1) PageTurns(current, pages, state.onIndexChange)
            }
        }
    }
}

@Composable
private fun MainActivity.CompactFavoritesPager(
    entry: Entry,
    current: Int,
    pages: Int,
    rowHeight: Dp,
    onIndexChange: (Int) -> Unit,
) {
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { AppName(entry, true, rowHeight) }
        if (current > 0) PageStep(false) { onIndexChange(current - 1) }
        if (current + 1 < pages) PageStep(true) { onIndexChange(current + 1) }
    }
}
