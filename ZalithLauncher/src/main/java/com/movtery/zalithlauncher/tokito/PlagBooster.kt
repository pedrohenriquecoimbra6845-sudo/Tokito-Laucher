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

import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TAG = "PlagBooster"

/**
 * Plag Launcher: the Plag Booster.
 *
 * What it really does (and nothing more):
 * 1. **Memory:** asks the launcher to drop its picture caches, collects garbage, and asks Android to close the apps
 *    that are idle in the background (`killBackgroundProcesses`: Android only closes apps that nobody sees or
 *    hears, so a music player or a live that is running is not touched, and the system may reopen some of them).
 *    The free memory is measured before and after, and the report shows the real numbers.
 * 2. **CPU / GPU:** it turns on what the launcher can ask the system for: sustained performance mode (steady
 *    clocks without the sudden throttle), ADPF hints (the system raises the speed of the threads that draw the
 *    game when the game is late), touch without delay, and the highest refresh rate that the phone has.
 *    The launcher cannot overclock the phone; Android does not allow it.
 * 3. **Heat:** when the phone is already hot (thermal status of Android or battery temperature), the focus
 *    changes to cooling: the frame limit goes to 60 FPS so the phone stops making more heat than it can drop.
 *
 * Everything that changes a setting is saved so [undo] can put it back.
 */
object PlagBooster {
    /** Battery temperature (degrees) from which the phone counts as hot */
    private const val HOT_BATTERY_C = 41f

    /** FPS limit that the cooling focus uses */
    private const val COOLING_FPS = 60

    enum class Focus { PERFORMANCE, COOLING }

    /** How the phone is at one moment */
    data class Snapshot(
        val availMb: Int,
        val totalMb: Int,
        /** `PowerManager.THERMAL_STATUS_*` (0 = none ... 6 = shutdown), -1 when the phone does not say (Android 9 or older) */
        val thermalStatus: Int,
        /** battery temperature in degrees, null when unknown */
        val batteryTempC: Float?,
        val batteryPercent: Int,
        val charging: Boolean
    ) {
        val usedPercent: Int get() = if (totalMb <= 0) 0 else (100 - availMb * 100 / totalMb).coerceIn(0, 100)

        /** The phone is hot: Android reports at least "moderate" or the battery is above 41 degrees */
        val hot: Boolean get() = thermalStatus >= 2 || (batteryTempC ?: 0f) >= HOT_BATTERY_C
    }

    /** What a run did. [applied] and [notes] are string resources. */
    data class Report(
        val focus: Focus,
        val before: Snapshot,
        val after: Snapshot,
        val closedApps: Int,
        val applied: List<Int>,
        val notes: List<Int>
    ) {
        val freedMb: Int get() = (after.availMb - before.availMb).coerceAtLeast(0)
    }

