package net.maxritter.paperquiet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun MainActivity.suggestedFadeEntries(): List<Entry> =
    apps
        .distinctBy { it.pkg }
        .filterNot { paper.protected(it.pkg) }
        .filter { paper.kindOf(it.pkg).fade }

internal fun suggestedFadeSummary(entries: List<Entry>): String {
    if (entries.isEmpty()) return ""
    val shown = entries.take(3).joinToString(", ") { it.label }
    val rest = entries.size - 3
    return if (rest > 0) "$shown +$rest" else shown
}

@Composable
fun MainActivity.FadeFeedsCard(modifier: Modifier = Modifier) {
    val c = paper.state
    val suggested = remember(apps, tick) { suggestedFadeEntries() }
    if (suggested.isEmpty()) return
    val eligible = remember(suggested, c.grayAlways) {
        suggested.map { it.pkg }.filterNot { it in c.grayAlways }.toSet()
    }
    if (eligible.isEmpty()) return
    val allActive = eligible.all { it in c.grayDoom }
    PaperCard(modifier) {
        SwitchLine(
            label = word(R.string.fade_feeds_title),
            checked = allActive,
            style =
                RowStyle(
                    icon = Mark.ScrollGray,
                    caption = suggestedFadeSummary(suggested),
                    divider = false,
                ),
        ) { enable ->
            if (enable) {
                paper.change(
                    c.copy(grayExplicitColor = c.grayExplicitColor - eligible)
                        .applySuggestedGray(eligible)
                )
            } else {
                paper.change(c.copy(grayDoom = c.grayDoom - eligible))
            }
        }
    }
}

@Composable
fun MainActivity.GrayscaleScreen(
    onBack: () -> Unit = ::back,
    onSetup: () -> Unit = { go(Screen.Setup) },
) {
    tick
    val c = paper.state
    var expandedPkg by remember { mutableStateOf<String?>(null) }
    val allRows =
        remember(apps, tick) {
            buildAppIndex(
                entries = apps.filterNot { paper.protected(it.pkg) },
                aliasLookup = { id -> paper.prefs.getString("label.$id", "").orEmpty() },
                byPackage = true,
            )
        }
    val configured = remember(allRows, c.grayAlways, c.grayDoom) {
        allRows.filter { c.grayMode(it.entry.pkg) != AppGray.Color }
    }
    val tabLabel = "${word(R.string.configured_tab)} · ${configured.size}"

    AppPicker(
        PickerConfig(
            title = word(R.string.app_grayscale),
            allRows = allRows,
            selectedRows = configured,
            selectedTabLabel = tabLabel,
            onBack = onBack,
            notice = { GrayscaleNoticeBanner(c, onSetup) },
            rowContent = { item ->
                val pkg = item.entry.pkg
                val mode = c.grayMode(pkg)
                GrayscaleAppRow(
                    item = item,
                    mode = mode,
                    expanded = expandedPkg == pkg,
                    onToggleExpand = { expandedPkg = if (expandedPkg == pkg) null else pkg },
                    onSelectMode = { next -> paper.change(c.withGrayMode(pkg, next)) },
                )
            },
        )
    )
}

@Composable
private fun MainActivity.GrayscaleNoticeBanner(c: Choices, onSetup: () -> Unit) {
    val modesReady = accessState(Access.Modes) == AccessState.Granted
    val a11yReady = isAccessReady(Access.Accessibility)
    val needsAccess = c.hasGrayRules && (!modesReady || !a11yReady)
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        if (c.colorPaused) {
            val until =
                Instant.ofEpochMilli(c.colorUntil)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            PaperCard(Modifier.padding(top = 8.dp)) {
                Line(
                    word(R.string.resume_grayscale),
                    RowStyle(
                        icon = Mark.Play,
                        caption = word(R.string.buzz_paused_until, until),
                        showChevron = false,
                        divider = false,
                    ),
                ) {
                    paper.change(c.copy(colorUntil = 0L), force = true)
                }
            }
        } else if (c.hasGrayRules) {
            PaperCard(Modifier.padding(top = 8.dp)) {
                Line(
                    word(R.string.pause_grayscale_15m),
                    RowStyle(icon = Mark.Pause, showChevron = false, divider = false),
                ) {
                    paper.change(
                        c.copy(colorUntil = System.currentTimeMillis() + 900_000L),
                        force = true,
                    )
                }
            }
        }
        if (needsAccess) {
            PaperCard(Modifier.padding(top = 8.dp)) {
                Line(
                    word(R.string.setup_needed_for_grayscale),
                    RowStyle(
                        icon = Mark.Key,
                        caption = word(R.string.grayscale_permissions_saved_hint),
                        divider = false,
                        trailing = { StatusPill(word(R.string.set_up), emphasis = StatusEmphasis.Filled) },
                    ),
                    onTap = onSetup,
                )
            }
        }
        paper.issue?.let { Hint(it) }
        FadeFeedsCard(Modifier.padding(top = 8.dp))
        DoomDelayControls(c)
    }
}

