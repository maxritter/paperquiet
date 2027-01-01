package net.maxritter.paperquiet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class DirectoryListSpec(
    val results: List<IndexedApp>,
    val showRail: Boolean,
    val sections: Map<String, Int>,
    val list: LazyListState,
    val filter: RailFilter,
)

@Composable
fun MainActivity.Directory() {
    val c = paper.state
    val focus = LocalFocusManager.current
    val list = directoryScroll
    val index =
        remember(apps, c.hidden, tick) {
            buildAppIndex(
                entries = apps.filter { it.pkg !in c.hidden },
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = false,
            )
        }
    val searched = remember(directoryQuery, index) { filterIndexedApps(index, directoryQuery) }
    val results =
        remember(searched, directoryQuery, directoryLetter) {
            if (directoryQuery.isNotEmpty()) searched else filterByLetter(searched, directoryLetter)
        }
    val sections = remember(index) { lettersFor(index.map { it.originalLabel }) }
    fun search(value: String) {
        directoryQuery = value
        if (value.isNotEmpty()) directoryLetter = null
        list.requestScrollToItem(0)
    }
    BackHandler(directoryQuery.isNotEmpty() || directoryLetter != null) {
        focus.clearFocus()
        directoryLetter = null
        search("")
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val showHeader = maxHeight >= 260.dp
        Column(Modifier.fillMaxSize()) {
            if (showHeader) DirectoryHeader()
            SearchField(
                value = directoryQuery,
                onValueChange = ::search,
                onSearch = {
                    if (results.size == 1) launch(results.first().entry) else focus.clearFocus()
                },
            )
            DirectoryBody(
                DirectoryListSpec(
                    results = results,
                    showRail = directoryQuery.isEmpty() && sections.size > 1,
                    sections = sections,
                    list = list,
                    filter = RailFilter(directoryLetter) { directoryLetter = it },
                ),
                Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

@Composable
private fun MainActivity.DirectoryBody(spec: DirectoryListSpec, modifier: Modifier) {
    Column(modifier) {
        val activeLetter = spec.filter.selected
        if (activeLetter != null && directoryQuery.isEmpty()) {
            LetterFilterBanner(activeLetter, spec.results.size) {
                spec.filter.onSelect(null)
                spec.list.requestScrollToItem(0)
            }
        }
        if (spec.results.isEmpty()) {
            Hint(word(R.string.no_matching_apps))
            return
        }
        val density = LocalDensity.current
        val height = maxOf(54.dp, with(density) { 23.sp.toDp() } * 1.24f + 13.dp)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(
                state = spec.list,
                modifier =
                    Modifier.weight(1f).fillMaxHeight().pageKeyScroll(spec.list, spec.results.indices),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                items(spec.results, key = { it.key }) { row -> AppName(row.entry, false, height) }
            }
            if (spec.showRail) {
                Spacer(Modifier.width(6.dp))
                LetterRail(spec.sections, spec.list, filter = spec.filter)
            }
        }
    }
}

@Composable
private fun LetterFilterBanner(letter: String, count: Int, onClear: () -> Unit) {
    val countLabel = if (count == 1) word(R.string.one_app) else word(R.string.app_count, count)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).background(ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Type(letter, 13, TypeSpec(color = sheet, lines = 1))
        }
        Spacer(Modifier.width(10.dp))
        Type(countLabel, 14, TypeSpec(color = ink.copy(alpha = 0.72f)), Modifier.weight(1f))
        Action(word(R.string.all_apps), Mark.Close, onTap = onClear)
    }
    Rule()
}

@Composable
private fun MainActivity.DirectoryHeader() {
    val density = LocalDensity.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Action(word(R.string.home), Mark.Home) { home() }
        Spacer(Modifier.weight(1f))
        if (density.fontScale <= 1.4f) {
            Action(word(R.string.edit_favorites), Mark.Star) { go(Screen.Favorites) }
        } else {
            Box(
                Modifier.size(48.dp)
                    .clickable { go(Screen.Favorites) }
                    .semantics { contentDescription = word(R.string.edit_favorites) },
                contentAlignment = Alignment.Center,
            ) {
                Sign(Mark.Star)
            }
        }
    }
}

private fun Modifier.pageKeyScroll(list: LazyListState, range: IntRange): Modifier =
    onPreviewKeyEvent {
        if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        val step =
            when (it.key) {
                Key.PageUp -> -1
                Key.PageDown -> 1
                else -> return@onPreviewKeyEvent false
            }
        val rows = (list.layoutInfo.visibleItemsInfo.size - 1).coerceAtLeast(1)
        list.requestScrollToItem((list.firstVisibleItemIndex + step * rows).coerceIn(range))
        true
    }
