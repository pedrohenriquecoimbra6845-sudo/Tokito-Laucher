/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ColorFilter
import com.movtery.zalithlauncher.setting.AllSettings
import android.graphics.ColorMatrix as AndroidColorMatrix
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix

/**
 * Plag Launcher: the colors of the background of the launcher (the moving video, the GIF and the still picture).
 * The three sliders of the Launcher settings are saturation (0 to 200 %), brightness (-50 to 50) and contrast
 * (50 to 150 %); the middle of every slider is "as the file is" and then no filter is used at all (it costs nothing).
 */
object BackgroundLook {
    /** The 4x5 color matrix of the three values (saturation first, then contrast and brightness), or null when nothing changes */
    fun values(saturation: Int, brightness: Int, contrast: Int): FloatArray? {
        if (saturation == 100 && brightness == 0 && contrast == 100) return null
        val matrix = AndroidColorMatrix()
        matrix.setSaturation(saturation.coerceIn(0, 200) / 100f)
        val c = contrast.coerceIn(50, 150) / 100f
        //the contrast turns around the middle gray (128) and the brightness moves everything up or down
        val t = (1f - c) * 128f + brightness.coerceIn(-50, 50) * 2.55f
        matrix.postConcat(
            AndroidColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        return matrix.array
    }

    /** The values of the three sliders of the settings right now (null = as the file is) */
    fun current(): FloatArray? = values(
        AllSettings.backgroundSaturation.state,
        AllSettings.backgroundBrightness.state,
        AllSettings.backgroundContrast.state
    )
}

/** The filter of the three sliders for a still picture or a GIF (null = as the file is). It follows the sliders by itself. */
@Composable
fun rememberBackgroundColorFilter(): ColorFilter? {
    val saturation = AllSettings.backgroundSaturation.state
    val brightness = AllSettings.backgroundBrightness.state
    val contrast = AllSettings.backgroundContrast.state
    return remember(saturation, brightness, contrast) {
        BackgroundLook.values(saturation, brightness, contrast)?.let { ColorFilter.colorMatrix(ComposeColorMatrix(it)) }
    }
}
