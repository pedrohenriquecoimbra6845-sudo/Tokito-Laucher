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
import android.os.PerformanceHintManager
import androidx.annotation.RequiresApi
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.lwjgl.glfw.CallbackBridge
import java.io.File

private const val TAG = "TokitoAdpf"

/**
 * Plag Launcher: ADPF hints (Android Dynamic Performance Framework, Android 12 and newer).
 *
 * It tells the Android scheduler which threads draw the frames of the game and how long a frame should take, and
 * once a second how long the frames really take. With that, the system can raise the CPU speed when the game is
 * below its target and does not have to guess. It is only a hint: the system may ignore it, and on Android 11 and
 * older (or a phone without the feature) nothing happens and the switch says so.
 */
class TokitoAdpf(private val context: Context) {
    private var session: Any? = null
    private var targetNanos = 0L

    /** true while a hint session is open */
    val active: Boolean get() = session != null

    /** Keeps the session while the game runs: once a second it opens it (when the threads exist) and reports the frame time */
    fun launchIn(scope: CoroutineScope, displayHz: () -> Int): Job = scope.launch {
        try {
            while (isActive) {
                delay(1000L)
                if (!AllSettings.perfAdpf.getValue() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    close()
                    continue
                }
                val fps = CallbackBridge.getCurrentFps()
                if (fps <= 0) continue
                val ceiling = TokitoPerf.effectiveCeiling()
                val hz = displayHz().takeIf { it > 0 } ?: 60
                val target = (if (ceiling > 0) minOf(ceiling, hz) else hz).coerceIn(30, 240)
                runCatching { reportApi31(fps, target) }
                    .onFailure {
                        Logger.warning(TAG, "ADPF hint failed, it is turned off for this run", it)
                        close()
                        return@launch
                    }
            }
        } finally {
            close()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun reportApi31(fps: Int, targetFps: Int) {
        val target = 1_000_000_000L / targetFps
        var hint = session as? PerformanceHintManager.Session
        if (hint == null) {
            val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return
            val threads = gameThreads()
            if (threads.isEmpty()) return
            hint = manager.createHintSession(threads, target) ?: return
            session = hint
            targetNanos = target
            Logger.info(TAG, "ADPF session opened with ${threads.size} thread(s), target ${targetFps} FPS")
        } else if (target != targetNanos) {
            hint.updateTargetWorkDuration(target)
            targetNanos = target
        }
        hint.reportActualWorkDuration(1_000_000_000L / fps.coerceAtLeast(1))
    }

    /** The threads of the game that draw: the render thread (and the server thread of the single player world) */
    private fun gameThreads(): IntArray {
        val result = mutableListOf<Int>()
        runCatching {
            File("/proc/self/task").listFiles()?.forEach { dir ->
                val tid = dir.name.toIntOrNull() ?: return@forEach
                val name = runCatching { File(dir, "comm").readText().trim() }.getOrDefault("")
                if (name == "Render thread" || name == "Server thread") result.add(tid)
            }
        }
        return result.toIntArray()
    }

    fun close() {
        val hint = session
        session = null
        targetNanos = 0L
        if (hint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { closeApi31(hint) }
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun closeApi31(hint: Any) {
        (hint as? PerformanceHintManager.Session)?.close()
    }

    companion object {
        /** Android 12 or newer is needed */
        fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }
}
