package net.maxritter.paperquiet

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private data class PreviewApp(val labelId: Int, val icon: Mark)

private val PREVIEW_APPS =
    listOf(
        PreviewApp(R.string.phone, Mark.Phone),
        PreviewApp(R.string.preview_app_messages, Mark.Message),
        PreviewApp(R.string.calendar, Mark.Calendar),
        PreviewApp(R.string.preview_app_maps, Mark.Map),
    )

internal data class HomePreviewState(
    val stock: Stock,
    val align: HomeAlign,
    val inverted: Boolean,
    val showIcons: Boolean,
    val showEvent: Boolean,
    val showWeather: Boolean = false,
)

private data class PreviewPalette(val fg: Color, val bg: Color)

// Pure, non-interactive live miniature of Paperquiet Home with localized sample data.
@Composable
internal fun LiveHomePreview(state: HomePreviewState, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val colorMs = motionMs(PAPER_MEDIUM_MS, reduced)
    val bg by
        animateColorAsState(
            targetValue = state.stock.paperColor(state.inverted),
            animationSpec = tween(colorMs, easing = PaperEase),
            label = "previewBg",
        )
    val fg by
        animateColorAsState(
            targetValue = state.stock.inkColor(state.inverted),
            animationSpec = tween(colorMs, easing = PaperEase),
            label = "previewFg",
        )
    val frameShape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .clip(frameShape)
            .background(bg, frameShape)
            .bookLightWash(state.stock, state.inverted)
            .border(1.dp, ink.copy(alpha = if (state.inverted) 0.22f else 0.16f), frameShape)
            .padding(horizontal = 22.dp, vertical = 20.dp)
    ) {
        AnimatedContent(
            targetState = state.stock to state.align,
            transitionSpec = {
                fadeIn(tween(motionMs(PAPER_MEDIUM_MS, reduced), easing = PaperEase)) togetherWith
                    fadeOut(tween(motionMs(PAPER_FAST_MS, reduced), easing = PaperEase))
            },
            label = "previewLayout",
        ) { (targetStock, targetAlign) ->
            PreviewPageBody(
                state = state.copy(stock = targetStock, align = targetAlign),
                palette = PreviewPalette(fg, bg),
                reduced = reduced,
            )
        }
    }
}

@Composable
private fun PreviewPageBody(state: HomePreviewState, palette: PreviewPalette, reduced: Boolean) {
    val bare = state.stock == Stock.Bare
    val centered = state.align == HomeAlign.Center
    Column(Modifier.fillMaxWidth()) {
        PreviewClockHead(state.stock, centered, state.showWeather, palette)
        PreviewEventLine(state.showEvent, centered, palette.fg, reduced)
        Spacer(Modifier.height(20.dp))
        PreviewAppsColumn(state, palette.fg, reduced)
        Spacer(Modifier.height(20.dp))
        PreviewBottomRow(bare, palette.fg)
    }
}

@Composable
private fun PreviewClockHead(
    stock: Stock,
    centered: Boolean,
    showWeather: Boolean,
    palette: PreviewPalette,
) {
    val fg = palette.fg
    val bare = stock == Stock.Bare
    val dateColor = fg.copy(alpha = 0.74f)
    if (centered) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Type(word(R.string.preview_date), 10, TypeSpec(color = dateColor))
                if (showWeather) {
                    Type(" · ", 10, TypeSpec(color = dateColor))
                    Sign(Mark.Sun, 10, dateColor)
                    Spacer(Modifier.width(3.dp))
                    Type("18°", 10, TypeSpec(color = dateColor))
                }
            }
            Type("09:41", 34, TypeSpec(font = stock.face, color = fg, align = TextAlign.Center))
        }
    } else {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Type(word(R.string.preview_date), 10, TypeSpec(color = dateColor))
                if (showWeather) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Sign(Mark.Sun, 10, dateColor)
                        Spacer(Modifier.width(3.dp))
                        Type(
                            "18° ${word(R.string.weather_sunny)}",
                            10,
                            TypeSpec(color = dateColor, lines = 1),
                        )
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Type("09:41", 34, TypeSpec(font = stock.face, color = fg), Modifier.weight(1f))
                if (!bare) {
                    Horizon(
                        9,
                        41,
                        Modifier.width(74.dp).height(44.dp),
                        palette = HorizonPalette(fg, palette.bg),
                    )
                }
            }
        }
    }
    if (!bare) {
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(fg.copy(alpha = 0.55f)))
    }
}

@Composable
private fun PreviewEventLine(visible: Boolean, centered: Boolean, fg: Color, reduced: Boolean) {
    val expandMs = motionMs(160, reduced)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(expandMs)) + expandVertically(tween(expandMs)),
        exit = fadeOut(tween(expandMs)) + shrinkVertically(tween(expandMs)),
    ) {
        Type(
            word(R.string.preview_sample_event),
            11,
            TypeSpec(
                color = fg.copy(alpha = 0.74f),
                align = if (centered) TextAlign.Center else TextAlign.Start,
                lines = 1,
            ),
            Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

@Composable
private fun PreviewAppsColumn(state: HomePreviewState, fg: Color, reduced: Boolean) {
    val centered = state.align == HomeAlign.Center
    val showIcons = state.showIcons && !centered
    val iconMs = motionMs(120, reduced)
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (centered) 7.dp else 6.dp),
    ) {
        PREVIEW_APPS.forEach { app ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = showIcons,
                    enter = fadeIn(tween(iconMs)),
                    exit = fadeOut(tween(iconMs)),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Sign(app.icon, 13, fg.copy(alpha = 0.85f))
                        Spacer(Modifier.width(9.dp))
                    }
                }
                Type(
                    word(app.labelId),
                    if (centered) 17 else 16,
                    TypeSpec(
                        font = state.stock.face,
                        color = fg,
                        align = if (centered) TextAlign.Center else TextAlign.Start,
                        lines = 1,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PreviewBottomRow(bare: Boolean, fg: Color) {
    if (!bare) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(fg.copy(alpha = 0.45f)))
        Spacer(Modifier.height(10.dp))
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PreviewFooterItem(Mark.Apps, word(R.string.all_apps), fg)
        PreviewFooterItem(Mark.Settings, word(R.string.settings), fg)
    }
}

@Composable
private fun PreviewFooterItem(icon: Mark, label: String, fg: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Sign(icon, 11, fg.copy(alpha = 0.7f))
        Spacer(Modifier.width(4.dp))
        Type(label, 10, TypeSpec(color = fg.copy(alpha = 0.75f), lines = 1))
    }
}
