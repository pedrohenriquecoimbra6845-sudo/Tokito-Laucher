/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components.pixel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Tokito Launcher: the pixel art kit. It is the look of the window "Mudar mini wallpaper" (square pixels, a pixel font,
 * chunky buttons with a lit top and a dark bottom, segmented bars, sparkles) and it is used by the dialogs of the whole
 * launcher (see PixelDialogs.kt).
 *
 * Quality: everything is drawn on whole device pixels. One "pixel" of the art is [pixelUnit] device pixels (about 1 dp),
 * the font (Silkscreen, SIL Open Font License, see docs/licenses) is sized so one pixel of its grid is a whole number of
 * device pixels too, so edges are sharp on every screen instead of blurred.
 */

/** The pixel font of the photo (Silkscreen: 5 pixels tall capitals, one pixel is 1/8 of the font size) */
val PixelFont = FontFamily(Font(R.font.silkscreen_regular))

/**
 * The colors of the pixel art. They come from the chosen theme of the launcher (the window of a pink theme is pink, the
 * one of the Plag theme is black, white and gray), see [PixelPalette.from]. The names are the ones of the first window
 * (pink and purple): "Pink" is the accent color of the theme and "Purple" is its second color.
 */
@Immutable
class PixelPalette(
    val night: Color,
    val panel: Color,
    val panelAlt: Color,
    val well: Color,
    val line: Color,
    val accent: Color,
    val accentLight: Color,
    val accentDark: Color,
    val onAccent: Color,
    val second: Color,
    val secondLight: Color,
    val secondDark: Color,
    val text: Color,
    val textDim: Color,
    val emptyCell: Color
) {
    val toneAccent: PixelTone = toneOf(accent)
    val toneSecond: PixelTone = toneOf(second)
    val toneDark: PixelTone = PixelTone(
        face = line,
        light = lerp(line, Color.White, 0.22f),
        dark = panelAlt,
        edge = night,
        content = textDim
    )

    companion object {
        /** The first window of the art: pink and purple */
        val Sakura = PixelPalette(
            night = Color(0xFF140A2B), panel = Color(0xFF231247), panelAlt = Color(0xFF2A1655),
            well = Color(0xFF190B35), line = Color(0xFF4A2A8C),
            accent = Color(0xFFFF5FA8), accentLight = Color(0xFFFFA3CF), accentDark = Color(0xFFC23A7E),
            onAccent = Color.White,
            second = Color(0xFF6B45C9), secondLight = Color(0xFF9B7CEB), secondDark = Color(0xFF3F2480),
            text = Color(0xFFF6EEFF), textDim = Color(0xFFB9A6E8), emptyCell = Color(0xFF3A2368)
        )

        /** A dark palette (a window is dark in every theme) made from the accent and the second color of [scheme] */
        fun from(scheme: ColorScheme): PixelPalette {
            val accent = scheme.primary
            val second = scheme.secondary
            val base = Color(0xFF09090D)
            val tint = lerp(second, accent, 0.5f)
            fun deep(t: Float) = lerp(base, tint, t)
            return PixelPalette(
                night = deep(0.10f), panel = deep(0.19f), panelAlt = deep(0.24f), well = deep(0.14f), line = deep(0.46f),
                accent = accent,
                accentLight = lerp(accent, Color.White, 0.42f),
                accentDark = lerp(accent, Color.Black, 0.36f),
                onAccent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White,
                second = second,
                secondLight = lerp(second, Color.White, 0.38f),
                secondDark = lerp(second, Color.Black, 0.45f),
                text = lerp(Color.White, tint, 0.08f),
                textDim = lerp(Color.White, tint, 0.42f),
                emptyCell = deep(0.30f)
            )
        }
    }
}

/** The palette in use: the theme of the launcher sets it (see ZalithLauncherTheme), the art only reads it */
object PixelState {
    var palette: PixelPalette by mutableStateOf(PixelPalette.Sakura)

    /** Called by the theme of the launcher every time its colors change */
    fun update(scheme: ColorScheme) {
        val next = PixelPalette.from(scheme)
        val old = palette
        if (old.accent != next.accent || old.second != next.second) palette = next
    }
}

