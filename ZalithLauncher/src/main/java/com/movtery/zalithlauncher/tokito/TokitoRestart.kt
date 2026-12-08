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

package com.movtery.zalithlauncher.tokito

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jakewharton.processphoenix.ProcessPhoenix
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File

private const val TAG = "TokitoRestart"

/**
 * Tokito Launcher: opens the game again (for example after a mod was installed from the game menu).
 *
 * 1. [ask] shows the question (the game menu, the mods page and the performance tab call it); the screen that draws
 *    it is `TokitoRestartOverlay`, and the player can say "not now".
 * 2. [confirm] creates a flag file. The Java side of the game (the GLFW of the launcher, both LWJGL versions) looks for
 *    the file, marks the window as "should close" and Minecraft closes the same way as when the window is closed:
 *    the world is saved.
 * 3. When the game process says that it ended, [restartNow] opens the game again with the same version and account.
 *    If Minecraft does not close by itself, the player can force it ([restartNow] from the screen).
 *
 * Only the game process (`:game`) uses this object.
 */
object TokitoRestart {
    /** Where the question comes from */
    enum class Reason { MENU, MOD }

    private const val FLAG_NAME = "tokito_close.flag"

    /** The question that is on the screen (null = no question) */
    var asking by mutableStateOf<Reason?>(null)
        private set

    /** What was installed (the mod), to show it in the question */
    var askingName by mutableStateOf("")
        private set

    /** The game was asked to close, to open again */
    var closing by mutableStateOf(false)
        private set

    /** When the game was asked to close (elapsedRealtime) */
    var closingSinceMs by mutableLongStateOf(0L)
        private set

    /** The file that the Java side of the game looks for (the path goes to the game in TOKITO_CLOSE_FLAG) */
    fun flagFile(): File = File(PathManager.DIR_CACHE, FLAG_NAME)

    fun clearFlag() {
        runCatching { flagFile().delete() }
    }

    fun ask(reason: Reason, name: String = "") {
        if (closing) return
        askingName = name
        asking = reason
    }

    fun cancelAsk() {
        asking = null
    }

    /** The player said yes: the game is asked to close */
    fun confirm() {
        asking = null
        if (closing) return
        closing = true
        closingSinceMs = SystemClock.elapsedRealtime()
        runCatching {
            val flag = flagFile()
            flag.parentFile?.mkdirs()
            flag.writeText("close")
        }.onFailure { Logger.warning(TAG, "Could not create the close flag", it) }
    }

    /** Seconds since the game was asked to close */
    fun closingSeconds(): Int =
        ((SystemClock.elapsedRealtime() - closingSinceMs) / 1000L).toInt().coerceAtLeast(0)

    /**
     * The game process ends here and a new one starts with the same intent (same version, same account).
     * The loading screen counts the time again from now.
     */
    fun restartNow(activity: Activity) {
        clearFlag()
        val next = Intent(activity.intent).apply {
            putExtra(TokitoBoot.INTENT_PRESS_MS, System.currentTimeMillis())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        Logger.info(TAG, "Opening the game again")
        ProcessPhoenix.triggerRebirth(activity, next)
    }
}
