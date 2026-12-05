/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.game.elements

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.LoadingTheme
import kotlin.math.floor
import kotlin.math.sin

/*
 * Plag Launcher: the themes of the loading screen. Every theme is a palette (colors of the background, of the cards,
 * of the text and of the bar) and a background that moves slowly. The backgrounds are drawn with a few rectangles and
 * circles from a clock that is only read while drawing, so they are cheap even while the game is opening.
 */

internal class LoadingPalette(
    val top: Color,
    val bottom: Color,
    val card: Color,
    val cardBorder: Color,
    val text: Color,
    val dim: Color,
    val accentA: Color,
    val accentB: Color,
    val track: Color,
    val corner: Dp,
    /** The bar is made of blocks (like the bar of experience of the game) */
    val segmented: Boolean
)

internal fun LoadingTheme.palette(): LoadingPalette = when (this) {
    LoadingTheme.PIXEL -> LoadingPalette(
        top = Color(0xFF0D1511), bottom = Color(0xFF1A2A20),
        card = Color(0xCC16211B), cardBorder = Color(0x8055FF55),
        text = Color.White, dim = Color(0xFFB7C9BC),
        accentA = Color(0xFF00AA00), accentB = Color(0xFF55FF55),
        track = Color(0xFF0A0F0C), corner = 3.dp, segmented = true
    )
    LoadingTheme.NEON -> LoadingPalette(
        top = Color(0xFF080512), bottom = Color(0xFF1B0B35),
        card = Color(0x99140B2A), cardBorder = Color(0x7300E5FF),
        text = Color.White, dim = Color(0xFFC9B8F0),
        accentA = Color(0xFF00E5FF), accentB = Color(0xFFFF2BD6),
        track = Color(0x33FFFFFF), corner = 18.dp, segmented = false
    )
    LoadingTheme.NETHER -> LoadingPalette(
        top = Color(0xFF1A0504), bottom = Color(0xFF5A1209),
        card = Color(0x992A0A07), cardBorder = Color(0x80FF6A00),
        text = Color.White, dim = Color(0xFFFFD2B0),
        accentA = Color(0xFFFF6A00), accentB = Color(0xFFFFE066),
        track = Color(0x40000000), corner = 8.dp, segmented = false
    )
    LoadingTheme.END -> LoadingPalette(
        top = Color(0xFF04020A), bottom = Color(0xFF160B2B),
        card = Color(0x990D0720), cardBorder = Color(0x66B388FF),
        text = Color.White, dim = Color(0xFFD8C8F5),
        accentA = Color(0xFF7C4DFF), accentB = Color(0xFFE0C3FF),
        track = Color(0x33FFFFFF), corner = 14.dp, segmented = false
    )
    LoadingTheme.OVERWORLD -> LoadingPalette(
        top = Color(0xFF5AA9F0), bottom = Color(0xFFBFE3FF),
        card = Color(0xB3101A12), cardBorder = Color(0x99FFFFFF),
        text = Color.White, dim = Color(0xFFD9ECDD),
        accentA = Color(0xFF3FA535), accentB = Color(0xFF9BE564),
        track = Color(0x66000000), corner = 6.dp, segmented = true
    )
    //the look of the launcher: liquid glass in black, white and gray
    else -> LoadingPalette(
        top = Color(0xFF050506), bottom = Color(0xFF1C1C22),
        card = Color.White.copy(alpha = 0.07f), cardBorder = Color.White.copy(alpha = 0.14f),
        text = Color.White, dim = Color.White.copy(alpha = 0.62f),
        accentA = Color(0xFF8E8E98), accentB = Color.White,
        track = Color.White.copy(alpha = 0.14f), corner = 22.dp, segmented = false
    )
}

/** The theme that is on the screen: the one that was chosen, or (when it is "random") one picked for this opening */
@Composable
internal fun rememberEffectiveTheme(): LoadingTheme {
    val chosen = AllSettings.loadingTheme.state
    val picked = remember { LoadingTheme.entries.filter { it != LoadingTheme.RANDOM }.random() }
    return if (chosen == LoadingTheme.RANDOM) picked else chosen
}

