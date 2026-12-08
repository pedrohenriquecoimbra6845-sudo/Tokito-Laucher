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
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.game.launch.DeviceProfile
import com.movtery.zalithlauncher.game.launch.MCOptions
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.utils.isLowerVer
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlin.math.roundToInt

private const val TAG = "TokitoPerf"

/**
 * Plag Launcher: the logic of the Performance category (the options of the "Starling" style list).
 *
 * Everything that is here has a real effect, and it is applied in one of two moments:
 * - **while the game runs:** the FPS ceiling (frame limiter of the launcher), the refresh rate that the screen is
 *   asked for and the touch dispatch (see `VMActivity` and `FpsGovernor`);
 * - **when the game starts:** vertical sync and the Super Performance Mode (they are written in the options of the
 *   game and in the environment of the process, see `GameHandler` and `Launcher`).
 *
 * The three "modes" of the Experimental list work on top of the others:
 * - **Battery:** 60 FPS, vertical sync on, screen at 60 Hz.
 * - **Max FPS:** no ceiling, vertical sync off, the highest refresh rate that the phone may ask for.
 * - **Super Performance:** the video options of the game that cost the most go to the lightest value.
 */
object TokitoPerf {
    /** Highest refresh rate of the list on a phone that is not old (the Display refresh rate setting) */
    const val MAX_HZ_NEW_PHONE = 165

    /** A phone from 2020 or before (see [DeviceProfile.isOldPhone]) goes up to 120 Hz */
    const val MAX_HZ_OLD_PHONE = 120

    /** FPS of the Battery mode */
    const val BATTERY_FPS = 60

    // ------------------------------------------------------------------------------ Recording and live

    const val CAPTURE_NONE = 0

    /** The screen is being recorded, or a live is going out */
    const val CAPTURE_ON = 1

    /** A screen recorder or a live app follows 60 FPS at most, so the game does not draw more than that */
    const val CAPTURE_FPS = 60

    /** What the launcher noticed by itself (Android 15 and newer tells when the screen is recorded) */
    var detectedCapture by mutableIntStateOf(CAPTURE_NONE)

    /** The Twitch or YouTube account of the player says that the live is on (see [TokitoLiveWatcher]) */
    var detectedLive by mutableStateOf(false)

    /** What the player chose: -1 = automatic, 0 = off, 1 = on. It is kept between games. */
    val forcedCapture: Int get() = AllSettings.captureMode.state

    fun setForcedCapture(value: Int) {
        AllSettings.captureMode.save(value.coerceIn(-1, 1))
    }

    /**
     * Recording and live: [CAPTURE_ON] while it is on.
     * While it is on the launcher lightens its own work ([lightUi]). It only touches the frame limit (60), the refresh
     * rate of the screen (60 Hz) and the steady clock when the player turned on "limit the FPS" ([limitsFps]), so by
     * default nothing lowers the FPS on purpose. The FPS mode of the player is never changed.
     */
    fun captureNow(): Int = when (AllSettings.captureMode.state) {
        1 -> CAPTURE_ON
        0 -> CAPTURE_NONE
        else -> if (AllSettings.captureAssist.state) {
            if (detectedLive) CAPTURE_ON else detectedCapture
        } else {
            CAPTURE_NONE
        }
    }

    /** Recording or live is on and the player wants the 60 FPS / 60 Hz / steady clock preset too */
    fun limitsFps(): Boolean = captureNow() != CAPTURE_NONE && AllSettings.captureLimitFps.state

    /**
     * The launcher stops its own effects (blur, moving backgrounds, animated bars, snow): recording or live is on and
     * the player left "lighten the launcher" on. It is a state read, so the screens change by themselves.
     */
    fun lightUi(): Boolean = AllSettings.captureLightUi.state && captureNow() != CAPTURE_NONE

    private const val SUPER_BACKUP = "tokito_super_backup.txt"
    private const val ABSENT = "~absent~"