object PixelColors {
    val Night: Color get() = PixelState.palette.night
    val Panel: Color get() = PixelState.palette.panel
    val PanelAlt: Color get() = PixelState.palette.panelAlt
    val Well: Color get() = PixelState.palette.well
    val Line: Color get() = PixelState.palette.line
    val Pink: Color get() = PixelState.palette.accent
    val PinkLight: Color get() = PixelState.palette.accentLight
    val PinkDark: Color get() = PixelState.palette.accentDark
    val OnPink: Color get() = PixelState.palette.onAccent
    val Purple: Color get() = PixelState.palette.second
    val PurpleLight: Color get() = PixelState.palette.secondLight
    val PurpleDark: Color get() = PixelState.palette.secondDark
    val Text: Color get() = PixelState.palette.text
    val TextDim: Color get() = PixelState.palette.textDim
    val EmptyCell: Color get() = PixelState.palette.emptyCell
    val Yellow = Color(0xFFFFD23F)
    val Orange = Color(0xFFFFA63B)
    val Cyan = Color(0xFF47C9FF)
    val Green = Color(0xFF35D27A)
    val Red = Color(0xFFE5484D)
}

/** Colors of a chunky button: the face, the lit top, the dark bottom, the outline and the color of its text */
@Immutable
class PixelTone(
    val face: Color,
    val light: Color,
    val dark: Color,
    val edge: Color,
    val content: Color = Color.White
)

/** The tone of a button made from one color: lit top, dark bottom, dark outline and a text that can be read on it */
private fun toneOf(face: Color): PixelTone = PixelTone(
    face = face,
    light = lerp(face, Color.White, 0.45f),
    dark = lerp(face, Color.Black, 0.38f),
    edge = lerp(face, Color.Black, 0.72f),
    content = if (face.luminance() > 0.55f) Color(0xFF14141A) else Color.White
)

object PixelTones {
    val Pink: PixelTone get() = PixelState.palette.toneAccent
    val Purple: PixelTone get() = PixelState.palette.toneSecond
    val Dark: PixelTone get() = PixelState.palette.toneDark
    val Blue = PixelTone(Color(0xFF2FA8E8), Color(0xFF8BDBFF), Color(0xFF1C6EA6), Color(0xFF0B3351))
    val Red = PixelTone(Color(0xFFE5484D), Color(0xFFFF9A9D), Color(0xFF9C2229), Color(0xFF470E12))
    val Green = PixelTone(Color(0xFF2FCB6E), Color(0xFF8AF3B3), Color(0xFF1B8A47), Color(0xFF093B1D))
    val Yellow = PixelTone(Color(0xFFFFC72E), Color(0xFFFFE68F), Color(0xFFC98A00), Color(0xFF5C3B00), Color(0xFF3A2400))
}

// ---------------------------------------------------------------------------------------------------------- units

/** One pixel of the art, in device pixels (never below 2) */
@Composable
fun pixelUnit(): Int = max(2, LocalDensity.current.density.roundToInt())

/** The sizes of the pixel text. The number is how many dp one pixel of the font grid is (rounded to whole device pixels) */
enum class PixelTextSize(val dpPerPixel: Float) {
    MICRO(1.1f),
    SMALL(1.45f),
    NORMAL(1.85f),
    TITLE(2.4f)
}

/** Device pixels of one pixel of the font grid */
@Composable
fun pixelFontPx(size: PixelTextSize): Int = max(2, (LocalDensity.current.density * size.dpPerPixel).roundToInt())

@Composable
fun pxDp(px: Int): Dp = with(LocalDensity.current) { px.toDp() }

/** The style of the pixel text: the font size is 8 pixels of its grid, a whole number of device pixels */
@Composable
fun pixelTextStyle(size: PixelTextSize, color: Color = PixelColors.Text, spaced: Boolean = true): TextStyle {
    val fp = pixelFontPx(size)
    val density = LocalDensity.current
    return remember(fp, color, spaced, density.density, density.fontScale) {
        with(density) {
            TextStyle(
                fontFamily = PixelFont,
                fontSize = (8 * fp).toSp(),
                lineHeight = (11 * fp).toSp(),
                letterSpacing = if (spaced) fp.toSp() else 0.sp,
                color = color
            )
        }
    }
}