/** The next theme of the list, for the button of the loading screen */
internal fun LoadingTheme.next(): LoadingTheme {
    val all = LoadingTheme.entries
    return all[(ordinal + 1) % all.size]
}

// ---------------------------------------------------------------------------------------------- backgrounds

@Composable
internal fun LoadingBackdrop(
    theme: LoadingTheme,
    palette: LoadingPalette,
    clock: MutableLongState,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(brush = Brush.verticalGradient(listOf(palette.top, palette.bottom)))
        val time = clock.longValue
        when (theme) {
            LoadingTheme.PIXEL -> drawPixelGrid(palette, time)
            LoadingTheme.NEON -> drawNeon(time)
            LoadingTheme.NETHER -> drawEmbers(time)
            LoadingTheme.END -> drawStars(time)
            LoadingTheme.OVERWORLD -> drawOverworld(time)
            else -> drawGlass(time)
        }
    }
}

/** A repeatable "random" number from 0 to 1 for the item [i] (the same item always gets the same number) */
private fun noise(i: Int, salt: Int): Float {
    var x = i * 374761393 + salt * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

private fun DrawScope.glow(color: Color, center: Offset, radius: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, Color.Transparent), center, radius),
        radius = radius,
        center = center
    )
}

/** Soft white lights that drift slowly behind the glass */
private fun DrawScope.drawGlass(time: Long) {
    val s = time / 1000f
    for (i in 0 until 3) {
        val cx = size.width * (0.2f + 0.3f * i + 0.08f * sin(s * (0.21f + 0.07f * i) + i))
        val cy = size.height * (0.25f + 0.25f * i + 0.10f * sin(s * (0.17f + 0.05f * i) + 2f * i))
        glow(Color.White.copy(alpha = 0.09f), Offset(cx, cy), size.minDimension * (0.55f + 0.1f * i))
    }
}

/** A grid of big pixels where some of them light up and fade */
private fun DrawScope.drawPixelGrid(palette: LoadingPalette, time: Long) {
    val s = time / 1000f
    val cell = 24.dp.toPx()
    val columns = (size.width / cell).toInt() + 1
    val rows = (size.height / cell).toInt() + 1
    for (i in 0 until 70) {
        val gx = floor(noise(i, 1) * columns)
        val gy = floor(noise(i, 2) * rows)
        val phase = noise(i, 3) * 6.28f
        val alpha = (0.5f + 0.5f * sin(s * (0.6f + noise(i, 4)) + phase)) * 0.16f
        drawRect(
            color = palette.accentB.copy(alpha = alpha),
            topLeft = Offset(gx * cell + 2f, gy * cell + 2f),
            size = Size(cell - 4f, cell - 4f)
        )
    }
}

/** Two big lights (blue and pink) that float, and a thin line that goes down the screen */
private fun DrawScope.drawNeon(time: Long) {
    val s = time / 1000f
    val blue = Color(0xFF00E5FF)
    val pink = Color(0xFFFF2BD6)
    for (i in 0 until 2) {
        val cx = size.width * (0.25f + 0.5f * i + 0.10f * sin(s * 0.35f + i * 2f))
        val cy = size.height * (0.35f + 0.3f * i + 0.12f * sin(s * 0.27f + i))
        glow((if (i == 0) blue else pink).copy(alpha = 0.22f), Offset(cx, cy), size.minDimension * 0.75f)
    }
    val y = (s * 60f) % (size.height + 40f) - 20f
    drawRect(color = blue.copy(alpha = 0.06f), topLeft = Offset(0f, y), size = Size(size.width, 3.dp.toPx()))
}

