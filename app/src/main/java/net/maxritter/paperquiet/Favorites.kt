package net.maxritter.paperquiet

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun MainActivity.FavoritesScreen(onBack: () -> Unit = ::back, onChanged: () -> Unit = {}) {
    tick
    val c = paper.state
    val haptic = LocalHapticFeedback.current
    val allRows =
        remember(apps, tick) {
            buildAppIndex(
                entries = apps,
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = false,
            )
        }
    val visible = remember(apps, c.pinned, c.hidden) { visibleFavorites(apps, c) }
    val tabLabel = "${word(R.string.on_home_tab)} · ${visible.size}"

    AppPicker(
        PickerConfig(
            title = word(R.string.favorites),
            allRows = allRows,
            selectedRows = emptyList(),
            selectedTabLabel = tabLabel,
            onBack = onBack,
            selectedBody = { onBrowseAll ->
                OnHomeReorderTab(visible, onBrowseAll, onChanged)
            },
            rowContent = { item ->
                val starred = item.entry.id in c.pinned && item.entry.pkg !in c.hidden
                val subtitle = favoriteRowSubtitle(item, item.entry.pkg in c.hidden)
                AppPickerRow(
                    PickerRowSpec(
                        item = item,
                        subtitle = subtitle,
                        role = Role.Checkbox,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            paper.change(c.toggleFavorite(item.entry))
                            onChanged()
                        },
                        onLongClick = { details(item.entry) },
                        trailing = {
                            Sign(
                                Mark.Star,
                                22,
                                if (starred) ink else ink.copy(alpha = 0.55f),
                                filled = starred,
                            )
                        },
                    )
                )
            },
        )
    )
}

private fun favoriteRowSubtitle(item: IndexedApp, isHidden: Boolean): String =
    when {
        isHidden -> word(R.string.hidden_caption)
        item.displayLabel != item.originalLabel -> item.originalLabel
        else -> ""
    }

@Composable
private fun MainActivity.OnHomeReorderTab(
    visible: List<Entry>,
    onBrowseAll: () -> Unit,
    onChanged: () -> Unit,
) {
    // Keep recently unpinned rows visible in-place while staying on the tab for 1-tap undo.
    var order by remember { mutableStateOf(visible.map { it.id }) }
    val byId = remember(apps) { apps.associateBy { it.id } }
    val currentVisibleIds = remember(visible) { visible.map { it.id } }
    val displayedIds =
        remember(order, currentVisibleIds) {
            val retained = order.filter { it in byId }
            val extras = currentVisibleIds.filter { it !in retained }
            retained + extras
        }

    if (displayedIds.isEmpty()) {
        EmptyFavoritesState(onBrowseAll, onChanged)
        return
    }
    OnHomeReorderList(displayedIds, byId, onOrderChange = { order = it }, onChanged = onChanged)
}

@Composable
private fun MainActivity.EmptyFavoritesState(onBrowseAll: () -> Unit, onChanged: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Sign(Mark.Star, 36, ink.copy(alpha = 0.65f))
        Spacer(Modifier.height(14.dp))
        Type(word(R.string.nothing_on_home), 24, TypeSpec(font = face, align = TextAlign.Center))
        Spacer(Modifier.height(20.dp))
        MainAction(word(R.string.browse_all_apps), onBrowseAll)
        Spacer(Modifier.height(8.dp))
        Action(word(R.string.use_suggested_apps), Mark.Spark) {
            val c = paper.state
            val seeded = defaults(apps).filter { it.pkg !in c.hidden }.map { it.id }
            paper.change(c.copy(pinned = seeded))
            onChanged()
        }
    }
}

@Composable
private fun MainActivity.OnHomeReorderList(
    displayedIds: List<String>,
    byId: Map<String, Entry>,
    onOrderChange: (List<String>) -> Unit,
    onChanged: () -> Unit,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rowHeight = 60.dp * maxOf(1f, density.fontScale)
    val rowPx = with(density) { rowHeight.toPx() }.coerceAtLeast(1f)
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    fun moveItem(from: Int, to: Int) {
        val nextOrder = moveDisplayedFavorite(displayedIds, from, to, onChanged) ?: return
        onOrderChange(nextOrder)
    }

    Hint(word(R.string.reorder_hint))
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        itemsIndexed(displayedIds, key = { _, id -> id }) { index, id ->
            val entry = byId[id] ?: return@itemsIndexed
            val isDragging = draggingId == id
            FavoriteReorderRow(
                FavoriteRowArgs(
                    entry = entry,
                    index = index,
                    total = displayedIds.size,
                    rowHeight = rowHeight,
                    offsetY = if (isDragging) dragOffset else 0f,
                    isDragging = isDragging,
                    pinned = id in paper.state.pinned && entry.pkg !in paper.state.hidden,
                    onMove = ::moveItem,
                    onToggleStar = {
                        paper.change(paper.state.toggleFavorite(entry))
                        onChanged()
                    },
                    onLongClick = { details(entry) },
                    onDragStart = {
                        draggingId = id
                        dragOffset = 0f
                    },
                    onDragDelta = { delta ->
                        dragOffset += delta
                        val target = nextDragTarget(index, dragOffset, rowPx, displayedIds.lastIndex)
                        if (target != index) {
                            moveItem(index, target)
                            dragOffset -= (target - index) * rowPx
                            scope.launch { keepVisible(listState, target) }
                        }
                    },
                    onDragEnd = {
                        draggingId = null
                        dragOffset = 0f
                    },
                )
            )
        }
    }
}

