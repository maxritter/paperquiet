package net.maxritter.paperquiet

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

private val PINE_SPECS = listOf(.72f to .19f, .76f to .28f, .81f to .17f)
private val NIGHT_STARS =
    listOf(
        Triple(.11f, .16f, 1.15f),
        Triple(.29f, .09f, .95f),
        Triple(.52f, .12f, 1.25f),
        Triple(.84f, .14f, 1.0f),
        Triple(.92f, .27f, .85f),
    )

data class HorizonPalette(val fg: Color, val bg: Color)

private data class HorizonScene(val w: Float, val h: Float, val color: Color, val dark: Boolean)

private data class HorizonCache(
    val farOutline: Path,
    val nearOutline: Path,
    val farHatch: Path,
    val nearHatch: Path,
    val pines: Path,
    val ripples: Path,
    val strokePx: Float,
)

@Composable
fun Horizon(
    hour: Int,
    minute: Int,
    modifier: Modifier,
    palette: HorizonPalette? = null,
) {
    val color = palette?.fg ?: ink
    val dark =
        if (palette == null) LocalChoices.current.inverted
        else (palette.bg.red + palette.bg.green + palette.bg.blue) < 1.5f
    Spacer(
        modifier.drawWithCache {
            val cache = buildHorizonCache(size.width, size.height, .83.dp.toPx())
            val scene = HorizonScene(size.width, size.height, color, dark)
            val pen =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = cache.strokePx
                    strokeCap = Paint.Cap.ROUND
                }
            onDrawBehind {
                drawCelestialBody(hour, minute, scene)
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    pen.color = color.copy(alpha = .34f).toArgb()
                    native.drawPath(cache.farHatch, pen)
                    pen.color = color.copy(alpha = .78f).toArgb()
                    native.drawPath(cache.farOutline, pen)
                    pen.color = color.copy(alpha = .58f).toArgb()
                    native.drawPath(cache.nearHatch, pen)
                    pen.color = color.toArgb()
                    native.drawPath(cache.nearOutline, pen)
                    native.drawPath(cache.pines, pen)
                    pen.color = color.copy(alpha = .58f).toArgb()
                    native.drawPath(cache.ripples, pen)
                }
            }
        }
    )
}

private fun DrawScope.drawCelestialBody(hour: Int, minute: Int, scene: HorizonScene) {
    val t = ((hour + minute / 60f - 6 + 24) % 12) / 12f
    val arc = sin(PI * t).toFloat()
    val sun = Offset(scene.w * (.17f + .66f * t), scene.h * (.26f - .12f * arc))
    val radius = scene.h * .115f
    if (hour in 6..17) {
        val washAlpha = if (scene.dark) 0.17f else 0.15f
        val haloRadius = radius * 2.4f
        drawCircle(
            brush =
                Brush.radialGradient(
                    colors = listOf(Terracotta.copy(alpha = washAlpha), Color.Transparent),
                    center = sun,
                    radius = haloRadius,
                ),
            radius = haloRadius,
            center = sun,
        )
        drawCircle(scene.color, radius, sun)
    } else {
        drawNightStars(scene, sun, radius)
        drawCrescentMoon(sun, radius, scene.color)
    }
}

private fun DrawScope.drawNightStars(scene: HorizonScene, moon: Offset, moonRadius: Float) {
    val starColor = scene.color.copy(alpha = 0.55f)
    for ((sx, sy, sizeMul) in NIGHT_STARS) {
        val pt = Offset(scene.w * sx, scene.h * sy)
        if ((pt - moon).getDistance() > moonRadius * 2.1f) {
            drawCircle(starColor, 0.9.dp.toPx() * sizeMul, pt)
        }
    }
}

private fun DrawScope.drawCrescentMoon(center: Offset, radius: Float, color: Color) {
    drawIntoCanvas { canvas ->
        val full = Path().apply { addCircle(center.x, center.y, radius, Path.Direction.CW) }
        val cut =
            Path().apply {
                addCircle(
                    center.x + radius * 0.44f,
                    center.y - radius * 0.24f,
                    radius * 0.92f,
                    Path.Direction.CW,
                )
            }
        full.op(cut, Path.Op.DIFFERENCE)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }
        canvas.nativeCanvas.drawPath(full, fill)
    }
}

private fun ridgeY(x: Float, h: Float, near: Boolean): Float {
    val y =
        if (near) .76 - .17 * sin(x * 5.1 + 3.3) - .042 * sin(x * 12.0)
        else .64 - .16 * sin(x * 5.0 + .26) + .059 * sin(x * 13.0 + 1)
    return (h * y + sin(x * 98.0) * .8).toFloat()
}

private fun buildHorizonCache(w: Float, h: Float, strokePx: Float): HorizonCache {
    val farOutline = Path()
    val nearOutline = Path()
    val farHatch = Path()
    val nearHatch = Path()
    buildRidgePaths(w, h, near = false, farOutline, farHatch)
    buildRidgePaths(w, h, near = true, nearOutline, nearHatch)
    val pines = buildPinePath(w, h)
    val ripples = buildRipplesPath(w, h)
    return HorizonCache(farOutline, nearOutline, farHatch, nearHatch, pines, ripples, strokePx)
}

private data class RidgeCanvas(val w: Float, val h: Float, val near: Boolean)

private fun buildRidgePaths(w: Float, h: Float, near: Boolean, outline: Path, hatch: Path) {
    val left = if (near) .10f else .01f
    val right = if (near) .99f else .77f
    val bounds = RidgeCanvas(w, h, near)
    var started = false
    for (i in 0..160) {
        val x = left + (right - left) * i / 160f
        val y = ridgeY(x, h, near)
        if (!near && x >= .10f && y >= ridgeY(x, h, near = true)) {
            started = false
            continue
        }
        if (started) outline.lineTo(x * w, y) else outline.moveTo(x * w, y)
        started = true
        if (i % 5 == 0) appendRidgeHatch(hatch, bounds, x, y, i)
    }
}

private fun appendRidgeHatch(hatch: Path, bounds: RidgeCanvas, x: Float, y: Float, index: Int) {
    val scale = if (bounds.near) .14f else .20f
    val rawLen = scale * bounds.h * sin(index * PI / 160).toFloat()
    val maxLen =
        if (bounds.near) rawLen else (ridgeY(x, bounds.h, near = true) - y).coerceIn(0f, rawLen)
    if (maxLen <= 1f) return
    hatch.moveTo(x * bounds.w, y)
    hatch.lineTo(x * bounds.w - maxLen * .6f, y + maxLen)
}

private fun buildPinePath(w: Float, h: Float): Path =
    Path().apply {
        for ((x, scale) in PINE_SPECS) {
            val foot = ridgeY(x, h, near = true)
            val top = foot - h * scale
            val px = w * x
            moveTo(px, top)
            lineTo(px, foot)
            for (i in 1..6) {
                val y = top + scale * h * i / 8f
                val length = scale * h * i / 32f
                moveTo(px, y)
                lineTo(px - length, y + length * .8f)
                moveTo(px, y)
                lineTo(px + length, y + length * .8f)
            }
        }
    }

private fun buildRipplesPath(w: Float, h: Float): Path =
    Path().apply {
        for (i in 0..2) {
            val a = (.02f + i * .022f) * w
            val y = (.73f + i * .06f) * h
            val maxEnd = (a + w * (.13f - i * .025f)).coerceAtMost(w * .17f)
            if (maxEnd > a) {
                moveTo(a, y)
                lineTo(maxEnd, y)
            }
        }
    }
