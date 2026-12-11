/*
 * Plag Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.AllSettings

/**
 * Plag Launcher: the corners of the menus are squarer, with only a little of round, in every theme of the launcher
 * but the Minecraft one (that keeps its own look). This is the one place that says how much a corner shrinks, so the
 * pieces that have a corner of their own (cards, thumbnails, sheets, buttons) ask it, and the Material shapes of the
 * themes ([LauncherStyle.shapes]) use the same sizes.
 *
 * It reads the chosen theme from the settings; inside a composable that read is observed, so changing the theme
 * changes the corners at once.
 */
object PlagCorners {
    /** A corner of 4 dp or less is already square enough: it stays as it is */
    private const val UNTOUCHED = 4f

    /** How much of the old corner is left (a corner of 20 dp becomes 8 dp) */
    private const val FACTOR = 0.4f

    /** The smallest corner a piece that was round keeps, so it never looks cut with a knife */
    private const val SMALLEST = 3f

    /** The biggest corner of any menu piece now (a card that had 28 dp has this) */
    private const val BIGGEST = 10f

    /** The squarer corners apply: every theme but Minecraft */
    fun squarer(): Boolean = AllSettings.launcherStyle.state != LauncherStyle.MINECRAFT

    /** The corner that goes in place of [size]. The Minecraft theme (and a corner of 4 dp or less) keeps [size]. */
    fun of(size: Dp): Dp {
        if (!squarer() || size.value <= UNTOUCHED) return size
        return (size.value * FACTOR).coerceIn(SMALLEST, BIGGEST).dp
    }

    /** The shape of the buttons: a little round in the squarer themes, the full round one of Material in Minecraft */
    val buttonShape: Shape
        get() = if (squarer()) RoundedCornerShape(of(20.dp)) else CircleShape

    /** The shape of the search and text fields that were a pill */
    val fieldShape: Shape
        get() = if (squarer()) RoundedCornerShape(of(20.dp)) else RoundedCornerShape(percent = 50)
}
