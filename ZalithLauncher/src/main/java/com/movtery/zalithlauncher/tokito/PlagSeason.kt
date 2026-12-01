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

package com.movtery.zalithlauncher.tokito

import java.time.LocalDate

/**
 * Plag Launcher: things that exist only for a time.
 *
 * - The Christmas photo of the P is the profile picture only from December 1 to January 6.
 * - The "Plag Christmas" wallpaper is launched on [NATAL_WALLPAPER_FROM] (before the Christmas supper) and
 *   leaves the list after January 6. To launch it earlier or later, change the date here.
 */
object PlagSeason {
    /** Day the Christmas wallpaper appears in the lists */
    val NATAL_WALLPAPER_FROM: LocalDate = LocalDate.of(2026, 12, 20)

    private fun inChristmasWindow(day: LocalDate): Boolean =
        day.monthValue == 12 || (day.monthValue == 1 && day.dayOfMonth <= 6)

    /** The Christmas photo is the profile picture today */
    fun christmasProfileOn(day: LocalDate = LocalDate.now()): Boolean = inChristmasWindow(day)

    /** The Christmas wallpaper is launched today */
    fun natalWallpaperOn(day: LocalDate = LocalDate.now()): Boolean =
        !day.isBefore(NATAL_WALLPAPER_FROM) && inChristmasWindow(day)
}