@Composable
fun PixelText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PixelColors.Text,
    size: PixelTextSize = PixelTextSize.SMALL,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
    spaced: Boolean = true
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = pixelTextStyle(size, color, spaced),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign
    )
}

// ---------------------------------------------------------------------------------------------------------- sprites

/** A small picture made of squares. '.' (or a letter that is not in [colors]) is empty */
class PixelSprite(val rows: List<String>, val colors: Map<Char, Color>) {
    val cols: Int = rows.maxOf { it.length }
    val lines: Int = rows.size
}

object PixelSprites {
    val Heart = PixelSprite(
        listOf(".HX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."),
        mapOf('X' to Color(0xFFFF3F66), 'H' to Color(0xFFFFC2D1))
    )
    val Close = PixelSprite(
        listOf("X...X", ".X.X.", "..X..", ".X.X.", "X...X"),
        mapOf('X' to Color.White)
    )
    val Check = PixelSprite(
        listOf("....X", "...XX", "X.XX.", "XXX..", ".X..."),
        mapOf('X' to Color.White)
    )
    val Plus = PixelSprite(
        listOf("..X..", "..X..", "XXXXX", "..X..", "..X.."),
        mapOf('X' to Color.White)
    )
    val PlusSmall = PixelSprite(
        listOf(".X.", "XXX", ".X."),
        mapOf('X' to Color.White)
    )
    val Arrow = PixelSprite(
        listOf("..X..", ".XXX.", "XXXXX", "..X..", "..X.."),
        mapOf('X' to Color.White)
    )
    val Play = PixelSprite(
        listOf("X....", "XX...", "XXX..", "XXXX.", "XXX..", "XX...", "X...."),
        mapOf('X' to Color.White)
    )
    val Star = PixelSprite(
        listOf("..X..", "..X..", "XXXXX", ".XXX.", "XX.XX"),
        mapOf('X' to Color.White)
    )
}

/** Draws a sprite with its top left corner at ([x], [y]); [p] is the size of one square in device pixels */
fun DrawScope.drawSprite(sprite: PixelSprite, x: Float, y: Float, p: Float, tint: Color? = null) {
    sprite.rows.forEachIndexed { r, row ->
        row.forEachIndexed { c, ch ->
            val color = sprite.colors[ch] ?: return@forEachIndexed
            drawRect(
                color = tint ?: color,
                topLeft = Offset(x + c * p, y + r * p),
                size = Size(p, p)
            )
        }
    }
}

@Composable
fun PixelSpriteIcon(
    sprite: PixelSprite,
    modifier: Modifier = Modifier,
    scale: Int = 1,
    tint: Color? = null
) {
    val p = pixelUnit() * scale
    Canvas(modifier = modifier.size(pxDp(sprite.cols * p), pxDp(sprite.lines * p))) {
        drawSprite(sprite, 0f, 0f, p.toFloat(), tint)
    }
}

// ---------------------------------------------------------------------------------------------------------- shapes

/**
 * A rectangle with stepped corners (the round corner of pixel art). [cut] is how many squares the corner takes:
 * 1 cuts only the corner square, 2 makes a two step corner.
 */
fun DrawScope.drawPixelShape(color: Color, left: Float, top: Float, w: Float, h: Float, cut: Int, p: Float) {
    if (w <= 0f || h <= 0f) return
    val c = cut.coerceAtLeast(0)
    if (c == 0 || h <= 2 * c * p || w <= 2 * c * p) {
        drawRect(color, Offset(left, top), Size(w, h))
        return
    }
    drawRect(color, Offset(left, top + c * p), Size(w, h - 2 * c * p))
    for (r in 0 until c) {
        val inset = (c - r) * p
        drawRect(color, Offset(left + inset, top + r * p), Size(w - 2 * inset, p))
        drawRect(color, Offset(left + inset, top + h - (r + 1) * p), Size(w - 2 * inset, p))
    }
}

