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

package com.movtery.zalithlauncher.tokito

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.game.launch.DisplayRates
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "PlagFluid"

/**
 * Plag Launcher: the launcher is fluid and adapts to the phone.
 *
 * - **Refresh rate:** the screens of the launcher ask for the highest refresh rate that the screen has (the old
 *   code locked them to 60 Hz). It follows the "Request max refresh rate" switch. The game has its own policy.
 * - **Adaptive quality:** the window tells how long every frame took ([FrameMetrics]). When most of the frames are
 *   slower than the refresh rate allows, for a few seconds in a row, the effects that cost the most are turned off
 *   ([level] 1: blur, flowing borders, flames) and then the moving background stops ([level] 2). When the phone is
 *   calm for a good while they come back, one level at a time. A level that just came back and failed again waits
 *   longer the next time, so it never goes up and down all the time.
 *
 * The screens read [level] through `TokitoPerf.lightUi()` and `TokitoPerf.pauseVideo()`, which are state reads, so
 * nothing needs to be told when it changes. The switch "Adaptive launcher" (`plagAdaptiveUi`) turns the quality
 * part off; the refresh rate part is always applied.
 */
object PlagFluid {
    /** 0 = everything on, 1 = lighter (no blur, flowing borders or flames), 2 = lightest (the moving background stops) */
    var level by mutableIntStateOf(0)
        private set

    private const val WINDOW_FRAMES = 120
    private const val SLOW_FACTOR = 1.3
    private const val RAISE_RATIO = 0.30f
    private const val CALM_RATIO = 0.08f
    private const val RAISE_AFTER_WINDOWS = 3
    private const val LOWER_AFTER_WINDOWS = 10
    private const val STARTUP_GRACE_MS = 4000L
    private const val HOLD_START_MS = 60_000L
    private const val HOLD_MAX_MS = 480_000L
    private const val QUICK_RETURN_MS = 120_000L

    private var listener: Window.OnFrameMetricsAvailableListener? = null
    private var listenerWindow: Window? = null
    private var display: Display? = null
    private var attachedAt = 0L

    private var frames = 0
    private var slow = 0
    private var strikes = 0
    private var calm = 0
    private var holdUntil = 0L
    private var holdMs = HOLD_START_MS
    private var lastLowerAt = 0L

    /** Highest refresh rate request for the window of the launcher (the same-resolution modes only) */
    fun applyMaxHz(activity: Activity) {
        runCatching {
            val window = activity.window
            val attributes = window.attributes
            if (!AllSettings.requestMaxRefreshRate.getValue()) {
                if (attributes.preferredDisplayModeId != 0) {
                    attributes.preferredDisplayModeId = 0
                    window.attributes = attributes
                }
            } else {
                val shown = displayOf(activity)
                val best = shown?.let { DisplayRates.sameResolutionModes(it).maxByOrNull { mode -> mode.refreshRate } }
                if (best != null && attributes.preferredDisplayModeId != best.modeId) {
                    attributes.preferredDisplayModeId = best.modeId
                    window.attributes = attributes
                }
            }
        }.onFailure { Logger.warning(TAG, "Could not ask for the refresh rate", it) }
    }

    /** Starts to watch the frames of this window (the activity of the launcher) and asks for the highest refresh rate */
    fun attach(activity: Activity) {
        applyMaxHz(activity)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        detach()
        runCatching {
            val window = activity.window
            display = displayOf(activity)
            attachedAt = SystemClock.elapsedRealtime()
            frames = 0
            slow = 0
            strikes = 0
            calm = 0
            val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                val first = metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
                onFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION), first)
            }
            window.addOnFrameMetricsAvailableListener(frameListener, Handler(Looper.getMainLooper()))
            listener = frameListener
            listenerWindow = window
        }.onFailure { Logger.warning(TAG, "Could not watch the frames", it) }
    }

    fun detach() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val frameListener = listener
            val window = listenerWindow
            if (frameListener != null && window != null) {
                runCatching { window.removeOnFrameMetricsAvailableListener(frameListener) }
            }
        }
        listener = null
        listenerWindow = null
        display = null
        level = 0
    }

    private fun displayOf(activity: Activity): Display? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                activity.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            }
        }.getOrNull()
    }

    private fun onFrame(totalNs: Long, first: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!AllSettings.plagAdaptiveUi.getValue()) {
            if (level != 0) level = 0
            frames = 0
            slow = 0
            return
        }
        //the first frames of a screen that opens are always slow and say nothing about the phone
        if (first || now - attachedAt < STARTUP_GRACE_MS) return

        val hz = display?.refreshRate?.takeIf { it >= 30f } ?: 60f
        val budgetNs = (1_000_000_000.0 / hz)
        frames++
        if (totalNs > budgetNs * SLOW_FACTOR) slow++
        if (frames < WINDOW_FRAMES) return

        val ratio = slow.toFloat() / frames
        frames = 0
        slow = 0
        when {
            ratio >= RAISE_RATIO -> {
                strikes++
                calm = 0
            }
            ratio <= CALM_RATIO -> {
                calm++
                strikes = 0
            }
            else -> strikes = 0
        }

        if (strikes >= RAISE_AFTER_WINDOWS && level < 2) {
            level += 1
            strikes = 0
            //a level that came back a short while ago and failed again: wait longer before trying it again
            holdMs = if (now - lastLowerAt < QUICK_RETURN_MS) (holdMs * 2).coerceAtMost(HOLD_MAX_MS) else HOLD_START_MS
            holdUntil = now + holdMs
            Logger.info(TAG, "Launcher lighter: level $level (hold ${holdMs / 1000}s)")
        } else if (calm >= LOWER_AFTER_WINDOWS && level > 0 && now >= holdUntil) {
            level -= 1
            calm = 0
            lastLowerAt = now
            holdUntil = now + HOLD_START_MS
            Logger.info(TAG, "Launcher back to level $level")
        }
    }
}
