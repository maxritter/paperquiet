package net.maxritter.paperquiet

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

internal data class RailFilter(
    val selected: String?,
    val onSelect: (String?) -> Unit,
)

// One thumb-sized control. Briefly enlarge the selected initial above the finger.
// Supports either jumping to a section or filtering the list to a single letter.
@Composable
internal fun LetterRail(
    sections: Map<String, Int>,
    list: LazyListState,
    indexOffset: Int = 0,
    filter: RailFilter? = null,
) {
    val keys = remember(sections) { sections.keys.toList() }
    val starts = remember(sections, indexOffset) { sections.values.map { it + indexOffset } }
    var dragging by remember(sections) { mutableIntStateOf(-1) }
    var pinned by remember(sections) { mutableIntStateOf(-1) }
    LaunchedEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress && dragging < 0) pinned = -1
    }
    val scrollActive by remember(starts, list) { derivedStateOf { activeRailIndex(starts, list, pinned) } }
    val current =
        when {
            dragging >= 0 -> dragging
            filter != null -> keys.indexOf(filter.selected)
            else -> scrollActive
        }
    val focus = LocalFocusManager.current
    fun selectIndex(i: Int, toggle: Boolean) {
        if (i !in keys.indices) return
        focus.clearFocus()
        if (filter != null) {
            val picked = keys[i]
            filter.onSelect(if (toggle && picked == filter.selected) null else picked)
            list.requestScrollToItem(0)
        } else {
            pinned = i
            list.requestScrollToItem(starts[i])
        }
    }
    BoxWithConstraints(
        Modifier.width(44.dp)
            .fillMaxHeight()
            .letterRailSemantics(keys, current.coerceAtLeast(0)) { selectIndex(it, toggle = false) }
            .letterRailDrag(starts, keys.size, filter?.selected, { dragging = it }, ::selectIndex)
    ) {
        val scale = LocalDensity.current.fontScale
        val slot = maxHeight / keys.size
        val stride = ceil((17f * scale / slot.value.coerceAtLeast(1f))).toInt().coerceAtLeast(1)
        LetterRailSlots(LetterRailLayout(keys, current, slot, maxHeight, scale, stride))
        if (dragging >= 0) {
            val lift =
                maxOf(0f, (slot.value * (dragging + .5f) - 30f).coerceAtMost(maxHeight.value - 60f))
            LetterBubble(keys[dragging], lift)
        }
    }
}

private fun activeRailIndex(starts: List<Int>, list: LazyListState, pinned: Int): Int {
    val pinnedVisible =
        pinned in starts.indices && list.layoutInfo.visibleItemsInfo.any { it.index == starts[pinned] }
    return when {
        pinnedVisible -> pinned
        !list.canScrollForward && list.canScrollBackward -> starts.lastIndex
        else -> starts.indexOfLast { it <= list.firstVisibleItemIndex }.coerceAtLeast(0)
    }
}

private fun Modifier.letterRailSemantics(
    keys: List<String>,
    current: Int,
    jump: (Int) -> Unit,
): Modifier =
    semantics(mergeDescendants = true) {
        contentDescription = word(R.string.jump_to_a_letter)
        stateDescription = keys[current]
        progressBarRangeInfo =
            ProgressBarRangeInfo(
                current.toFloat(),
                0f..keys.lastIndex.toFloat(),
                (keys.size - 2).coerceAtLeast(0),
            )
        setProgress { value ->
            jump(value.roundToInt().coerceIn(keys.indices))
            true
        }
    }

private fun Modifier.letterRailDrag(
    starts: List<Int>,
    count: Int,
    selectedLetter: String?,
    onDraggingChange: (Int) -> Unit,
    onPick: (Int, Boolean) -> Unit,
): Modifier =
    pointerInput(starts, selectedLetter) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val firstIdx = indexAt(down.position.y, size.height, count)
            var last = firstIdx
            var moved = false
            onDraggingChange(firstIdx)
            try {
                while (true) {
                    val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    move.consume()
                    if (!move.pressed) break
                    val i = indexAt(move.position.y, size.height, count)
                    if (i != last) {
                        moved = true
                        last = i
                        onDraggingChange(i)
                        onPick(i, false)
                    }
                }
                if (!moved && firstIdx >= 0) onPick(firstIdx, true)
            } finally {
                onDraggingChange(-1)
            }
        }
    }

private data class LetterRailLayout(
    val keys: List<String>,
    val current: Int,
    val slot: Dp,
    val maxHeight: Dp,
    val scale: Float,
    val stride: Int,
)

@Composable
private fun LetterRailSlots(layout: LetterRailLayout) {
    for (i in layout.keys.indices) {
        if (!shouldShowRailSlot(i, layout.current, layout.stride)) continue
        val h = maxOf(layout.slot, 19.dp * layout.scale).coerceAtMost(layout.maxHeight)
        val top =
            (layout.slot.value * (i + .5f) - h.value * .5f).coerceIn(
                0f,
                maxOf(0f, layout.maxHeight.value - h.value),
            )
        val badge = i == layout.current && h >= 22.dp
        Box(
            Modifier.fillMaxWidth().height(h).offset(y = top.dp).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (badge) {
                Box(Modifier.size(minOf(22.dp * layout.scale, h)).background(ink, CircleShape))
            }
            val color = if (badge) sheet else ink.copy(alpha = if (i == layout.current) 1f else .76f)
            Type(layout.keys[i], 13, TypeSpec(color = color, lines = 1))
        }
    }
}

@Composable
private fun LetterBubble(letter: String, lift: Float) {
    Box(
        Modifier.requiredSize(58.dp)
            .offset(x = (-54).dp, y = lift.dp)
            .background(ink, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Type(letter, 28, TypeSpec(font = face, color = sheet, align = TextAlign.Center))
    }
}