/** The tile of a checkerboard: two squares of [a] and two of [b], each [cell] pixels wide */
private fun checkerTile(cell: Int, a: Color, b: Color): ImageBitmap {
    val side = cell * 2
    val bitmap = ImageBitmap(side, side)
    val canvas = androidx.compose.ui.graphics.Canvas(bitmap)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(side.toFloat(), side.toFloat())) {
        drawRect(a, Offset.Zero, Size(side.toFloat(), side.toFloat()))
        drawRect(b, Offset(cell.toFloat(), 0f), Size(cell.toFloat(), cell.toFloat()))
        drawRect(b, Offset(0f, cell.toFloat()), Size(cell.toFloat(), cell.toFloat()))
    }
    return bitmap
}

/**
 * A panel with a pixel border: the border color, a thin dark line inside it and the fill (a checkerboard when [checker]).
 * The content is kept inside the border.
 */
@Composable
fun PixelPanel(
    modifier: Modifier = Modifier,
    fill: Color = PixelColors.Panel,
    border: Color = PixelColors.Pink,
    line: Color? = PixelColors.Night,
    cut: Int = 2,
    borderCells: Int = 2,
    checker: Boolean = false,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val p = pixelUnit()
    val brush = remember(p, checker, fill) {
        if (checker) ShaderBrush(ImageShader(checkerTile(p * 4, fill, PixelColors.PanelAlt), TileMode.Repeated, TileMode.Repeated)) else null
    }
    val inset = borderCells + (if (line != null) 1 else 0)
    Box(
        modifier = modifier
            .drawBehind {
                val pf = p.toFloat()
                val b = borderCells * pf
                drawPixelShape(border, 0f, 0f, size.width, size.height, cut, pf)
                var innerLeft = b
                var innerW = size.width - 2 * b
                var innerH = size.height - 2 * b
                var innerTop = b
                if (line != null) {
                    drawPixelShape(line, innerLeft, innerTop, innerW, innerH, max(0, cut - 1), pf)
                    innerLeft += pf; innerTop += pf; innerW -= 2 * pf; innerH -= 2 * pf
                }
                if (brush != null) {
                    drawPixelShape(fill, innerLeft, innerTop, innerW, innerH, 0, pf)
                    drawRect(brush, Offset(innerLeft, innerTop), Size(innerW, innerH))
                } else {
                    drawPixelShape(fill, innerLeft, innerTop, innerW, innerH, 0, pf)
                }
            }
            .padding(pxDp(inset * p)),
        contentAlignment = contentAlignment,
        content = content
    )
}

// ---------------------------------------------------------------------------------------------------------- buttons

/** A chunky button: lit top, dark bottom, it goes down one pixel when pressed */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: PixelTone = PixelTones.Pink,
    icon: PixelSprite? = null,
    enabled: Boolean = true,
    size: PixelTextSize = PixelTextSize.SMALL,
    selected: Boolean = false
) {
    val p = pixelUnit()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val side = if (pressed) p else 2 * p
    val shift = if (pressed) p else 0
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .drawBehind {
                val pf = p.toFloat()
                val w = this.size.width
                val h = this.size.height
                drawPixelShape(tone.edge, 0f, 0f, w, h, 1, pf)
                drawPixelShape(tone.dark, pf, pf, w - 2 * pf, h - 2 * pf, 0, pf)
                val faceTop = pf + (2 * p - side)
                val faceBottom = h - pf - side
                if (faceBottom > faceTop) {
                    drawRect(tone.face, Offset(pf, faceTop), Size(w - 2 * pf, faceBottom - faceTop))
                    drawRect(tone.light, Offset(2 * pf, faceTop), Size(w - 4 * pf, pf))
                    if (selected) {
                        //a selected tab gets a lit line at the bottom too
                        drawRect(tone.light, Offset(2 * pf, faceBottom - pf), Size(w - 4 * pf, pf))
                    }
                }
            }
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(start = pxDp(5 * p), end = pxDp(5 * p), top = pxDp(4 * p), bottom = pxDp(4 * p + 2 * p)),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.offset { IntOffset(0, shift) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(pxDp(3 * p), Alignment.CenterHorizontally)
        ) {
            if (icon != null) PixelSpriteIcon(icon, tint = tone.content)
            PixelText(text = text, color = tone.content, size = size)
        }
    }
}