    /** FPS ceilings of the list (0 = no ceiling) */
    val ceilingChoices: List<Int> = listOf(0, 30, 45, 60, 90, 120, 144, 165, 240, 260)

    /** The highest refresh rate that the list offers on this phone */
    fun maxSelectableHz(): Int = if (DeviceProfile.isOldPhone) MAX_HZ_OLD_PHONE else MAX_HZ_NEW_PHONE

    /** The refresh rates of the list: 0 (the launcher chooses) and the usual rates up to [maxSelectableHz] */
    fun hzChoices(): List<Int> {
        val max = maxSelectableHz()
        return listOf(0, 60, 90, 120, 144, 165).filter { it == 0 || it <= max }
    }

    /** The refresh rates that the screen really has (the others of the list are only a request) */
    fun supportedRates(context: Context): Set<Int> {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return emptySet()
        return runCatching {
            display.supportedModes.map { it.refreshRate.roundToInt() }.toSet()
        }.getOrDefault(emptySet())
    }

    fun batteryOn(): Boolean = AllSettings.perfBatteryMode.getValue()

    fun maxFpsOn(): Boolean = AllSettings.perfMaxFpsMode.getValue()

    /** The Battery and the Max FPS modes exclude each other */
    fun setBatteryMode(on: Boolean) {
        AllSettings.perfBatteryMode.save(on)
        if (on) AllSettings.perfMaxFpsMode.save(false)
    }

    fun setMaxFpsMode(on: Boolean) {
        AllSettings.perfMaxFpsMode.save(on)
        if (on) AllSettings.perfBatteryMode.save(false)
    }

    /** The FPS ceiling that is really used (0 = none) */
    fun effectiveCeiling(): Int {
        val base = when {
            maxFpsOn() -> 0
            batteryOn() -> {
                val own = AllSettings.perfFpsCeiling.getValue()
                if (own in 1 until BATTERY_FPS) own else BATTERY_FPS
            }
            else -> AllSettings.perfFpsCeiling.getValue()
        }
        return if (limitsFps() && (base == 0 || base > CAPTURE_FPS)) CAPTURE_FPS else base
    }

    /** Vertical sync that is really used */
    fun effectiveVsync(): Boolean = when {
        maxFpsOn() -> false
        batteryOn() -> true
        else -> AllSettings.perfVsync.getValue()
    }

    /** The refresh rate that the screen is asked for (0 = the launcher decides) */
    fun effectiveHz(): Int = when {
        limitsFps() -> CAPTURE_FPS
        maxFpsOn() -> maxSelectableHz()
        batteryOn() -> BATTERY_FPS
        else -> AllSettings.perfDisplayHz.getValue().coerceAtMost(maxSelectableHz())
    }

    /** Touch dispatch without grouping the events with the frames of the screen */
    fun zeroLatencyTouch(): Boolean = AllSettings.perfZeroLatencyTouch.getValue()

    /** The environment of the game process */
    fun applyEnv(envMap: MutableMap<String, String>) {
        //without this variable the swap interval of the Zink path stays at 0 (see egl_bridge.c)
        if (effectiveVsync()) envMap["POJAV_VSYNC_IN_ZINK"] = "1"
    }

    /**
     * The options of the game that this category changes. Called before [MCOptions.save] when the game starts.
     * It never throws: a failure here must not stop the game from opening.
     */
    fun applyGameOptions(version: Version) {
        runCatching { applyVsyncOption() }
            .onFailure { Logger.warning(TAG, "Could not write the vertical sync option", it) }
        runCatching { applyClouds(version) }
            .onFailure { Logger.warning(TAG, "Could not write the cloud option", it) }
        runCatching { applyRenderDistance() }
            .onFailure { Logger.warning(TAG, "Could not write the render distance", it) }
        runCatching { applySuperMode(version) }
            .onFailure { Logger.warning(TAG, "Could not apply the Super Performance Mode", it) }
    }

