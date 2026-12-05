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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Plag Launcher: the skin of the player that turns and walks on the side of the loading screen.
 *
 * It is a small 2D drawing of the model of Minecraft (head, body, two arms and two legs), made with the faces of the
 * skin file: every face is a piece of the picture of the skin, drawn narrower when it turns away (the width is the
 * width of the face times the cosine of the angle). The arms and the legs swing around their shoulder and hip.
 * It does not use OpenGL, so it does not compete with the game for the graphics of the phone while it opens.
 */

/** A skin that is ready to be drawn: [scale] is how many times bigger than 64 pixels the picture is (HD skins) */
internal class LoadedSkin(val image: ImageBitmap, val scale: Int, val slim: Boolean, val legacy: Boolean)

/**
 * The skin of the account, decoded out of the main thread. While it loads (or when the account has no skin file) the
 * skin is a small default one drawn by the code, so there is always someone on the screen.
 */
@Composable
internal fun rememberLoadingSkin(skinPath: String?, slimHint: Boolean?): LoadedSkin {
    val fallback = remember(slimHint) { loadedFrom(defaultSkinBitmap(), slimHint ?: false) }
    val loaded by produceState<LoadedSkin?>(initialValue = null, skinPath, slimHint) {
        value = if (skinPath == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching { BitmapFactory.decodeFile(skinPath)?.let { loadedFrom(it, slimHint) } }.getOrNull()
            }
        }
    }
    return loaded ?: fallback
}

private fun loadedFrom(bitmap: Bitmap, slimHint: Boolean?): LoadedSkin {
    val scale = (bitmap.width / 64).coerceAtLeast(1)
    //the old skins are 64x32: they have only one arm and one leg
    val legacy = bitmap.height < bitmap.width
    val slim = slimHint ?: (!legacy && looksSlim(bitmap, scale))
    return LoadedSkin(bitmap.asImageBitmap(), scale, slim, legacy)
}

/** A slim arm is 3 pixels wide, so the last 2 columns of the back of the right arm stay empty */
private fun looksSlim(bitmap: Bitmap, scale: Int): Boolean {
    return try {
        var empty = true
        for (y in 20 * scale until 32 * scale) {
            for (x in 54 * scale until 56 * scale) {
                if ((bitmap.getPixel(x, y) ushr 24) != 0) empty = false
            }
        }
        empty
    } catch (e: Exception) {
        false
    }
}

/** A plain skin (brown hair, a blue-green shirt, blue pants) for the accounts that have no skin file */
private fun defaultSkinBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = Paint()
    fun rect(x: Int, y: Int, w: Int, h: Int, color: Long) {
        paint.color = color.toInt()
        canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), paint)
    }
    val skin = 0xFFC28E6AL
    val hair = 0xFF4B3621L
    val shirt = 0xFF2AABABL
    val pants = 0xFF3C44AAL
    val shoes = 0xFF6B6B6BL
    //head: the four sides, hair on the top rows of the sides and on the whole back
    rect(0, 8, 32, 8, skin)
    rect(0, 8, 8, 3, hair)
    rect(16, 8, 8, 3, hair)
    rect(24, 8, 8, 8, hair)
    rect(8, 8, 8, 2, hair)
    rect(8, 10, 1, 1, hair)
    rect(15, 10, 1, 1, hair)
    //eyes, nose and mouth on the front of the head
    rect(9, 12, 2, 1, 0xFFFFFFFFL)
    rect(10, 12, 1, 1, 0xFF3A2D8CL)
    rect(13, 12, 2, 1, 0xFFFFFFFFL)
    rect(13, 12, 1, 1, 0xFF3A2D8CL)
    rect(11, 13, 2, 1, 0xFF9A6B4DL)
    rect(11, 14, 2, 1, 0xFF6B3B2AL)
    //body and arms (skin with a sleeve of the shirt on the top)
    rect(16, 20, 24, 12, shirt)
    rect(40, 20, 16, 12, skin)
    rect(40, 20, 16, 4, shirt)
    rect(32, 52, 16, 12, skin)
    rect(32, 52, 16, 4, shirt)
    //legs and shoes
    rect(0, 20, 16, 12, pants)
    rect(0, 30, 16, 2, shoes)
    rect(16, 52, 16, 12, pants)
    rect(16, 62, 16, 2, shoes)
    return bitmap
}

// ---------------------------------------------------------------------------------------------- the model

private const val RIGHT = 0
private const val FRONT = 1
private const val LEFT = 2
private const val BACK = 3

/** The sides of the body are a little darker than the front, like the light of the game */
private val SIDE_SHADE = ColorFilter.tint(Color(0xFFCFCFCF), BlendMode.Modulate)

/** Where a piece of the model starts in the picture of the skin (the "net" of the box: right, front, left, back) */
private class Net(val u: Int, val v: Int)

