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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.game.elements

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.tokito.TokitoRestart
import com.movtery.zalithlauncher.ui.components.pixel.DialogSurface
import com.movtery.zalithlauncher.ui.components.pixel.TokitoDialogButton
import kotlinx.coroutines.delay

/** After this many seconds without the game closing, the "force now" button shows up */
private const val SLOW_AFTER_SECONDS = 7

/**
 * Plag Launcher: the question and the wait of the quick restart of the game (see [TokitoRestart]).
 *
 * - the question ("Restart the game?") shows when the mods page, the menu or the performance tab ask for a restart;
 *   a mod that was turned on, turned off or installed says its name;
 * - after "Restart now" the screen shows how many seconds the game is taking to close (the world is saved, as when the
 *   window is closed). If it takes too long (a heavy mod, a frozen game) the player can force it: the game process
 *   ends and the launcher opens it again by itself, because [TokitoRestart.closing] is on.
 *
 * It sits over everything, so it also shows when the game menu is closed.
 *
 * @param onForceNow ends the game process now (the launcher opens the game again after that)
 */
@Composable
fun TokitoRestartOverlay(
    onForceNow: () -> Unit
) {
    val asking = TokitoRestart.asking
    val closing = TokitoRestart.closing
    if (asking == null && !closing) return

    //Back = "not now", but only before the game was asked to close
    BackHandler(enabled = asking != null && !closing) { TokitoRestart.cancelAsk() }

    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        while (true) {
            seconds = TokitoRestart.closingSeconds()
            delay(400)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            //the touches stop here, they do not reach the game behind the question
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        DialogSurface(
            modifier = Modifier
                .padding(16.dp)
                .widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (closing) {
                    Text(
                        text = stringResource(R.string.restart_closing_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.restart_closing_body, seconds),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    if (seconds >= SLOW_AFTER_SECONDS) {
                        Text(
                            text = stringResource(R.string.restart_slow_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TokitoDialogButton(
                            modifier = Modifier.fillMaxWidth(),
                            text = stringResource(R.string.restart_force_now),
                            onClick = onForceNow,
                            primary = false
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.restart_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val name = TokitoRestart.askingName
                    Text(
                        text = if (asking == TokitoRestart.Reason.MOD && name.isNotBlank()) {
                            stringResource(R.string.restart_body_mod, name)
                        } else {
                            stringResource(R.string.restart_body_menu)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TokitoDialogButton(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.restart_later),
                            onClick = { TokitoRestart.cancelAsk() },
                            primary = false
                        )
                        TokitoDialogButton(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.restart_now),
                            onClick = { TokitoRestart.confirm() },
                            primary = true
                        )
                    }
                }
            }
        }
    }
}
