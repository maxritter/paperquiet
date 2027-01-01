package net.maxritter.paperquiet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.exp
import kotlin.math.pow

private const val WAVE_BARS = 17

@Composable
internal fun PulseStrengthCards(
    selected: Pulse,
    triggeredPulse: Pulse,
    pulseTrigger: Int,
    onSelect: (Pulse) -> Unit,
) {
    val stacked = LocalDensity.current.fontScale > 1.5f
    if (stacked) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (pulse in Pulse.entries) {
                PulseCard(
                    pulse = pulse,
                    active = pulse == selected,
                    trigger = if (pulse == triggeredPulse) pulseTrigger else 0,
                    modifier = Modifier.fillMaxWidth(),
                    onSelect = { onSelect(pulse) },
                )
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (pulse in Pulse.entries) {
                PulseCard(
                    pulse = pulse,
                    active = pulse == selected,
                    trigger = if (pulse == triggeredPulse) pulseTrigger else 0,
                    modifier = Modifier.weight(1f),
                    onSelect = { onSelect(pulse) },
                )
            }
        }
    }
}

@Composable
private fun PulseCard(
    pulse: Pulse,
    active: Boolean,
    trigger: Int,
    modifier: Modifier,
    onSelect: () -> Unit,
) {
    ChoiceCard(selected = active, onSelect = onSelect, modifier = modifier, showRipple = false) {
        PulseWaveform(pulse = pulse, active = active, trigger = trigger)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Type(pulse.label, 18, Modifier.weight(1f))
            if (active) Sign(Mark.Check, 17)
        }
    }
}

private fun sampleEnvelope(pulse: Pulse, bars: Int): FloatArray {
    val durations = pulse.durations()
    val amplitudes = pulse.amplitudes()
    val total = durations.sum().toFloat().coerceAtLeast(1f)
    return FloatArray(bars) { i ->
        val t = (i + 0.5f) / bars
        var acc = 0f
        var amp = amplitudes.last() / 255f
        for (j in durations.indices) {
            val end = (acc + durations[j]) / total
            if (t <= end) {
                amp = amplitudes[j] / 255f
                break
            }
            acc += durations[j]
        }
        val edgeTaper = 1f - 0.35f * abs(t * 2f - 1f)
        val strengthScale = if (pulse == Pulse.Soft) 0.62f else 1f
        (amp * edgeTaper * strengthScale).coerceIn(0.12f, 1f)
    }
}

@Composable
private fun PulseWaveform(pulse: Pulse, active: Boolean, trigger: Int) {
    val reduced = rememberReducedMotion()
    val baseInk = ink
    val envelope = remember(pulse) { sampleEnvelope(pulse, WAVE_BARS) }
    val pulseMs = remember(pulse) { pulse.durations().sum().toInt() }
    val sweep = remember(pulse) { Animatable(0f) }

    LaunchedEffect(trigger) {
        if (trigger <= 0) {
            sweep.snapTo(0f)
            return@LaunchedEffect
        }
        sweep.snapTo(0f)
        val totalMs = if (reduced) 120 else pulseMs + 340
        sweep.animateTo(1f, tween(totalMs, easing = LinearEasing))
        sweep.snapTo(0f)
    }

    Canvas(Modifier.fillMaxWidth().height(42.dp).clipToBounds().clearAndSetSemantics {}) {
        drawWaveformFrame(
            envelope = envelope,
            baseInk = baseInk,
            active = active,
            progress = sweep.value,
            reduced = reduced,
        )
    }
}

private fun DrawScope.drawWaveformFrame(
    envelope: FloatArray,
    baseInk: Color,
    active: Boolean,
    progress: Float,
    reduced: Boolean,
) {
    val animating = progress > 0f && progress < 1f
    val centerY = size.height / 2f
    val startX = size.width * 0.06f
    val usableW = size.width * 0.88f
    drawLine(
        color = baseInk.copy(alpha = 0.14f),
        start = Offset(startX, centerY),
        end = Offset(startX + usableW, centerY),
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round,
    )
    if (animating && !reduced) {
        val stroke = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        val centerX = size.width / 2f
        val maxVert = (size.height / 2f - 2.dp.toPx()).coerceAtLeast(4f)
        val maxReach = (size.width * 0.48f).coerceAtLeast(size.minDimension * 0.6f)
        for (ring in 0..2) {
            val delay = ring * 0.11f
            val t = (progress - delay) / 0.78f
            if (t <= 0f || t >= 1f) continue
            val eased = 1f - (1f - t) * (1f - t) * (1f - t)
            val startR = size.minDimension * 0.24f
            val endR = maxReach * (1.0f - ring * 0.14f)
            val radius = startR + (endR - startR) * eased
            val maxHalfDeg =
                (asin((maxVert / radius).coerceIn(0f, 0.85f)) * (180f / PI.toFloat()))
                    .coerceAtMost(38f)
            if (maxHalfDeg < 4f) continue
            val fade = (1f - t).toDouble().pow(1.4).toFloat()
            val alpha = fade * (0.52f - ring * 0.06f)
            val color = Terracotta.copy(alpha = alpha)
            val topLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            drawArc(
                color = color,
                startAngle = -maxHalfDeg,
                sweepAngle = maxHalfDeg * 2f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 180f - maxHalfDeg,
                sweepAngle = maxHalfDeg * 2f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke,
            )
        }
    }
    drawWaveformBars(envelope, baseInk, active, progress, reduced)
}

private fun DrawScope.drawWaveformBars(
    envelope: FloatArray,
    baseInk: Color,
    active: Boolean,
    progress: Float,
    reduced: Boolean,
) {
    val animating = progress > 0f && progress < 1f
    val centerY = size.height / 2f
    val startX = size.width * 0.06f
    val usableW = size.width * 0.88f
    val maxHalf = size.height * 0.42f
    val sweepNorm = (progress / 0.62f).coerceIn(0f, 1.4f)
    val strokePx = 2.6.dp.toPx()
    for (i in envelope.indices) {
        val barT = i.toFloat() / (envelope.size - 1)
        val x = startX + usableW * barT
        val boost = barBoost(barT, sweepNorm, progress, animating, reduced)
        val half = maxHalf * (envelope[i] * (0.72f + 0.52f * boost)).coerceAtMost(1f)
        val alpha = barAlpha(active, animating, boost)
        val tint = if (animating) (boost * 0.85f).coerceIn(0f, 0.80f) else 0f
        drawLine(
            color = lerp(baseInk, Terracotta, tint).copy(alpha = alpha),
            start = Offset(x, centerY - half),
            end = Offset(x, centerY + half),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }
}

private fun barBoost(
    barT: Float,
    sweepNorm: Float,
    progress: Float,
    animating: Boolean,
    reduced: Boolean,
): Float {
    if (!animating) return 0f
    if (reduced) return 0.25f
    val dist = abs(barT - sweepNorm)
    return exp((-dist * dist * 22f).toDouble()).toFloat() * (1f - progress * 0.55f)
}

private fun barAlpha(active: Boolean, animating: Boolean, boost: Float): Float {
    val base = if (active) 0.90f else 0.56f
    return if (animating) (base + (1f - base) * boost).coerceAtMost(1f) else base
}