/** A tab: pink when selected, dark purple when not */
@Composable
fun PixelTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: PixelTextSize = PixelTextSize.SMALL
) {
    PixelButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        tone = if (selected) PixelTones.Pink else PixelTones.Purple,
        size = size,
        selected = selected
    )
}

/** The square close button of a title bar */
@Composable
fun PixelCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = pixelUnit()
    val tone = PixelTones.Red
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = modifier
            .size(pxDp(11 * p))
            .drawBehind {
                val pf = p.toFloat()
                drawPixelShape(tone.edge, 0f, 0f, size.width, size.height, 1, pf)
                drawRect(tone.dark, Offset(pf, pf), Size(size.width - 2 * pf, size.height - 2 * pf))
                val top = if (pressed) 2 * pf else pf
                drawRect(tone.face, Offset(pf, top), Size(size.width - 2 * pf, size.height - top - (if (pressed) pf else 2 * pf)))
                drawRect(tone.light, Offset(2 * pf, top), Size(size.width - 4 * pf, pf))
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.offset { IntOffset(0, if (pressed) p else 0) }) {
            PixelSpriteIcon(PixelSprites.Close)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------- bar and check

/**
 * A bar of squares that is also a slider: tap or drag to choose. [percent] goes from [min] to [max]; the squares go
 * from the color [from] to the color [to].
 */
@Composable
fun PixelSegmentBar(
    percent: Int,
    onChange: (Int) -> Unit,
    from: Color,
    to: Color,
    modifier: Modifier = Modifier,
    cells: Int = 14,
    min: Int = 0,
    max: Int = 100,
    enabled: Boolean = true
) {
    val p = pixelUnit()
    val span = (max - min).coerceAtLeast(1)
    val filled = (((percent - min).toFloat() / span) * cells).roundToInt().coerceIn(0, cells)
    val current by rememberUpdatedState(onChange)
    Canvas(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .height(pxDp(7 * p))
            .pointerInput(enabled, min, max) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                    current(min + (fraction * span).roundToInt())
                }
            }
            .pointerInput(enabled, min, max) {
                if (!enabled) return@pointerInput
                detectDragGestures { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    current(min + (fraction * span).roundToInt())
                }
            }
    ) {
        val pf = p.toFloat()
        val gap = pf
        val cellW = floor((size.width - gap * (cells - 1)) / cells).coerceAtLeast(pf)
        val total = cells * cellW + gap * (cells - 1)
        val startX = floor((size.width - total) / 2f)
        for (i in 0 until cells) {
            val x = startX + i * (cellW + gap)
            val on = i < filled
            val color = if (on) lerp(from, to, if (cells > 1) i / (cells - 1f) else 0f) else PixelColors.EmptyCell
            drawRect(PixelColors.Night, Offset(x - pf, 0f), Size(cellW + 2 * pf, size.height))
            drawRect(color, Offset(x, pf), Size(cellW, size.height - 2 * pf))
            if (on) drawRect(Color.White.copy(alpha = 0.28f), Offset(x, pf), Size(cellW, pf))
        }
    }
}

/** A square box with a label: green with a check when it is on */
@Composable
fun PixelCheckRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val p = pixelUnit()
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled
            ) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pxDp(3 * p))
    ) {
        Box(
            modifier = Modifier
                .size(pxDp(8 * p))
                .drawBehind {
                    val pf = p.toFloat()
                    drawRect(PixelColors.Night, Offset.Zero, size)
                    drawRect(if (checked) PixelColors.Green else PixelColors.Well, Offset(pf, pf), Size(size.width - 2 * pf, size.height - 2 * pf))
                    if (!checked) {
                        drawRect(PixelColors.Line, Offset(pf, pf), Size(size.width - 2 * pf, pf))
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (checked) PixelSpriteIcon(PixelSprites.Check)
        }
        PixelText(text = label, color = PixelColors.TextDim, size = PixelTextSize.SMALL)
    }
}

/** A small box with a text, for counters ("FOTO 09/10"): a thin colored border and the text in the same color */
@Composable
fun PixelBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PixelColors.Yellow,
    size: PixelTextSize = PixelTextSize.SMALL
) {
    val p = pixelUnit()
    Box(
        modifier = modifier
            .drawBehind {
                val pf = p.toFloat()
                drawPixelShape(color, 0f, 0f, this.size.width, this.size.height, 1, pf)
                drawPixelShape(PixelColors.Night, pf, pf, this.size.width - 2 * pf, this.size.height - 2 * pf, 0, pf)
            }
            .padding(horizontal = pxDp(5 * p), vertical = pxDp(3 * p)),
        contentAlignment = Alignment.Center
    ) {
        PixelText(text = text, color = color, size = size)
    }
}

