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

package com.movtery.zalithlauncher.tokito

import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "TokitoLiveWatcher"

/**
 * Plag Launcher: notices that the player is live by asking Twitch and YouTube (with the account that the player
 * linked), once a minute while the game runs. Android before 15 cannot tell that a live app is sending the screen,
 * so this is how the launcher finds out: the result is [TokitoPerf.detectedLive], and the "Recording and live" preset
 * (60 FPS at most, 60 Hz, steady clock) turns on by itself, and off again when the live ends.
 *
 * It only asks when "recording and live detection" is on in the Performance category, and only asks whether the live
 * is on: the launcher never posts, never reads the chat and never sees the video. TikTok cannot be asked.
 */
class TokitoLiveWatcher(private val scope: CoroutineScope) {
    private var job: Job? = null

    fun start() {
        if (job != null) return
        job = scope.launch(Dispatchers.IO) {
            //let the game open first: the first minute is the busiest
            delay(FIRST_DELAY_MS)
            while (isActive) {
                if (AllSettings.captureAssist.getValue()) {
                    //the main process of the launcher may have renewed a key since the last time
                    LiveAccounts.reload()
                    if (LiveAccounts.canWatchLive()) {
                        val live = try {
                            LiveAccounts.isLive()
                        } catch (e: Exception) {
                            Logger.warning(TAG, "Could not ask whether the live is on", e)
                            null
                        }
                        //no answer (no internet): the last answer stays
                        if (live != null) withContext(Dispatchers.Main) { TokitoPerf.detectedLive = live }
                    }
                } else if (TokitoPerf.detectedLive) {
                    withContext(Dispatchers.Main) { TokitoPerf.detectedLive = false }
                }
                delay(POLL_MS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        TokitoPerf.detectedLive = false
    }

    private companion object {
        const val FIRST_DELAY_MS = 20_000L
        const val POLL_MS = 60_000L
    }
}
