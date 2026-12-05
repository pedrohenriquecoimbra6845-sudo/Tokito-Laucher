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

package com.movtery.zalithlauncher.setting.enums

import com.movtery.zalithlauncher.R

/**
 * Plag Launcher: the look of the loading screen of the game (the screen that covers the loading bar of Minecraft).
 * [RANDOM] picks another one of the others every time the game opens.
 */
enum class LoadingTheme(val nameRes: Int) {
    /** Liquid glass in black, white and gray (the look of the launcher) */
    GLASS(R.string.boot_theme_glass),
    PIXEL(R.string.boot_theme_pixel),
    NEON(R.string.boot_theme_neon),
    NETHER(R.string.boot_theme_nether),
    END(R.string.boot_theme_end),
    OVERWORLD(R.string.boot_theme_overworld),
    RANDOM(R.string.boot_theme_random)
}
