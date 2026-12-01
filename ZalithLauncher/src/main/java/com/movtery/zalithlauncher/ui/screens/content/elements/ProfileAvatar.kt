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

package com.movtery.zalithlauncher.ui.screens.content.elements

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.isTokiAuthAccount
import com.movtery.zalithlauncher.tokito.Brand
import com.movtery.zalithlauncher.tokito.PlagSeason

/**
 * Plag Launcher: the profile picture of a TokiAuth account is the logo of the launcher (the P) and, from
 * December 1 to January 6, the Christmas photo of the P. The other accounts keep the face of their skin.
 */
@Composable
fun ProfileAvatar(
    modifier: Modifier = Modifier,
    account: Account,
    avatarSize: Dp = 64.dp,
    refreshKey: Any? = null
) {
    if (Brand.isPlag && account.isTokiAuthAccount()) {
        Image(
            modifier = modifier
                .size(avatarSize)
                .clip(CircleShape),
            painter = painterResource(
                if (PlagSeason.christmasProfileOn()) R.drawable.plag_natal_avatar else R.drawable.tokito_logo
            ),
            contentDescription = null
        )
    } else {
        PlayerFace(
            modifier = modifier,
            account = account,
            avatarSize = avatarSize,
            refreshKey = refreshKey
        )
    }
}
