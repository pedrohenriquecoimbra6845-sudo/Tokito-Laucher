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

import android.os.SystemClock
import com.movtery.zalithlauncher.setting.AllSettings

/** The numbers of the Statistics window */
data class StatsSnapshot(
    val playedMs: Long,
    val launches: Int,
    val longestMs: Long,
    val lastVersion: String,
    val lastMs: Long,
    val firstMs: Long,
    /** 0 when no frame was measured yet */
    val avgFps: Int,
    val bestFps: Int
)

/**
 * Plag Launcher: the statistics of the player. They are real numbers, counted on this phone and kept on it (nothing
 * is sent anywhere):
 *
 * - the time played counts only while the game is on the screen and drawing frames (the loading and the time with the
 *   app in the background do not count);
 * - the FPS is measured once every five seconds while the game is on the screen;
 * - the settings are shared between the game process and the launcher, so the window reads what the game wrote.
 */
object TokitoStats {
    private const val MAX_STEP_MS = 5L * 60L * 1000L

    private var lastTick = 0L
    private var foreground = false
    private var playing = false
    private var sessionMs = 0L

    /** The game opened (called once by the screen of the game) */
    fun gameStarted(versionName: String?) {
        val now = System.currentTimeMillis()
        if (AllSettings.statsFirstMs.getValue() == 0L) AllSettings.statsFirstMs.save(now)
        AllSettings.statsLaunches.save(AllSettings.statsLaunches.getValue() + 1)
        AllSettings.statsLastMs.save(now)
        if (!versionName.isNullOrBlank()) AllSettings.statsLastVersion.save(versionName)
        sessionMs = 0L
        playing = false
        foreground = true
        lastTick = SystemClock.elapsedRealtime()
    }

    /** The game came to the front (true) or went to the background (false) */
    fun setForeground(on: Boolean) {
        flush()
        foreground = on
        lastTick = SystemClock.elapsedRealtime()
    }

    /** Adds the time since the last call to the time played (only while the game is on the screen and drawing) */
    fun flush() {
        val now = SystemClock.elapsedRealtime()
        val step = (now - lastTick).coerceIn(0L, MAX_STEP_MS)
        lastTick = now
        if (!foreground || !playing || step == 0L) return
        sessionMs += step
        AllSettings.statsPlayedMs.save(AllSettings.statsPlayedMs.getValue() + step)
        AllSettings.statsLastMs.save(System.currentTimeMillis())
        if (sessionMs > AllSettings.statsLongestMs.getValue()) AllSettings.statsLongestMs.save(sessionMs)
    }

    /** One measure of the FPS of the game (a value below 5 means the game is not drawing yet) */
    fun sampleFps(fps: Int) {
        if (!foreground || fps < 5 || fps > 1000) return
        if (!playing) {
            playing = true
            lastTick = SystemClock.elapsedRealtime()
        }
        AllSettings.statsFpsSum.save(AllSettings.statsFpsSum.getValue() + fps)
        AllSettings.statsFpsCount.save(AllSettings.statsFpsCount.getValue() + 1L)
        if (fps > AllSettings.statsBestFps.getValue()) AllSettings.statsBestFps.save(fps)
    }

    fun snapshot(): StatsSnapshot {
        val count = AllSettings.statsFpsCount.getValue()
        return StatsSnapshot(
            playedMs = AllSettings.statsPlayedMs.getValue(),
            launches = AllSettings.statsLaunches.getValue(),
            longestMs = AllSettings.statsLongestMs.getValue(),
            lastVersion = AllSettings.statsLastVersion.getValue(),
            lastMs = AllSettings.statsLastMs.getValue(),
            firstMs = AllSettings.statsFirstMs.getValue(),
            avgFps = if (count > 0) (AllSettings.statsFpsSum.getValue() / count).toInt() else 0,
            bestFps = AllSettings.statsBestFps.getValue()
        )
    }

    /** Erases the numbers (the player asked for it) */
    fun reset() {
        AllSettings.statsPlayedMs.save(0L)
        AllSettings.statsLaunches.save(0)
        AllSettings.statsLongestMs.save(0L)
        AllSettings.statsLastVersion.save("")
        AllSettings.statsLastMs.save(0L)
        AllSettings.statsFirstMs.save(0L)
        AllSettings.statsFpsSum.save(0L)
        AllSettings.statsFpsCount.save(0L)
        AllSettings.statsBestFps.save(0)
    }
}