private class SkinPart(
    /** Tie-break when two parts are at the same depth */
    val order: Int,
    /** Size of the box in pixels of the skin: width, height and depth */
    val w: Int,
    val h: Int,
    val d: Int,
    /** Center of the box (to the right of the viewer when the model looks at him) and the height of its top */
    val x: Float,
    val top: Float,
    /** An arm or a leg: it swings around a point [pivotDrop] below its top */
    val limb: Boolean,
    val pivotDrop: Float,
    /** +1 or -1: the side that swings forward (the arm and the leg of the same side go opposite ways) */
    val swing: Float,
    val base: Net,
    /** The second layer (hat, jacket, sleeve, pants), a little bigger than the base */
    val overlay: Net?,
    /** The old skins have one arm and one leg: the other one is the same, mirrored */
    val mirror: Boolean,
    val inflate: Float,
    val head: Boolean
)

private fun buildParts(slim: Boolean, legacy: Boolean): List<SkinPart> {
    val arm = if (slim) 3 else 4
    val armX = 4f + arm / 2f
    return listOf(
        SkinPart(
            order = 0, w = 4, h = 12, d = 4, x = 2f, top = 12f, limb = true, pivotDrop = 0f, swing = 1f,
            base = if (legacy) Net(0, 16) else Net(16, 48), overlay = if (legacy) null else Net(0, 48),
            mirror = legacy, inflate = 0.25f, head = false
        ),
        SkinPart(
            order = 1, w = 4, h = 12, d = 4, x = -2f, top = 12f, limb = true, pivotDrop = 0f, swing = -1f,
            base = Net(0, 16), overlay = if (legacy) null else Net(0, 32),
            mirror = false, inflate = 0.25f, head = false
        ),
        SkinPart(
            order = 2, w = arm, h = 12, d = 4, x = armX, top = 24f, limb = true, pivotDrop = 2f, swing = -1f,
            base = if (legacy) Net(40, 16) else Net(32, 48), overlay = if (legacy) null else Net(48, 48),
            mirror = legacy, inflate = 0.25f, head = false
        ),
        SkinPart(
            order = 3, w = arm, h = 12, d = 4, x = -armX, top = 24f, limb = true, pivotDrop = 2f, swing = 1f,
            base = Net(40, 16), overlay = if (legacy) null else Net(40, 32),
            mirror = false, inflate = 0.25f, head = false
        ),
        SkinPart(
            order = 4, w = 8, h = 12, d = 4, x = 0f, top = 24f, limb = false, pivotDrop = 0f, swing = 0f,
            base = Net(16, 16), overlay = if (legacy) null else Net(16, 32),
            mirror = false, inflate = 0.25f, head = false
        ),
        SkinPart(
            order = 5, w = 8, h = 8, d = 8, x = 0f, top = 32f, limb = false, pivotDrop = 0f, swing = 0f,
            base = Net(0, 0), overlay = Net(32, 0),
            mirror = false, inflate = 0.5f, head = true
        )
    )
}

/**
 * The model that turns around and walks in place. [clock] is the time in milliseconds: it is only read while drawing,
 * so the screen does not compose again at every frame.
 */
@Composable
internal fun LoadingSkinWalker(
    skin: LoadedSkin,
    clock: MutableLongState,
    modifier: Modifier = Modifier
) {
    val parts = remember(skin) { buildParts(skin.slim, skin.legacy) }
    Canvas(modifier = modifier) {
        drawSkinModel(skin, parts, clock.longValue)
    }
}

private fun DrawScope.drawSkinModel(skin: LoadedSkin, parts: List<SkinPart>, timeMs: Long) {
    //the model is 32 units tall (35 with the bounce) and about 17 wide when it looks at the viewer
    val unit = minOf(size.height / 35f, size.width / 18f)
    if (unit <= 0f) return
    val centerX = size.width / 2f
    val ground = size.height - unit * 1.5f
    val seconds = timeMs / 1000f
    //one turn in about 8.5 seconds, and the steps at the speed of a walk
    val bodyTurn = ((seconds * 42f) % 360f) * (PI.toFloat() / 180f)
    val walk = seconds * 5.4f
    val swing = sin(walk) * 0.55f
    val lift = abs(cos(walk)) * 0.55f * unit
    val headTurn = sin(seconds * 1.4f) * 0.35f

    //far parts first: the depth of a part is its position along the line of sight
    val sinBody = sin(bodyTurn)
    val sorted = parts.sortedWith(
        compareBy<SkinPart>({ -it.x * sinBody + (if (it.head) 0.001f else 0f) }, { it.order })
    )
    for (part in sorted) {
        drawPart(skin, part, bodyTurn, headTurn, unit, centerX, ground, lift, swing)
    }
}