private fun MainActivity.moveDisplayedFavorite(
    displayedIds: List<String>,
    from: Int,
    to: Int,
    onChanged: () -> Unit,
): List<String>? {
    val c = paper.state
    val fromId = displayedIds.getOrNull(from) ?: return null
    val toId = displayedIds.getOrNull(to) ?: return null
    val visibleIds = visibleFavorites(apps, c).map { it.id }
    val vFrom = visibleIds.indexOf(fromId)
    val vTo = visibleIds.indexOf(toId)
    if (vFrom >= 0 && vTo >= 0) {
        paper.change(c.copy(pinned = reorderVisibleFavorites(c.pinned, visibleIds, vFrom, vTo)))
        onChanged()
    }
    return displayedIds.toMutableList().apply { add(to, removeAt(from)) }
}

private fun nextDragTarget(index: Int, dragOffset: Float, rowPx: Float, lastIndex: Int): Int {
    val shift = (dragOffset / rowPx).roundToInt()
    return if (shift == 0) index else (index + shift).coerceIn(0, lastIndex)
}

private suspend fun keepVisible(listState: LazyListState, target: Int) {
    val first = listState.firstVisibleItemIndex
    val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: first
    if (target < first || target > last) listState.animateScrollToItem(target)
}

private data class FavoriteRowArgs(
    val entry: Entry,
    val index: Int,
    val total: Int,
    val rowHeight: androidx.compose.ui.unit.Dp,
    val offsetY: Float,
    val isDragging: Boolean,
    val pinned: Boolean,
    val onMove: (Int, Int) -> Unit,
    val onToggleStar: () -> Unit,
    val onLongClick: () -> Unit,
    val onDragStart: () -> Unit,
    val onDragDelta: (Float) -> Unit,
    val onDragEnd: () -> Unit,
)

@Composable
private fun MainActivity.FavoriteReorderRow(args: FavoriteRowArgs) {
    val label = paper.prefs.getString("label.${args.entry.id}", args.entry.label) ?: args.entry.label
    val actions = buildFavoriteA11yActions(args)
    Column(
        Modifier.fillMaxWidth()
            .zIndex(if (args.isDragging) 1f else 0f)
            .offset { IntOffset(0, args.offsetY.roundToInt()) }
            .semantics { customActions = actions }
    ) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = args.rowHeight)
                .combinedClickable(onClick = args.onToggleStar, onLongClick = args.onLongClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp)
                    .clickable(onClickLabel = word(R.string.move_up)) {
                        if (args.index > 0) args.onMove(args.index, args.index - 1)
                    }
                    .pointerInput(args.entry.id) {
                        detectDragGestures(
                            onDragStart = { args.onDragStart() },
                            onDragEnd = { args.onDragEnd() },
                            onDragCancel = { args.onDragEnd() },
                            onDrag = { change, amount ->
                                change.consume()
                                args.onDragDelta(amount.y)
                            },
                        )
                    }
                    .semantics { contentDescription = word(R.string.move_up) },
                contentAlignment = Alignment.Center,
            ) {
                Sign(Mark.Reorder, 20, ink.copy(alpha = 0.72f))
            }
            AppIcon(args.entry, 24)
            Spacer(Modifier.width(12.dp))
            Type(
                label,
                18,
                TypeSpec(color = if (args.pinned) ink else ink.copy(alpha = 0.55f), lines = 1),
                Modifier.weight(1f),
            )
            Box(
                Modifier.size(48.dp)
                    .clickable(role = Role.Checkbox, onClick = args.onToggleStar)
                    .semantics {
                        contentDescription =
                            word(if (args.pinned) R.string.remove else R.string.favorite)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Sign(
                    Mark.Star,
                    22,
                    if (args.pinned) ink else ink.copy(alpha = 0.55f),
                    filled = args.pinned,
                )
            }
        }
        CardDivider(48.dp)
    }
}

private fun buildFavoriteA11yActions(args: FavoriteRowArgs): List<CustomAccessibilityAction> =
    buildList {
        if (args.index > 0) {
            add(CustomAccessibilityAction(word(R.string.move_up)) { args.onMove(args.index, args.index - 1); true })
            add(CustomAccessibilityAction(word(R.string.move_to_top)) { args.onMove(args.index, 0); true })
        }
        if (args.index + 1 < args.total) {
            add(CustomAccessibilityAction(word(R.string.move_down)) { args.onMove(args.index, args.index + 1); true })
        }
        add(CustomAccessibilityAction(word(R.string.remove)) { args.onToggleStar(); true })
    }
