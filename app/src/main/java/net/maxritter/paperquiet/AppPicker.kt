package net.maxritter.paperquiet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

internal data class PickerConfig(
    val title: String,
    val allRows: List<IndexedApp>,
    val selectedRows: List<IndexedApp>,
    val selectedTabLabel: String,
    val onBack: () -> Unit,
    val notice: (@Composable () -> Unit)? = null,
    val scrollNotice: Boolean = false,
    val selectedBody: (@Composable (onBrowseAll: () -> Unit) -> Unit)? = null,
    val emptySelected: (@Composable (onBrowseAll: () -> Unit) -> Unit)? = null,
    val rowContent: @Composable (IndexedApp) -> Unit,
)

@Composable
internal fun AppPicker(config: PickerConfig) {
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val allList = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val selectedList = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val focus = LocalFocusManager.current
    BackHandler(query.isNotEmpty()) {
        focus.clearFocus()
        query = ""
    }
    val sections =
        remember(config.allRows) { lettersFor(config.allRows.map { it.displayLabel }) }
    val filtered = remember(query, config.allRows) { filterIndexedApps(config.allRows, query) }
    val tabSegments =
        listOf(
            Segment(0, word(R.string.all_apps)),
            Segment(1, config.selectedTabLabel),
        )

    val inlineNotice = config.scrollNotice || LocalDensity.current.fontScale > 1.4f
    Column(Modifier.fillMaxSize()) {
        PageHeader(config.title, config.onBack)
        SearchField(value = query, onValueChange = { query = it }, onSearch = { focus.clearFocus() })
        if (query.isEmpty()) {
            SegmentedControl(tabSegments, selected = tab) { tab = it }
            Spacer(Modifier.height(6.dp))
        }
        if (!inlineNotice) config.notice?.invoke()
        PickerBody(
            PickerBodyState(
                config = config,
                query = query,
                tab = tab,
                filtered = filtered,
                sections = sections,
                allList = allList,
                selectedList = selectedList,
                inlineNotice = inlineNotice,
                onBrowseAll = { tab = 0 },
            ),
            Modifier.weight(1f).fillMaxWidth(),
        )
    }
}

private data class PickerBodyState(
    val config: PickerConfig,
    val query: String,
    val tab: Int,
    val filtered: List<IndexedApp>,
    val sections: Map<String, Int>,
    val allList: LazyListState,
    val selectedList: LazyListState,
    val inlineNotice: Boolean,
    val onBrowseAll: () -> Unit,
)

@Composable
private fun PickerBody(state: PickerBodyState, modifier: Modifier) {
    val config = state.config
    if (state.query.isEmpty() && state.tab == 1 && config.selectedBody != null) {
        Column(modifier) { config.selectedBody.invoke(state.onBrowseAll) }
        return
    }
    val showingAll = state.query.isNotEmpty() || state.tab == 0
    val rows = if (showingAll) state.filtered else config.selectedRows
    val listState = if (showingAll) state.allList else state.selectedList
    val showRail = state.query.isEmpty() && state.tab == 0 && state.sections.size > 1
    if (rows.isEmpty()) {
        PickerEmptyState(state, modifier)
        return
    }
    Row(modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (state.inlineNotice && config.notice != null) {
                item("picker_notice") { config.notice.invoke() }
            }
            items(rows, key = { it.key }) { item -> config.rowContent(item) }
        }
        if (showRail) {
            Spacer(Modifier.width(6.dp))
            LetterRail(
                state.sections,
                listState,
                indexOffset = if (state.inlineNotice && config.notice != null) 1 else 0,
            )
        }
    }
}

@Composable
private fun PickerEmptyState(state: PickerBodyState, modifier: Modifier) {
    val config = state.config
    Column(modifier) {
        if (state.inlineNotice) config.notice?.invoke()
        if (state.query.isEmpty() && state.tab == 1 && config.emptySelected != null) {
            config.emptySelected.invoke(state.onBrowseAll)
        } else {
            Hint(word(R.string.no_matching_apps))
        }
    }
}

internal data class PickerRowSpec(
    val item: IndexedApp,
    val subtitle: String = "",
    val role: Role = Role.Checkbox,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
    val trailing: @Composable () -> Unit,
)

@Composable
internal fun AppPickerRow(spec: PickerRowSpec) {
    val maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(
                role = spec.role,
                onClick = spec.onClick,
                onLongClick = spec.onLongClick,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(spec.item.entry, 24)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Type(spec.item.displayLabel, 18, TypeSpec(lines = maxLines))
            if (spec.subtitle.isNotEmpty()) {
                Type(spec.subtitle, 14, TypeSpec(color = ink.copy(alpha = 0.74f), lines = 1))
            }
        }
        Spacer(Modifier.width(10.dp))
        spec.trailing()
    }
    CardDivider(38.dp)
}