    private fun applyVsyncOption() {
        if (effectiveVsync()) {
            MCOptions.set("enableVsync", "true")
            AllSettings.perfVsyncApplied.save(true)
        } else if (AllSettings.perfVsyncApplied.getValue()) {
            //the launcher turned it on at the last start: put it back
            MCOptions.set("enableVsync", "false")
            AllSettings.perfVsyncApplied.save(false)
        }
    }

    /** Render distance in chunks (0 = the game decides). The same key is used by every version of the game. */
    private fun applyRenderDistance() {
        val chunks = AllSettings.perfRenderDistance.getValue()
        if (chunks <= 0) return
        MCOptions.set("renderDistance", chunks.coerceIn(2, 32).toString())
    }

    /** Cloud rendering: 0 = the game decides, 1 = off, 2 = fast, 3 = fancy */
    private fun applyClouds(version: Version) {
        val choice = AllSettings.perfClouds.getValue()
        if (choice == 0) return
        val mc = version.getVersionInfo()?.minecraftVersion.orEmpty()
        val veryOld = mc.isNotEmpty() && mc.isLowerVer("1.9")
        val oldFormat = mc.isNotEmpty() && mc.isLowerVer("1.16")
        if (veryOld) {
            MCOptions.set("clouds", if (choice == 1) "false" else "true")
        } else {
            val word = when (choice) {
                1 -> "false"
                2 -> "fast"
                else -> "true"
            }
            MCOptions.set("renderClouds", if (oldFormat) word else "\"$word\"")
        }
    }

    // ------------------------------------------------------------------------------------ Super Performance Mode

    /** The lightest value of the video options that cost the most. Unknown keys are ignored by the game. */
    private fun superValues(version: Version): Map<String, String> {
        val mc = version.getVersionInfo()?.minecraftVersion.orEmpty()
        val oldFormat = mc.isNotEmpty() && mc.isLowerVer("1.16")
        val veryOld = mc.isNotEmpty() && mc.isLowerVer("1.9")
        return buildMap {
            put("particles", "2")
            put("fancyGraphics", "false")
            put("graphicsMode", "0")
            put("entityShadows", "false")
            put("ao", if (oldFormat) "0" else "false")
            put("biomeBlendRadius", "0")
            put("mipmapLevels", "0")
            when {
                veryOld -> put("clouds", "false")
                oldFormat -> put("renderClouds", "false")
                else -> put("renderClouds", "\"false\"")
            }
        }
    }

    private fun applySuperMode(version: Version) {
        val gameDir = runCatching { version.getGameDir() }.getOrNull() ?: return
        val backupFile = File(gameDir, SUPER_BACKUP)
        val saved = readBackup(backupFile)

        if (AllSettings.perfSuperMode.getValue()) {
            val result = linkedMapOf<String, Pair<String, String>>()
            superValues(version).forEach { (key, applied) ->
                val current = MCOptions.get(key)
                val original = saved[key]?.first ?: current ?: ABSENT
                if (current != applied) MCOptions.set(key, applied)
                result[key] = original to applied
            }
            writeBackup(backupFile, result)
        } else if (saved.isNotEmpty()) {
            saved.forEach { (key, pair) ->
                val (original, applied) = pair
                //an option that the player changed in the game after that is left as the player chose
                if (MCOptions.get(key) != applied) return@forEach
                if (original == ABSENT) MCOptions.remove(key) else MCOptions.set(key, original)
            }
            backupFile.delete()
        }
    }

    private fun readBackup(file: File): Map<String, Pair<String, String>> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                if (parts.size == 3) parts[0] to (parts[1] to parts[2]) else null
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun writeBackup(file: File, values: Map<String, Pair<String, String>>) {
        runCatching {
            file.writeText(values.entries.joinToString("\n") { (key, pair) -> "$key\t${pair.first}\t${pair.second}" })
        }.onFailure { Logger.warning(TAG, "Could not write the backup of the Super Performance Mode", it) }
    }
}
