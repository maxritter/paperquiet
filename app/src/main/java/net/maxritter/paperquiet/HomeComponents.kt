package net.maxritter.paperquiet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

internal data class PortraitMetrics(
    val bare: Boolean,
    val centered: Boolean,
    val compact: Boolean,
    val small: Boolean,
    val scale: Float,
    val rowHeight: Dp,
)

@Composable
fun MainActivity.AppName(app: Entry, home: Boolean, height: Dp) {
    val c = paper.state
    val centered = home && c.align == HomeAlign.Center
    val bare = home && c.stock == Stock.Bare
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = height)
            .combinedClickable(
                onClick = { launch(app) },
                onLongClick = { details(app) },
                onLongClickLabel = word(R.string.app_options),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (c.icons && !centered) {
            AppIcon(app, if (home) 24 else 22)
            Spacer(Modifier.width(18.dp))
        }
        val label =
            if (home) paper.prefs.getString("label.${app.id}", app.label) ?: app.label
            else app.label
        val size =
            when {
                bare -> 37
                home -> 29
                else -> 23
            }
        Type(
            label,
            size,
            TypeSpec(
                font = face,
                align = if (centered) TextAlign.Center else TextAlign.Start,
                lines = 1,
            ),
            Modifier.weight(1f),
        )
    }
}

@Composable
internal fun PageStep(next: Boolean, move: () -> Unit) {
    val description = word(if (next) R.string.next else R.string.previous)
    Box(
        Modifier.size(48.dp).clickable(onClick = move).semantics {
            contentDescription = description
        },
        contentAlignment = Alignment.Center,
    ) {
        Sign(if (next) Mark.Next else Mark.Back)
    }
}

@Composable
fun PageTurns(index: Int, pages: Int, move: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val tight = LocalDensity.current.fontScale > 1.35f
        PageTurnControl(visible = index > 0, next = false, tight = tight) { move(index - 1) }
        Spacer(Modifier.weight(1f))
        Type("${index + 1} / $pages", 15)
        Spacer(Modifier.weight(1f))
        PageTurnControl(visible = index < pages - 1, next = true, tight = tight) {
            move(index + 1)
        }
    }
}

@Composable
private fun PageTurnControl(visible: Boolean, next: Boolean, tight: Boolean, onTap: () -> Unit) {
    if (!visible) {
        Spacer(Modifier.width(if (tight) 48.dp else 72.dp))
        return
    }
    if (tight) PageStep(next, onTap)
    else Action(word(if (next) R.string.next else R.string.previous), onTap = onTap)
}

@Composable
internal fun HomeButton(label: String, icon: Mark, small: Boolean, action: () -> Unit) {
    if (!small) Action(label, icon, onTap = action)
    else {
        Box(
            Modifier.size(54.dp)
                .semantics { contentDescription = label }
                .clickable(onClick = action),
            contentAlignment = Alignment.Center,
        ) {
            Sign(icon, 25)
        }
    }
}

@Composable
internal fun MainActivity.DateLink(now: ZonedDateTime, compact: Boolean, centered: Boolean) {
    val pattern = if (compact) word(R.string.short_home_date) else word(R.string.full_home_date)
    Box(
        Modifier.heightIn(min = 48.dp).clickable(
            onClickLabel = tapClickLabel(TapSlot.Calendar, R.string.open_calendar)
        ) {
            openCalendar()
        },
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        Type(
            now.format(DateTimeFormatter.ofPattern(pattern, Words.locale)),
            if (compact) 14 else 16,
            TypeSpec(align = if (centered) TextAlign.Center else TextAlign.Start, lines = 1),
        )
    }
}

