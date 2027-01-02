package net.maxritter.paperquiet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun MainActivity.FocusPauseCard() {
    if (!paper.hasFocusFeatures) return
    val reduced = rememberReducedMotion()
    val paused = paper.focusPaused
    val until =
        if (paused) {
            Instant.ofEpochMilli(paper.state.focusPausedUntil)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
        } else {
            ""
        }

    Spacer(Modifier.height(14.dp))
    PaperCard {
        AnimatedContent(
            targetState = paused,
            transitionSpec = {
                if (reduced) EnterTransition.None togetherWith ExitTransition.None
                else fadeIn(tween(PAPER_FAST_MS, easing = PaperEase)) togetherWith
                    fadeOut(tween(110, easing = PaperEase))
            },
            label = "focusPause",
        ) { isPaused ->
            BoxWithConstraints(
                Modifier.fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val stacked = LocalDensity.current.fontScale > 1.25f || maxWidth < 340.dp
                if (isPaused) {
                    PausedFocusRow(until, stacked) { paper.resumeFocus() }
                } else {
                    IdleFocusRow(
                        stacked = stacked,
                        onShort = { paper.pauseFocus(FOCUS_PAUSE_SHORT_MS) },
                        onHour = { paper.pauseFocus(BUZZ_PAUSE_MS) },
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleFocusRow(stacked: Boolean, onShort: () -> Unit, onHour: () -> Unit) {
    if (stacked) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sign(Mark.Pause, 22)
                Spacer(Modifier.width(14.dp))
                Type(word(R.string.pause_focus), 17)
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PauseActionButton(word(R.string.pause_15m), filled = false, Modifier.weight(1f), onShort)
                PauseActionButton(word(R.string.pause_1h), filled = false, Modifier.weight(1f), onHour)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Sign(Mark.Pause, 22)
            Spacer(Modifier.width(14.dp))
            Type(word(R.string.pause_focus), 17, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PauseActionButton(word(R.string.pause_15m), filled = false, onClick = onShort)
                PauseActionButton(word(R.string.pause_1h), filled = false, onClick = onHour)
            }
        }
    }
}

@Composable
private fun PausedFocusRow(until: String, stacked: Boolean, onResume: () -> Unit) {
    if (stacked) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sign(Mark.Pause, 22)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Type(word(R.string.focus), 17)
                    Spacer(Modifier.height(2.dp))
                    Type(word(R.string.buzz_paused_until, until), 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
                }
            }
            Spacer(Modifier.height(10.dp))
            PauseActionButton(word(R.string.resume), filled = true, Modifier.fillMaxWidth(), onResume)
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Sign(Mark.Pause, 22)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Type(word(R.string.focus), 17)
                Spacer(Modifier.height(2.dp))
                Type(word(R.string.buzz_paused_until, until), 14, TypeSpec(color = ink.copy(alpha = 0.74f)))
            }
            Spacer(Modifier.width(12.dp))
            PauseActionButton(word(R.string.resume), filled = true, onClick = onResume)
        }
    }
}

@Composable
private fun PauseActionButton(
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    val fg = if (filled) sheet else ink
    val container =
        if (filled) Modifier.background(ink, shape)
        else Modifier.border(1.dp, ink.copy(alpha = 0.30f), shape)
    Box(
        modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = 48.dp)
            .clip(shape)
            .then(container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Type(label, 16, TypeSpec(color = fg, align = TextAlign.Center, lines = 1))
    }
}
