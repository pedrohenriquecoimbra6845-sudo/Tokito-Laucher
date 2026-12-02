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

import android.content.Context
import android.os.Build
import android.view.WindowManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.util.function.Consumer

private const val TAG = "TokitoCapture"

/**
 * Plag Launcher: notices that the screen is being recorded (or that a live app is sending it), so the "Recording and
 * live" preset of the Performance category can turn on by itself.
 *
 * Android 15 and newer tells an app when its window is visible in a screen recording (`DETECT_SCREEN_RECORDING`,
 * it needs no question to the player). Older Androids have no way to tell, and then the preset is turned on by hand
 * in the game menu. The result is [TokitoPerf.detectedCapture].
 */
class TokitoCaptureWatcher(private val context: Context) {
    private var callback: Consumer<Int>? = null

    /** true when this Android can tell */
    val canDetect: Boolean get() = supported()

    fun start() {
        if (!supported() || callback != null) return
        runCatching {
            val manager = context.getSystemService(WindowManager::class.java) ?: return
            val listener = Consumer<Int> { state ->
                TokitoPerf.detectedCapture = if (state == WindowManager.SCREEN_RECORDING_STATE_VISIBLE) {
                    TokitoPerf.CAPTURE_ON
                } else {
                    TokitoPerf.CAPTURE_NONE
                }
            }
            val first = manager.addScreenRecordingCallback(context.mainExecutor, listener)
            callback = listener
            TokitoPerf.detectedCapture =
                if (first == WindowManager.SCREEN_RECORDING_STATE_VISIBLE) TokitoPerf.CAPTURE_ON else TokitoPerf.CAPTURE_NONE
        }.onFailure { Logger.warning(TAG, "Could not watch the screen recording state", it) }
    }

    fun stop() {
        val listener = callback ?: return
        callback = null
        TokitoPerf.detectedCapture = TokitoPerf.CAPTURE_NONE
        if (supported()) {
            runCatching { context.getSystemService(WindowManager::class.java)?.removeScreenRecordingCallback(listener) }
        }
    }

    companion object {
        /** Android 15 (API 35) */
        fun supported(): Boolean = Build.VERSION.SDK_INT >= 35
    }
}