@Composable
internal fun MainActivity.HomeFolioRow(
    now: ZonedDateTime,
    compact: Boolean,
    centered: Boolean,
) {
    val nowMs = now.toInstant().toEpochMilli()
    val reading = paper.weather.visibleReading(nowMs)
    if (reading == null) {
        DateLink(now, compact, centered)
        return
    }
    val unit = paper.weather.config.unit
    val cond = weatherCondition(reading.code, reading.isDay)
    val tempValue = displayTempValue(reading.tempC, unit)
    val tempText = formatTempText(reading.tempC, unit)
    val condLabel = cond.label
    val tempWithCond = "$tempText $condLabel"
    val fullDate = now.format(DateTimeFormatter.ofPattern(word(R.string.full_home_date), Words.locale))
    val shortDate = now.format(DateTimeFormatter.ofPattern(word(R.string.short_home_date), Words.locale))
    val textSize = if (compact) 14 else 16
    val iconSize = if (compact) 16 else 18
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style =
        TextStyle(
            fontFamily = Sans,
            fontSize = textSize.sp,
            letterSpacing = (-0.008).em,
            fontFeatureSettings = "tnum",
        )
    val condSpoken = condLabel.lowercase(Words.locale)
    val talkBack =
        if (tempValue == 1 || tempValue == -1) {
            word(R.string.weather_talkback_one, tempValue, condSpoken)
        } else {
            word(R.string.weather_talkback, tempValue, condSpoken)
        }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxPx = constraints.maxWidth
        val iconGapPx = with(density) { (iconSize + 6).dp.roundToPx() }
        val fullDatePx = measurer.measure(fullDate, style, maxLines = 1).size.width
        val tempOnlyPx = iconGapPx + measurer.measure(tempText, style, maxLines = 1).size.width
        val tempCondPx = iconGapPx + measurer.measure(tempWithCond, style, maxLines = 1).size.width
        if (centered) {
            val sepPx = measurer.measure(" · ", style, maxLines = 1).size.width
            val useShort = compact || fullDatePx + sepPx + tempOnlyPx > maxPx
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioDateTarget(if (useShort) shortDate else fullDate, textSize, centered = true)
                Type(" · ", textSize, TypeSpec(lines = 1), Modifier.clearAndSetSemantics {})
                FolioWeatherTarget(
                    cond.mark,
                    iconSize,
                    tempText,
                    textSize,
                    talkBack,
                    centered = true,
                )
            }
        } else {
            val gapPx = with(density) { 12.dp.roundToPx() }
            val showCond = !compact && fullDatePx + gapPx + tempCondPx <= maxPx
            val useShort = compact || (!showCond && fullDatePx + gapPx + tempOnlyPx > maxPx)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioDateTarget(
                    if (useShort) shortDate else fullDate,
                    textSize,
                    centered = false,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(12.dp))
                FolioWeatherTarget(
                    cond.mark,
                    iconSize,
                    if (showCond) tempWithCond else tempText,
                    textSize,
                    talkBack,
                    centered = false,
                )
            }
        }
    }
}

@Composable
private fun MainActivity.FolioDateTarget(
    dateText: String,
    textSize: Int,
    centered: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = tapClickLabel(TapSlot.Calendar, R.string.open_calendar)) {
                openCalendar()
            },
        contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart,
    ) {
        Type(
            dateText,
            textSize,
            TypeSpec(align = if (centered) TextAlign.Center else TextAlign.Start, lines = 1),
        )
    }
}

@Composable
private fun MainActivity.FolioWeatherTarget(
    mark: Mark,
    iconSize: Int,
    label: String,
    textSize: Int,
    talkBack: String,
    centered: Boolean,
) {
    Row(
        Modifier.heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .combinedClickable(
                onClick = { openWeather() },
                onClickLabel = tapClickLabel(TapSlot.Weather, R.string.open_weather),
                onLongClick = { go(Screen.Weather) },
                onLongClickLabel = word(R.string.weather_settings),
            )
            .semantics(mergeDescendants = true) { contentDescription = talkBack },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Start else Arrangement.End,
    ) {
        Sign(mark, iconSize)
        Spacer(Modifier.width(6.dp))
        Type(label, textSize, TypeSpec(lines = 1))
    }
}

@Composable
internal fun MainActivity.HomeRunningHead(now: ZonedDateTime, metrics: PortraitMetrics) {
    val timeText = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    Column(Modifier.fillMaxWidth()) {
        if (metrics.centered) CenteredClockHead(now, timeText, metrics)
        else LeftClockHead(now, timeText, metrics)
        HomeEvent(now, centered = metrics.centered)
        if (paper.issue != null) {
            Action(word(R.string.check_grayscale_settings), Mark.AlwaysGray) { go(Screen.Grayscale) }
        }
    }
}

@Composable
private fun MainActivity.CenteredClockHead(
    now: ZonedDateTime,
    timeText: String,
    metrics: PortraitMetrics,
) {
    val clockSize = if (metrics.compact) 36 else if (metrics.small) 49 else 64
    Column(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HomeFolioRow(now, metrics.compact, centered = true)
        Type(
            timeText,
            clockSize,
            TypeSpec(font = face, align = TextAlign.Center, lines = 1),
            Modifier.heightIn(min = 48.dp).clickable(
                onClickLabel = tapClickLabel(TapSlot.Clock, R.string.alarms)
            ) {
                openClock()
            },
        )
    }
    if (!metrics.bare) Rule(true)
}

@Composable
private fun MainActivity.LeftClockHead(
    now: ZonedDateTime,
    timeText: String,
    metrics: PortraitMetrics,
) {
    val clockSize = if (metrics.compact) 34 else if (metrics.small) 49 else 67
    Column(Modifier.fillMaxWidth()) {
        HomeFolioRow(now, metrics.compact, centered = false)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Type(
                timeText,
                clockSize,
                TypeSpec(font = face, lines = 1),
                Modifier.weight(1f)
                    .offset(x = (-3).dp)
                    .heightIn(min = 48.dp)
                    .clickable(onClickLabel = tapClickLabel(TapSlot.Clock, R.string.alarms)) {
                        openClock()
                    },
            )
            if (!metrics.bare && !metrics.compact && !metrics.small) {
                Horizon(now.hour, now.minute, Modifier.width(113.dp).height(66.dp))
            }
        }
    }
    if (!metrics.bare) Rule(true)
}
