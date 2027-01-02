package net.maxritter.paperquiet

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

data class Segment<T>(
    val value: T,
    val label: String,
    val icon: Mark? = null,
    val description: String = label,
)

@Composable
fun <T> SegmentedControl(
    options: List<Segment<T>>,
    selected: T,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    val outer = RoundedCornerShape(10.dp)
    val reduced = rememberReducedMotion()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(outer)
            .background(trackFill(), outer)
            .border(0.8.dp, ink.copy(alpha = 0.13f), outer)
            .padding(3.dp)
            .selectableGroup()
    ) {
        val scale = LocalDensity.current.fontScale
        val count = options.size.coerceAtLeast(1)
        val gap = 3.dp
        val slotDp = (maxWidth - gap * (count - 1)) / count
        val inlineNeeded = options.maxOf { estimateInlineWidth(it, scale) }
        val compactNeeded = options.maxOf { estimateCompactWidth(it, scale) }
        val selectedIndex = options.indexOfFirst { it.value == selected }
        val minTouchSlot = 48f
        val gridCols = if (count == 6) 3 else 0
        val gridSlotDp = if (gridCols > 0) (maxWidth - gap * (gridCols - 1)) / gridCols else 0.dp

        when {
            slotDp.value >= minTouchSlot && inlineNeeded <= slotDp.value ->
                HorizontalSegments(
                    HorizontalSpec(options, selectedIndex, slotDp, gap, compact = false, reduced),
                    onSelect,
                )
            slotDp.value >= minTouchSlot &&
                compactNeeded <= slotDp.value &&
                options.any { it.icon != null } ->
                HorizontalSegments(
                    HorizontalSpec(options, selectedIndex, slotDp, gap, compact = true, reduced),
                    onSelect,
                )
            gridCols > 0 && gridSlotDp.value >= minTouchSlot && inlineNeeded <= gridSlotDp.value ->
                GridSegments(GridSpec(options, selected, gridCols, gap, reduced), onSelect)
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    for (opt in options) {
                        StackedSegmentButton(opt, active = opt.value == selected, reduced) {
                            onSelect(opt.value)
                        }
                    }
                }
        }
    }
}

private data class HorizontalSpec<T>(
    val options: List<Segment<T>>,
    val selectedIndex: Int,
    val slotDp: Dp,
    val gap: Dp,
    val compact: Boolean,
    val reduced: Boolean,
)

@Composable
private fun <T> HorizontalSegments(spec: HorizontalSpec<T>, onSelect: (T) -> Unit) {
    val rowHeight = if (spec.compact) 54.dp else 48.dp
    val pillShape = RoundedCornerShape(7.dp)
    val targetOffset = if (spec.selectedIndex >= 0) (spec.slotDp + spec.gap) * spec.selectedIndex else 0.dp
    val pillOffset by
        animateDpAsState(
            targetValue = targetOffset,
            animationSpec = tween(motionMs(180, spec.reduced), easing = PaperEase),
            label = "segmentPill",
        )
    Box(Modifier.fillMaxWidth()) {
        if (spec.selectedIndex >= 0) {
            Box(
                Modifier.offset { IntOffset(pillOffset.roundToPx(), 0) }
                    .width(spec.slotDp)
                    .height(rowHeight)
                    .clip(pillShape)
                    .background(ink, pillShape)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gap)) {
            for (opt in spec.options) {
                val active =
                    spec.selectedIndex >= 0 && spec.options[spec.selectedIndex].value == opt.value
                val fg by
                    animateColorAsState(
                        targetValue = if (active) sheet else ink,
                        animationSpec = tween(motionMs(120, spec.reduced), easing = PaperEase),
                        label = "segmentFg",
                    )
                Box(
                    Modifier.weight(1f)
                        .height(rowHeight)
                        .clip(pillShape)
                        .semantics {
                            if (opt.description != opt.label) contentDescription = opt.description
                        }
                        .selectable(selected = active, role = Role.RadioButton) {
                            onSelect(opt.value)
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SegmentLabel(opt, fg, spec.compact)
                }
            }
        }
    }
}

private data class GridSpec<T>(
    val options: List<Segment<T>>,
    val selected: T,
    val columns: Int,
    val gap: Dp,
    val reduced: Boolean,
)

@Composable
private fun <T> GridSegments(spec: GridSpec<T>, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(spec.gap)) {
        for (row in spec.options.chunked(spec.columns)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spec.gap)) {
                for (opt in row) {
                    Box(Modifier.weight(1f)) {
                        StackedSegmentButton(opt, active = opt.value == spec.selected, spec.reduced) {
                            onSelect(opt.value)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> StackedSegmentButton(
    option: Segment<T>,
    active: Boolean,
    reduced: Boolean,
    onClick: () -> Unit,
) {
    val inner = RoundedCornerShape(7.dp)
    val bg by
        animateColorAsState(
            targetValue = if (active) ink else Color.Transparent,
            animationSpec = tween(motionMs(PAPER_FAST_MS, reduced), easing = PaperEase),
            label = "stackedSegBg",
        )
    val fg by
        animateColorAsState(
            targetValue = if (active) sheet else ink,
            animationSpec = tween(motionMs(120, reduced), easing = PaperEase),
            label = "stackedSegFg",
        )
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(inner)
            .background(bg, inner)
            .semantics {
                if (option.description != option.label) contentDescription = option.description
            }
            .selectable(selected = active, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        SegmentLabel(option, fg, compact = false)
    }
}

@Composable
private fun <T> SegmentLabel(option: Segment<T>, fg: Color, compact: Boolean) {
    if (compact && option.icon != null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Sign(option.icon, 15, fg)
            Spacer(Modifier.height(3.dp))
            Type(option.label, 12, TypeSpec(color = fg, align = TextAlign.Center, lines = 1))
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (option.icon != null) {
                Sign(option.icon, 16, fg)
                Spacer(Modifier.width(6.dp))
            }
            Type(option.label, 15, TypeSpec(color = fg, align = TextAlign.Center, lines = 1))
        }
    }
}

private fun <T> estimateInlineWidth(option: Segment<T>, scale: Float): Float {
    val charWidth = 6.9f * scale
    val iconSpace = if (option.icon != null) 22f else 0f
    return option.label.length * charWidth + iconSpace + 12f
}

private fun <T> estimateCompactWidth(option: Segment<T>, scale: Float): Float =
    option.label.length * 5.7f * scale + 10f

@Composable
fun RowScope.FlexSpacer() {
    Spacer(Modifier.weight(1f))
}