@Composable
private fun MainActivity.DoomDelayControls(c: Choices) {
    val segments = DOOM_GRAY_MINUTES.map { mins -> Segment(mins, "$mins min") }
    Spacer(Modifier.height(10.dp))
    Type(
        word(R.string.gray_after_scrolling),
        18,
        face,
        Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
    )
    SegmentedControl(segments, selected = c.doomMinutes) { mins ->
        paper.change(c.withDoomMinutes(mins))
    }
    Hint(
        if (c.doomMinutes == 1) word(R.string.gray_delay_hint_one)
        else word(R.string.gray_delay_hint_many, c.doomMinutes)
    )
}

@Composable
private fun MainActivity.GrayscaleAppRow(
    item: IndexedApp,
    mode: AppGray,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectMode: (AppGray) -> Unit,
) {
    val reduced = rememberReducedMotion()
    val expandMs = motionMs(180, reduced)
    AppPickerRow(
        PickerRowSpec(
            item = item,
            subtitle = if (item.displayLabel != item.originalLabel) item.originalLabel else "",
            role = Role.Button,
            onClick = onToggleExpand,
            trailing = { GrayscaleBadge(mode) },
        )
    )
    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(expandMs)) + expandVertically(tween(expandMs)),
        exit = fadeOut(tween(expandMs)) + shrinkVertically(tween(expandMs)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp)) {
                GrayscaleVisualCue(mode)
                Spacer(Modifier.height(8.dp))
                SegmentedControl(graySegments(), selected = mode, onSelect = onSelectMode)
                Spacer(Modifier.height(4.dp))
                Hint(grayModeHint(mode))
            }
            CardDivider(0.dp)
        }
    }
}