private fun DrawScope.drawPart(
    skin: LoadedSkin,
    part: SkinPart,
    bodyTurn: Float,
    headTurn: Float,
    unit: Float,
    centerX: Float,
    ground: Float,
    lift: Float,
    swing: Float
) {
    val partTurn = if (part.head) bodyTurn + headTurn else bodyTurn
    val sinBody = sin(bodyTurn)
    val cx = centerX + part.x * cos(bodyTurn) * unit
    val top = ground - part.top * unit - lift
    val cosPart = cos(partTurn)
    val sinPart = sin(partTurn)

    if (part.limb) {
        //the end of the limb goes forward or back: seen from the side that is a turn, seen from the front it only
        //gets shorter (in between, a bit of both)
        val phi = swing * part.swing
        val length = part.h * unit
        val dx = length * sin(phi) * sinBody
        val dy = length * cos(phi)
        val degrees = -atan2(dx, dy) * 180f / PI.toFloat()
        val shorter = hypot(dx, dy) / length
        val pivot = Offset(cx, top + part.pivotDrop * unit)
        withTransform({
            rotate(degrees = degrees, pivot = pivot)
            scale(scaleX = 1f, scaleY = shorter, pivot = Offset(cx, top))
        }) {
            drawLayers(skin, part, cosPart, sinPart, unit, cx, top)
        }
    } else {
        drawLayers(skin, part, cosPart, sinPart, unit, cx, top)
    }
}

private fun DrawScope.drawLayers(
    skin: LoadedSkin,
    part: SkinPart,
    cosT: Float,
    sinT: Float,
    unit: Float,
    cx: Float,
    top: Float
) {
    drawLayer(skin, part, part.base, 0f, cosT, sinT, unit, cx, top)
    part.overlay?.let { drawLayer(skin, part, it, part.inflate, cosT, sinT, unit, cx, top) }
}

/**
 * The two faces of a box that can be seen when it turns by an angle: the one that looks to the viewer (front or back,
 * as wide as the box times |cos|) and the one at its side (right or left, as wide as the depth times |sin|).
 */
private fun DrawScope.drawLayer(
    skin: LoadedSkin,
    part: SkinPart,
    net: Net,
    inflate: Float,
    cosT: Float,
    sinT: Float,
    unit: Float,
    cx: Float,
    top: Float
) {
    val w = part.w + 2f * inflate
    val h = part.h + 2f * inflate
    val d = part.d + 2f * inflate
    val layerTop = top - inflate * unit

    val front = cosT > 0f
    val frontOffset = (if (front) sinT else -sinT) * d / 2f * unit
    drawFace(skin, net, part, if (front) FRONT else BACK, cx + frontOffset, layerTop, w * abs(cosT) * unit, h * unit, null)

    val right = sinT > 0f
    val sideOffset = (if (right) -cosT else cosT) * w / 2f * unit
    drawFace(skin, net, part, if (right) RIGHT else LEFT, cx + sideOffset, layerTop, d * abs(sinT) * unit, h * unit, SIDE_SHADE)
}

private fun DrawScope.drawFace(
    skin: LoadedSkin,
    net: Net,
    part: SkinPart,
    face: Int,
    cx: Float,
    top: Float,
    width: Float,
    height: Float,
    shade: ColorFilter?
) {
    val dstWidth = width.roundToInt()
    val dstHeight = height.roundToInt()
    if (dstWidth < 1 || dstHeight < 1) return

    //a mirrored limb shows the picture of the opposite face
    val source = if (part.mirror) {
        when (face) {
            RIGHT -> LEFT
            LEFT -> RIGHT
            else -> face
        }
    } else {
        face
    }
    val w = part.w
    val d = part.d
    val u = when (source) {
        RIGHT -> net.u
        FRONT -> net.u + d
        LEFT -> net.u + d + w
        else -> net.u + 2 * d + w
    }
    val faceWidth = if (source == FRONT || source == BACK) w else d
    val v = net.v + d
    val s = skin.scale

    val srcOffset = IntOffset(u * s, v * s)
    val srcSize = IntSize(faceWidth * s, part.h * s)
    val dstOffset = IntOffset((cx - width / 2f).roundToInt(), top.roundToInt())
    val dstSize = IntSize(dstWidth, dstHeight)
    if (part.mirror) {
        withTransform({ scale(scaleX = -1f, scaleY = 1f, pivot = Offset(cx, top)) }) {
            drawImage(
                image = skin.image, srcOffset = srcOffset, srcSize = srcSize,
                dstOffset = dstOffset, dstSize = dstSize,
                colorFilter = shade, filterQuality = FilterQuality.None
            )
        }
    } else {
        drawImage(
            image = skin.image, srcOffset = srcOffset, srcSize = srcSize,
            dstOffset = dstOffset, dstSize = dstSize,
            colorFilter = shade, filterQuality = FilterQuality.None
        )
    }
}