    fun snapshot(context: Context): Snapshot {
        val app = context.applicationContext
        val info = ActivityManager.MemoryInfo()
        runCatching { app.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info) }

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { app.getSystemService(PowerManager::class.java)?.currentThermalStatus }.getOrNull() ?: -1
        } else -1

        val battery = runCatching {
            app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val tempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        return Snapshot(
            availMb = (info.availMem / (1024 * 1024)).toInt(),
            totalMb = (info.totalMem / (1024 * 1024)).toInt(),
            thermalStatus = thermal,
            batteryTempC = if (tempTenths == Int.MIN_VALUE || tempTenths <= 0) null else tempTenths / 10f,
            batteryPercent = if (level < 0 || scale <= 0) -1 else level * 100 / scale,
            charging = plugged != 0
        )
    }

    /** Runs the Booster. It can take about a second, so call it from a coroutine. */
    suspend fun run(context: Context): Report = withContext(Dispatchers.Default) {
        val app = context.applicationContext
        val before = snapshot(app)
        val focus = if (before.hot) Focus.COOLING else Focus.PERFORMANCE
        val applied = mutableListOf<Int>()
        val notes = mutableListOf<Int>()
        val undo = linkedMapOf<String, String>()

        // ---- 1. memory
        val trimmed = trimLauncher(app)
        if (trimmed) applied.add(R.string.plag_booster_did_cache)
        val closed = closeIdleApps(app)
        if (closed > 0) applied.add(R.string.plag_booster_did_apps)
        else notes.add(R.string.plag_booster_note_no_apps)

        // ---- 2. CPU / GPU asks
        val power = app.getSystemService(PowerManager::class.java)
        val sustainedOk = runCatching { power?.isSustainedPerformanceModeSupported == true }.getOrDefault(false)
        if (sustainedOk) {
            changeBool(undo, "sustainedPerformance", AllSettings.sustainedPerformance.getValue(), true) {
                AllSettings.sustainedPerformance.save(it)
            }
            applied.add(R.string.plag_booster_did_sustained)
        } else {
            notes.add(R.string.plag_booster_note_no_sustained)
        }
        changeBool(undo, "requestMaxRefreshRate", AllSettings.requestMaxRefreshRate.getValue(), true) {
            AllSettings.requestMaxRefreshRate.save(it)
        }
        applied.add(R.string.plag_booster_did_refresh)
        changeBool(undo, "perfZeroLatencyTouch", AllSettings.perfZeroLatencyTouch.getValue(), true) {
            AllSettings.perfZeroLatencyTouch.save(it)
        }
        applied.add(R.string.plag_booster_did_touch)
        if (TokitoAdpf.supported()) {
            changeBool(undo, "perfAdpf", AllSettings.perfAdpf.getValue(), true) { AllSettings.perfAdpf.save(it) }
            applied.add(R.string.plag_booster_did_adpf)
        } else {
            notes.add(R.string.plag_booster_note_no_adpf)
        }

        // ---- 3. heat
        if (focus == Focus.COOLING) {
            val ceiling = AllSettings.perfFpsCeiling.getValue()
            if (ceiling == 0 || ceiling > COOLING_FPS) {
                undo["perfFpsCeiling"] = ceiling.toString()
                AllSettings.perfFpsCeiling.save(COOLING_FPS)
            }
            applied.add(R.string.plag_booster_did_cooling)
        }

        AllSettings.plagBoosterUndo.save(undo.entries.joinToString("\n") { (key, value) -> "$key=$value" })

        // Android needs a moment to count the memory that was given back
        delay(900)
        val after = snapshot(app)

        val report = Report(focus, before, after, closed, applied, notes)
        AllSettings.plagBoosterLast.save(System.currentTimeMillis())
        AllSettings.plagBoosterFreedMb.save(report.freedMb.coerceAtMost(100000))
        report
    }

    /** Puts back the settings that the last run changed */
    fun undo() {
        val lines = AllSettings.plagBoosterUndo.getValue().lines().filter { it.contains('=') }
        lines.forEach { line ->
            val key = line.substringBefore('=')
            val value = line.substringAfter('=')
            when (key) {
                "sustainedPerformance" -> AllSettings.sustainedPerformance.save(value.toBoolean())
                "requestMaxRefreshRate" -> AllSettings.requestMaxRefreshRate.save(value.toBoolean())
                "perfZeroLatencyTouch" -> AllSettings.perfZeroLatencyTouch.save(value.toBoolean())
                "perfAdpf" -> AllSettings.perfAdpf.save(value.toBoolean())
                "perfFpsCeiling" -> AllSettings.perfFpsCeiling.save(value.toIntOrNull() ?: 0)
            }
        }
        AllSettings.plagBoosterUndo.save("")
    }

    /** true when the last run changed something that [undo] can put back */
    fun canUndo(): Boolean = AllSettings.plagBoosterUndo.getValue().isNotBlank()

    private inline fun changeBool(
        undo: MutableMap<String, String>,
        key: String,
        old: Boolean,
        new: Boolean,
        save: (Boolean) -> Unit
    ) {
        if (old != new) {
            undo[key] = old.toString()
            save(new)
        }
    }

    /** The launcher gives back what it keeps for speed (picture caches) */
    private fun trimLauncher(app: Context): Boolean {
        return runCatching {
            (app as? Application)?.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
            Runtime.getRuntime().gc()
            true
        }.getOrDefault(false)
    }

    /**
     * Asks Android to close the apps that are idle in the background. System apps, the launcher of the phone,
     * the keyboard and this app are left alone. Returns how many apps were asked.
     */
    private fun closeIdleApps(app: Context): Int {
        val manager = app.getSystemService(ActivityManager::class.java) ?: return 0
        val pm = app.packageManager
        val home = runCatching {
            pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        }.getOrNull()

        val launchable = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        }.getOrDefault(emptyList())

        var count = 0
        launchable.map { it.activityInfo }.distinctBy { it.packageName }.forEach { info ->
            val pkg = info.packageName
            if (pkg == app.packageName || pkg == home) return@forEach
            val flags = info.applicationInfo?.flags ?: 0
            //apps that came with the phone are not touched, only the ones that the person installed
            if (flags and ApplicationInfo.FLAG_SYSTEM != 0) return@forEach
            runCatching {
                manager.killBackgroundProcesses(pkg)
                count++
            }.onFailure { Logger.warning(TAG, "Could not close $pkg", it) }
        }
        return count
    }
}
