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

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * "Plag": the black, white and gray theme of Plag Launcher. There is no hue at all: every surface is a step of
 * gray, the accent is white (dark theme) or almost black (light theme). Only the error colors keep a red,
 * because a red warning has to stay readable. All values were chosen for this project.
 */
internal val plagDark: ColorScheme = darkColorScheme(
    primary = Color(0xFFF2F2F2),
    onPrimary = Color(0xFF0A0A0A),
    primaryContainer = Color(0xFF2A2A2A),
    onPrimaryContainer = Color(0xFFEDEDED),
    secondary = Color(0xFFBDBDBD),
    onSecondary = Color(0xFF101010),
    secondaryContainer = Color(0xFF333333),
    onSecondaryContainer = Color(0xFFE4E4E4),
    tertiary = Color(0xFF9E9E9E),
    onTertiary = Color(0xFF101010),
    tertiaryContainer = Color(0xFF3D3D3D),
    onTertiaryContainer = Color(0xFFE0E0E0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF050505),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF080808),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF1C1C1C),
    onSurfaceVariant = Color(0xFFB5B5B5),
    outline = Color(0xFF7A7A7A),
    outlineVariant = Color(0xFF333333),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFEDEDED),
    inverseOnSurface = Color(0xFF101010),
    inversePrimary = Color(0xFF2B2B2B),
    surfaceDim = Color(0xFF030303),
    surfaceBright = Color(0xFF2E2E2E),
    surfaceContainerLowest = Color(0xFF020202),
    surfaceContainerLow = Color(0xFF0E0E0E),
    surfaceContainer = Color(0xFF151515),
    surfaceContainerHigh = Color(0xFF1D1D1D),
    surfaceContainerHighest = Color(0xFF262626),
)

internal val plagLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF1A1A1A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E6),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF4A4A4A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCDCDC),
    onSecondaryContainer = Color(0xFF1A1A1A),
    tertiary = Color(0xFF6B6B6B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD6D6D6),
    onTertiaryContainer = Color(0xFF1A1A1A),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF7F7F7),
    onBackground = Color(0xFF121212),
    surface = Color(0xFFF7F7F7),
    onSurface = Color(0xFF121212),
    surfaceVariant = Color(0xFFE3E3E3),
    onSurfaceVariant = Color(0xFF4A4A4A),
    outline = Color(0xFF7D7D7D),
    outlineVariant = Color(0xFFCACACA),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2B2B2B),
    inverseOnSurface = Color(0xFFF2F2F2),
    inversePrimary = Color(0xFFEDEDED),
    surfaceDim = Color(0xFFDADADA),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF1F1F1),
    surfaceContainer = Color(0xFFEBEBEB),
    surfaceContainerHigh = Color(0xFFE5E5E5),
    surfaceContainerHighest = Color(0xFFDFDFDF),
)

/** Palette of the Liquid Glass "Plag" mode: dark gray glass, always in the dark theme */
internal val glassMono: ColorScheme = plagDark
