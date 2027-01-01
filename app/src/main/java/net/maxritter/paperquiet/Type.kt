package net.maxritter.paperquiet

import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val Sans = FontFamily(Font(R.font.dmsans))
val Roman = FontFamily(Font(R.font.newsreader))
val Stock.face
    get() =
        when (this) {
            Stock.Book -> Roman
            Stock.Bare -> Sans
        }
internal val Terracotta = Color(0xffb45c35)

val Stock.sheet
    get() =
        when (this) {
            Stock.Book -> Color(0xfff7f3e9)
            Stock.Bare -> Color.White
        }
val Stock.type
    get() =
        when (this) {
            Stock.Book -> Color(0xff2a261f)
            Stock.Bare -> Color(0xff10100f)
        }

fun Stock.paperColor(dark: Boolean): Color =
    when (this) {
        Stock.Book -> if (dark) Color(0xff1a1713) else sheet
        Stock.Bare -> if (dark) type else sheet
    }

fun Stock.inkColor(dark: Boolean): Color =
    when (this) {
        Stock.Book -> if (dark) Color(0xfff2eee4) else type
        Stock.Bare -> if (dark) sheet else type
    }

internal fun Modifier.bookLightWash(stock: Stock, dark: Boolean): Modifier =
    if (stock != Stock.Book) this
    else
        drawBehind {
            val washAlpha = if (dark) 0.045f else 0.035f
            drawRect(
                brush =
                    Brush.radialGradient(
                        colors = listOf(Terracotta.copy(alpha = washAlpha), Color.Transparent),
                        center = Offset(size.width * 0.06f, size.height * 0.04f),
                        radius = size.maxDimension * 0.92f,
                    )
            )
        }

val LocalChoices = staticCompositionLocalOf { Choices() }
val ink: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground
val sheet: Color
    @Composable get() = MaterialTheme.colorScheme.background
val face: FontFamily
    @Composable get() = LocalChoices.current.stock.face

@Composable
fun Paper(c: Choices, home: Boolean, content: @Composable () -> Unit) {
    val bg = c.stock.paperColor(c.inverted)
    val fg = c.stock.inkColor(c.inverted)
    val scheme = if (c.inverted) darkColorScheme() else lightColorScheme()
    val brush =
        remember(c.stock, c.inverted) {
            ShaderBrush(
                BitmapShader(
                    grain(c.stock, c.inverted, 2),
                    Shader.TileMode.REPEAT,
                    Shader.TileMode.REPEAT,
                )
            )
        }
    CompositionLocalProvider(LocalChoices provides c, LocalContentColor provides fg) {
        MaterialTheme(
            colorScheme =
                scheme.copy(
                    primary = fg,
                    onPrimary = bg,
                    surface = bg,
                    background = bg,
                    onSurface = fg,
                    onBackground = fg,
                )
        ) {
            Box(
                Modifier.fillMaxSize()
                    .background(bg)
                    .background(brush)
                    .bookLightWash(c.stock, c.inverted),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    BoxWithConstraints(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        val wide = home && maxWidth > maxHeight
                        val pageWidth = if (wide) 1000.dp else 540.dp
                        val margin =
                            ((maxWidth - 318.dp) / 2).coerceIn(16.dp, if (wide) 36.dp else 29.dp)
                        Box(
                            Modifier.widthIn(max = pageWidth)
                                .fillMaxSize()
                                .padding(horizontal = margin)
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }
}

data class TypeSpec(
    val font: FontFamily = Sans,
    val color: Color = Color.Unspecified,
    val align: TextAlign = TextAlign.Start,
    val lines: Int = Int.MAX_VALUE,
)

@Composable fun Type(value: String) = Type(value, 17, TypeSpec(), Modifier)

@Composable fun Type(value: String, size: Int) = Type(value, size, TypeSpec(), Modifier)

@Composable
fun Type(value: String, size: Int, modifier: Modifier) = Type(value, size, TypeSpec(), modifier)

@Composable
fun Type(value: String, size: Int, font: FontFamily, modifier: Modifier = Modifier) =
    Type(value, size, TypeSpec(font = font), modifier)

@Composable
fun Type(value: String, size: Int, spec: TypeSpec, modifier: Modifier = Modifier) {
    Text(
        value,
        modifier,
        if (spec.color == Color.Unspecified) ink else spec.color,
        fontSize = size.sp,
        fontFamily = spec.font,
        textAlign = spec.align,
        maxLines = spec.lines,
        overflow = TextOverflow.Ellipsis,
        lineHeight = (size * 1.24).sp,
        letterSpacing = (if (size > 35) -0.035 else -0.008).em,
        style = TextStyle(fontFeatureSettings = "tnum"),
    )
}

@Composable
fun Rule(strong: Boolean = false) {
    val color = ink.copy(alpha = if (strong) 0.78f else 0.16f)
    HorizontalDivider(thickness = if (strong) 1.dp else Dp.Hairline, color = color)
}

@Composable
fun Action(label: String, modifier: Modifier = Modifier, onTap: () -> Unit) =
    Action(label, null, modifier, onTap)

@Composable
fun Action(label: String, icon: Mark?, modifier: Modifier = Modifier, onTap: () -> Unit) {
    Box(
        modifier.widthIn(min = 48.dp).heightIn(min = 48.dp).clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Sign(icon, 19)
                Spacer(Modifier.width(7.dp))
            }
            Type(label, 16, TypeSpec(align = TextAlign.Center))
        }
    }
}

@Composable
fun MainAction(label: String, onTap: () -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ink)
            .heightIn(min = 56.dp)
            .clickable(onClick = onTap)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Type(label, 17, TypeSpec(color = sheet, align = TextAlign.Center))
    }
}

@Composable
fun Hint(text: String) {
    Type(text, 15, TypeSpec(color = ink.copy(alpha = .74f)), Modifier.padding(vertical = 8.dp))
}

@Composable
fun Heading(text: String) {
    Type(text, 24, face, Modifier.padding(top = 24.dp, bottom = 8.dp))
    Rule(true)
}

@Composable
fun Page(
    title: String,
    back: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PageHeader(title, back, trailing)
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (scroll.canScrollForward) {
                        val fadePx = 22.dp.toPx()
                        drawRect(
                            brush =
                                Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = (size.height - fadePx).coerceAtLeast(0f),
                                    endY = size.height,
                                ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                }
                .verticalScroll(scroll)
                .padding(bottom = 32.dp),
            content = body,
        )
    }
}

@Composable
fun PageHeader(title: String, back: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp)
                .clickable(onClick = back)
                .semantics { contentDescription = word(R.string.back) },
            contentAlignment = Alignment.CenterStart,
        ) {
            Sign(Mark.Back, 23)
        }
        val titleSize = if (LocalDensity.current.fontScale > 1.3f) 24 else 28
        Type(title, titleSize, TypeSpec(font = face, lines = 1), Modifier.weight(1f))
        trailing?.let {
            Spacer(Modifier.width(10.dp))
            it()
        }
    }
    Rule(true)
}