/** Sparks that go up from the bottom, orange at the start and yellow at the end */
private fun DrawScope.drawEmbers(time: Long) {
    val s = time / 1000f
    val pixel = 3.dp.toPx()
    val travel = size.height + 30f
    for (i in 0 until 46) {
        val speed = 18f + 40f * noise(i, 1)
        val y = size.height - ((s * speed + noise(i, 2) * travel) % travel) + 10f
        val x = size.width * noise(i, 3) + 14f * sin(s * 0.9f + i)
        val life = 1f - ((size.height - y) / travel).coerceIn(0f, 1f)
        val color = lerp(Color(0xFFFFE066), Color(0xFFFF4D00), 1f - life)
        val side = pixel * (0.6f + noise(i, 4))
        drawRect(color = color.copy(alpha = 0.55f * life), topLeft = Offset(x, y), size = Size(side, side))
    }
}

/** Little stars that twinkle, and a purple light at the bottom */
private fun DrawScope.drawStars(time: Long) {
    val s = time / 1000f
    val base = 1.5f.dp.toPx()
    for (i in 0 until 80) {
        val twinkle = 0.5f + 0.5f * sin(s * (0.8f + 1.4f * noise(i, 3)) + noise(i, 4) * 6.28f)
        val side = base * (0.7f + noise(i, 5))
        drawRect(
            color = Color.White.copy(alpha = 0.15f + 0.6f * twinkle),
            topLeft = Offset(size.width * noise(i, 1), size.height * noise(i, 2)),
            size = Size(side, side)
        )
    }
    glow(Color(0xFF7C4DFF).copy(alpha = 0.22f), Offset(size.width * 0.5f, size.height * 1.05f), size.width * 0.6f)
}

/** A square sun, square clouds that drift and hills made of blocks */
private fun DrawScope.drawOverworld(time: Long) {
    val s = time / 1000f
    val block = 12.dp.toPx()
    drawRect(Color(0xFFFFF3A0), Offset(size.width * 0.82f, size.height * 0.12f), Size(block * 3f, block * 3f))
    for (i in 0 until 4) {
        val width = block * (5f + 2f * noise(i, 1))
        val x = ((s * (6f + 5f * noise(i, 2)) + noise(i, 3) * (size.width + width)) % (size.width + width * 2f)) - width
        val y = size.height * (0.08f + 0.3f * noise(i, 4))
        drawRect(Color.White.copy(alpha = 0.85f), Offset(x, y), Size(width, block * 1.4f))
        drawRect(Color.White.copy(alpha = 0.85f), Offset(x + block, y - block * 0.8f), Size(width - block * 2f, block * 0.8f))
    }
    val columns = (size.width / block).toInt() + 1
    for (c in 0 until columns) {
        val steps = floor(3.2f + 2.2f * sin(c * 0.33f) + 1.2f * sin(c * 0.8f + 1f)).coerceAtLeast(1f)
        val top = size.height - steps * block
        drawRect(Color(0xFF6BBF3A), Offset(c * block, top), Size(block + 1f, block * 0.8f))
        drawRect(Color(0xFF7A5230), Offset(c * block, top + block * 0.8f), Size(block + 1f, size.height - top))
    }
}

// ---------------------------------------------------------------------------------------------- bar

/** The loading bar: a pill, or (in the themes of blocks) 20 blocks like the bar of experience */
@Composable
internal fun LoadingBar(progress: Float, palette: LoadingPalette, modifier: Modifier = Modifier) {
    if (palette.segmented) {
        Canvas(modifier = modifier.fillMaxWidth().height(12.dp)) {
            val count = 20
            val gap = 2.dp.toPx()
            val segment = (size.width - gap * (count - 1)) / count
            val filled = progress.coerceIn(0f, 1f) * count
            for (i in 0 until count) {
                val x = i * (segment + gap)
                drawRect(palette.track, Offset(x, 0f), Size(segment, size.height))
                val part = (filled - i).coerceIn(0f, 1f)
                if (part > 0f) {
                    drawRect(palette.accentA, Offset(x, 0f), Size(segment * part, size.height))
                    drawRect(palette.accentB, Offset(x, 0f), Size(segment * part, size.height * 0.5f))
                }
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(50))
                .background(palette.track)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(palette.accentA, palette.accentB)))
            )
        }
    }
}
