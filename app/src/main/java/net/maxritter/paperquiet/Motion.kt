package net.maxritter.paperquiet

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

internal const val PAPER_FAST_MS = 140
internal const val PAPER_MEDIUM_MS = 220
internal const val PAPER_CALM_MS = 340

internal val PaperEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

@Composable
internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }
            .getOrDefault(false)
    }
}

internal fun motionMs(durationMs: Int, reduced: Boolean): Int = if (reduced) 0 else durationMs

@Composable
internal fun ChoiceCard(
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    showRipple: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduced = rememberReducedMotion()
    val duration = motionMs(PAPER_FAST_MS, reduced)
    val shape = RoundedCornerShape(12.dp)
    val borderColor by
        animateColorAsState(
            targetValue = if (selected) ink else ink.copy(alpha = 0.14f),
            animationSpec = tween(duration, easing = PaperEase),
            label = "choiceBorder",
        )
    val fill by
        animateColorAsState(
            targetValue = if (selected) selectedWash() else cardFill(),
            animationSpec = tween(duration, easing = PaperEase),
            label = "choiceFill",
        )
    val borderWidth = if (selected) 1.75.dp else 1.dp
    val selectMod =
        if (showRipple) {
            Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
        } else {
            val interaction = remember { MutableInteractionSource() }
            Modifier.selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onSelect,
            )
        }
    Column(
        modifier
            .clip(shape)
            .background(fill, shape)
            .border(borderWidth, borderColor, shape)
            .then(selectMod)
            .padding(14.dp),
        content = content,
    )
}