/** A frame with four corner brackets (the viewfinder of the preview) */
fun Modifier.pixelBrackets(color: Color, p: Int, arm: Int = 5): Modifier = drawBehind {
    val pf = p.toFloat()
    val a = arm * pf
    val t = pf * 1.5f
    val w = size.width
    val h = size.height
    //top left
    drawRect(color, Offset(0f, 0f), Size(a, t)); drawRect(color, Offset(0f, 0f), Size(t, a))
    //top right
    drawRect(color, Offset(w - a, 0f), Size(a, t)); drawRect(color, Offset(w - t, 0f), Size(t, a))
    //bottom left
    drawRect(color, Offset(0f, h - t), Size(a, t)); drawRect(color, Offset(0f, h - a), Size(t, a))
    //bottom right
    drawRect(color, Offset(w - a, h - t), Size(a, t)); drawRect(color, Offset(w - t, h - a), Size(t, a))
}

/** Little stars in the corners of the screen around a dialog (they do not move, so they cost nothing) */
@Composable
fun PixelSparkles(modifier: Modifier = Modifier) {
    val p = pixelUnit()
    Canvas(modifier = modifier) {
        val pf = p.toFloat()
        val cyan = PixelColors.Cyan
        val pink = PixelColors.PinkLight
        val yellow = PixelColors.Yellow
        val white = Color.White
        val stars = listOf(
            Triple(0.035f to 0.12f, cyan, 5), Triple(0.09f to 0.58f, pink, 3), Triple(0.025f to 0.80f, yellow, 5),
            Triple(0.15f to 0.94f, cyan, 3), Triple(0.94f to 0.09f, pink, 5), Triple(0.975f to 0.42f, cyan, 3),
            Triple(0.93f to 0.72f, yellow, 3), Triple(0.88f to 0.95f, pink, 5), Triple(0.52f to 0.025f, white, 3),
            Triple(0.34f to 0.975f, yellow, 3), Triple(0.67f to 0.965f, cyan, 5), Triple(0.78f to 0.03f, yellow, 3),
            Triple(0.20f to 0.04f, pink, 3), Triple(0.07f to 0.35f, white, 3), Triple(0.965f to 0.60f, white, 3)
        )
        stars.forEach { (pos, color, n) ->
            val sprite = if (n >= 5) PixelSprites.Plus else PixelSprites.PlusSmall
            val x = floor(pos.first * size.width / pf) * pf
            val y = floor(pos.second * size.height / pf) * pf
            drawSprite(sprite, x, y, pf, color)
        }
    }
}

/** A horizontal gap of [cells] pixels */
@Composable
fun PixelGap(cells: Int) {
    Spacer(modifier = Modifier.width(pxDp(cells * pixelUnit())))
}

/** A line that stands between rows of a dialog (a dark line with a lit one under it) */
@Composable
fun PixelDivider(modifier: Modifier = Modifier) {
    val p = pixelUnit()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(pxDp(2 * p))
            .drawBehind {
                drawRect(PixelColors.Night, Offset.Zero, Size(size.width, size.height / 2f))
                drawRect(PixelColors.Line, Offset(0f, size.height / 2f), Size(size.width, size.height / 2f))
            }
    )
}

@Composable
fun RowScope.PixelFill() {
    Spacer(modifier = Modifier.weight(1f))
}

/** A dark box with a text in it, for the name under a picture */
@Composable
fun PixelCaptionBox(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier = modifier.background(PixelColors.Night.copy(alpha = 0.8f)), content = content)
}