// Pure vector stylized feed card demonstrating Color, On doom-scroll, and Always gray
// without capturing any other app's screen or bundling external artwork.
@Composable
internal fun GrayscaleVisualCue(mode: AppGray) {
    val reduced = rememberReducedMotion()
    val sat by
        animateFloatAsState(
            targetValue = if (mode == AppGray.Always) 0f else 1f,
            animationSpec = tween(motionMs(PAPER_CALM_MS, reduced), easing = PaperEase),
            label = "graySat",
        )
    val drift = remember { Animatable(0f) }
    val split = remember { Animatable(if (mode == AppGray.DoomScroll) 0.5f else 0f) }

    LaunchedEffect(mode, reduced) {
        if (mode == AppGray.DoomScroll) {
            if (reduced) {
                drift.snapTo(0f)
                split.snapTo(0.5f)
            } else {
                drift.snapTo(0f)
                split.snapTo(0f)
                drift.animateTo(-8f, tween(420, easing = PaperEase))
                split.animateTo(0.52f, tween(400, easing = PaperEase))
                drift.animateTo(0f, tween(260, easing = PaperEase))
            }
        } else {
            drift.snapTo(0f)
            split.animateTo(0f, tween(motionMs(200, reduced), easing = PaperEase))
        }
    }

    val shape = RoundedCornerShape(10.dp)
    val borderColor = ink.copy(alpha = 0.16f)
    Box(
        Modifier.fillMaxWidth()
            .height(94.dp)
            .clearAndSetSemantics {}
            .clip(shape)
            .border(0.8.dp, borderColor, shape)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawFeedPreview(saturation = sat, shiftY = drift.value.dp.toPx())
            if (split.value > 0.01f) {
                val splitX = size.width * (1f - split.value)
                clipRect(left = splitX) {
                    drawFeedPreview(saturation = 0f, shiftY = drift.value.dp.toPx())
                }
                drawLine(
                    color = Color.White.copy(alpha = 0.65f),
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
    }
}

private fun Color.withSaturation(sat: Float): Color {
    val luma = red * 0.299f + green * 0.587f + blue * 0.114f
    return lerp(Color(luma, luma, luma, alpha), this, sat.coerceIn(0f, 1f))
}

private fun DrawScope.drawFeedPreview(saturation: Float, shiftY: Float) {
    val skyTop = Color(0xFF2B7A8C).withSaturation(saturation)
    val skyBot = Color(0xFFF2B872).withSaturation(saturation)
    val sun = Color(0xFFE0533C).withSaturation(saturation)
    val hillFar = Color(0xFF457B6E).withSaturation(saturation)
    val hillNear = Color(0xFF2E5A4C).withSaturation(saturation)
    val avatarA = Color(0xFFE05A47).withSaturation(saturation)
    val avatarB = Color(0xFFE6A23C).withSaturation(saturation)
    val avatarC = Color(0xFF4B89DC).withSaturation(saturation)

    drawRect(Brush.verticalGradient(listOf(skyTop, skyBot)))
    val sunCenter = Offset(size.width * 0.72f, size.height * 0.34f + shiftY * 0.5f)
    drawCircle(sun.copy(alpha = 0.28f), size.height * 0.28f, sunCenter)
    drawCircle(sun, size.height * 0.15f, sunCenter)

    val far =
        Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * 0.62f + shiftY)
            quadraticTo(size.width * 0.32f, size.height * 0.36f + shiftY, size.width * 0.68f, size.height * 0.60f + shiftY)
            quadraticTo(size.width * 0.86f, size.height * 0.48f + shiftY, size.width, size.height * 0.58f + shiftY)
            lineTo(size.width, size.height)
            close()
        }
    drawPath(far, hillFar)

    val near =
        Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, size.height * 0.74f + shiftY)
            quadraticTo(size.width * 0.45f, size.height * 0.52f + shiftY, size.width, size.height * 0.78f + shiftY)
            lineTo(size.width, size.height)
            close()
        }
    drawPath(near, hillNear)

    // Minimalist feed header pills (story dots + engagement badge)
    val dotR = 6.dp.toPx()
    val dotY = 16.dp.toPx()
    listOf(avatarA, avatarB, avatarC).forEachIndexed { i, color ->
        val cx = 18.dp.toPx() + i * 20.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.9f), dotR + 1.5.dp.toPx(), Offset(cx, dotY))
        drawCircle(color, dotR, Offset(cx, dotY))
    }
    drawRoundRect(
        color = Color.White.copy(alpha = 0.26f),
        topLeft = Offset(12.dp.toPx(), size.height - 20.dp.toPx()),
        size = Size(size.width * 0.36f, 8.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx()),
    )
}

@Composable
private fun GrayscaleBadge(mode: AppGray) {
    when (mode) {
        AppGray.Color -> StatusPill(word(R.string.color), emphasis = StatusEmphasis.Plain)
        AppGray.DoomScroll ->
            StatusPill(word(R.string.short_scroll), Mark.ScrollGray, StatusEmphasis.Outlined)
        AppGray.Always ->
            StatusPill(word(R.string.short_gray), Mark.AlwaysGray, StatusEmphasis.Filled)
    }
}

internal fun graySegments(): List<Segment<AppGray>> =
    listOf(
        Segment(AppGray.Color, AppGray.Color.label, Mark.ColorDot),
        Segment(AppGray.DoomScroll, AppGray.DoomScroll.label, Mark.ScrollGray),
        Segment(AppGray.Always, AppGray.Always.label, Mark.AlwaysGray),
    )
