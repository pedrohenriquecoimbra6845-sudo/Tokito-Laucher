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
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.isTokiAuthAccount
import com.movtery.zalithlauncher.game.account.wardrobe.SkinModelType
import com.movtery.zalithlauncher.game.launch.DisplayRates
import com.movtery.zalithlauncher.game.plugin.driver.DriverPluginManager
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.util.Locale

private const val TAG = "TokitoSystemInfo"

/**
 * Plag Launcher: what the loading screen of the game tells about the phone (model, Android, processor, graphics,
 * memory, storage, screen, battery and root app) and about the game (version, Java, renderer, driver, memory, mods).
 *
 * Everything is read from the system when the loading screen opens; nothing is sent anywhere. The root part only
 * looks for a root manager app or a "su" file: it says what was found, it does not test the root.
 */
object TokitoSystemInfo {
    /** What does not change while the game opens */
    class Phone(
        val model: String,
        val android: String,
        val cpu: String,
        val gpu: String,
        val gpuDriver: String,
        val ramTotal: Long,
        val storageFree: Long,
        val storageTotal: Long,
        val width: Int,
        val height: Int,
        val maxHz: Int,
        val root: String
    )

    /** What changes while the game opens (read again every second) */
    class Live(
        val ramFree: Long,
        val hz: Int,
        val batteryPercent: Int,
        /** In degrees Celsius, or -1f when the phone does not say */
        val batteryTemp: Float,
        val charging: Boolean
    )

    /** What is known about the game before it starts */
    class GameFacts(
        val minecraft: String,
        val ramMb: Int,
        val mods: Int,
        val renderer: String,
        val vulkanDriver: String
    )

    /** Who is playing: the name, the skin file (if the account has one) and the kind of account */
    class Player(
        val name: String,
        val skinPath: String?,
        /** true = slim arms, false = wide arms, null = not known (the skin decides) */
        val slimHint: Boolean?,
        val kindRes: Int
    )

    private val ROOT_APPS = listOf(
        "com.topjohnwu.magisk" to "Magisk",
        "io.github.vvb2060.magisk" to "Magisk",
        "io.github.huskydg.magisk" to "Magisk Delta",
        "me.weishu.kernelsu" to "KernelSU",
        "com.rifsxd.ksunext" to "KernelSU Next",
        "com.sukisu.ultra" to "SukiSU Ultra",
        "me.bmax.apatch" to "APatch",
        "eu.chainfire.supersu" to "SuperSU",
        "com.koushikdutta.superuser" to "Superuser",
        "com.noshufou.android.su" to "Superuser",
        "com.thirdparty.superuser" to "Superuser",
        "com.kingroot.kinguser" to "KingRoot"
    )

    private val SU_PATHS = listOf(
        "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/sbin/su", "/vendor/bin/su",
        "/su/bin/su", "/system/su", "/data/local/xbin/su", "/data/local/bin/su"
    )

    // ------------------------------------------------------------------ the player and the game

    fun player(account: Account): Player {
        val skin = runCatching { account.getSkinFile().takeIf { it.isFile } }.getOrNull()
        val slim = when (account.skinModelType) {
            SkinModelType.ALEX -> true
            SkinModelType.STEVE -> false
            else -> null
        }
        val kind = when {
            account.isMicrosoftAccount() -> R.string.boot_acc_microsoft
            account.isTokiAuthAccount() -> R.string.boot_acc_tokiauth
            account.isLocalAccount() -> R.string.boot_acc_offline
            else -> R.string.boot_acc_other
        }
        return Player(account.username, skin?.absolutePath, slim, kind)
    }

    fun game(version: Version): GameFacts {
        val minecraft = runCatching {
            version.getVersionInfo()?.let { info ->
                listOfNotNull(info.minecraftVersion, info.primaryLoader?.loader?.displayName).joinToString(" · ")
            }
        }.getOrNull().orEmpty()
        val ram = runCatching { version.getRamAllocation() }.getOrDefault(0)
        val mods = runCatching {
            File(version.getGameDir(), "mods").listFiles()
                ?.count { it.isFile && it.name.endsWith(".jar", ignoreCase = true) } ?: 0
        }.getOrDefault(0)
        val renderer = runCatching {
            val id = version.getRenderer()
            Renderers.getRenderers().firstOrNull { it.getUniqueIdentifier() == id }?.getRendererName()
        }.getOrNull().orEmpty()
        val driver = runCatching { DriverPluginManager.getDriver(version.getDriver()).name }.getOrNull().orEmpty()
        return GameFacts(minecraft, ram, mods, renderer, driver)
    }

    // ------------------------------------------------------------------ the phone

    /** Blocking (it reads files): call it out of the main thread */
    fun phone(context: Context): Phone {
        val memory = ActivityManager.MemoryInfo()
        runCatching { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory) }
        var storageFree = 0L
        var storageTotal = 0L
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            storageFree = stat.availableBytes
            storageTotal = stat.totalBytes
        }
        val display = defaultDisplay(context)
        val mode = runCatching { display?.mode }.getOrNull()
        val sideA = mode?.physicalWidth ?: 0
        val sideB = mode?.physicalHeight ?: 0
        val maxHz = runCatching { display?.let { DisplayRates.maxHz(it) } }.getOrNull() ?: 0
        return Phone(
            model = modelName(),
            android = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            cpu = cpuText(context),
            gpu = AllSettings.deviceGpuName.getValue().ifBlank { "—" },
            gpuDriver = AllSettings.deviceGlVersion.getValue().ifBlank { "—" },
            ramTotal = memory.totalMem,
            storageFree = storageFree,
            storageTotal = storageTotal,
            width = maxOf(sideA, sideB),
            height = minOf(sideA, sideB),
            maxHz = maxHz,
            root = rootText(context)
        )
    }

    /** Cheap: it only asks the system for the numbers that move */
    fun live(context: Context): Live {
        val memory = ActivityManager.MemoryInfo()
        runCatching { context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory) }
        val hz = runCatching { defaultDisplay(context)?.mode?.refreshRate?.let { Math.round(it) } }.getOrNull() ?: 0
        val battery = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return Live(
            ramFree = memory.availMem,
            hz = hz,
            batteryPercent = percent,
            batteryTemp = if (tenths == Int.MIN_VALUE) -1f else tenths / 10f,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        )
    }

    private fun defaultDisplay(context: Context): Display? =
        context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)

    private fun modelName(): String {
        val maker = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val text = when {
            model.isEmpty() -> maker
            maker.isEmpty() || model.startsWith(maker, ignoreCase = true) -> model
            else -> "$maker $model"
        }
        return text.replaceFirstChar { it.uppercase() }.ifBlank { "—" }
    }

    private fun cpuText(context: Context): String {
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
                .filter { it.isNotBlank() && !it.equals(Build.UNKNOWN, ignoreCase = true) }
                .joinToString(" ")
        } else {
            ""
        }
        val name = soc.ifBlank { Build.HARDWARE.orEmpty() }.ifBlank { Build.BOARD.orEmpty() }
        val parts = mutableListOf<String>()
        if (name.isNotBlank()) parts += name
        val cores = Runtime.getRuntime().availableProcessors()
        parts += context.getString(R.string.boot_value_cores, cores)
        val ghz = maxCpuGhz(cores)
        if (ghz > 0f) parts += String.format(Locale.getDefault(), "%.2f GHz", ghz)
        return parts.joinToString(" · ")
    }

    /** The fastest core, read from the files of the kernel (0 when the phone does not let the app read them) */
    private fun maxCpuGhz(cores: Int): Float {
        var best = 0L
        for (index in 0 until cores.coerceAtMost(16)) {
            val khz = runCatching {
                File("/sys/devices/system/cpu/cpu$index/cpufreq/cpuinfo_max_freq").readText().trim().toLong()
            }.getOrDefault(0L)
            if (khz > best) best = khz
        }
        return best / 1_000_000f
    }

    @Suppress("DEPRECATION")
    private fun rootText(context: Context): String {
        val manager = context.packageManager
        for ((packageName, label) in ROOT_APPS) {
            val found = try {
                manager.getPackageInfo(packageName, 0)
                true
            } catch (e: Exception) {
                false
            }
            if (found) return context.getString(R.string.boot_root_found, label)
        }
        if (SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            return context.getString(R.string.boot_root_su)
        }
        return context.getString(R.string.boot_root_none)
    }

    /** "11.2 GB" or "800 MB" */
    fun bytes(value: Long): String {
        if (value <= 0L) return "—"
        val gigabytes = value / 1_073_741_824.0
        return if (gigabytes >= 1.0) {
            String.format(Locale.getDefault(), "%.1f GB", gigabytes)
        } else {
            String.format(Locale.getDefault(), "%d MB", value / 1_048_576L)
        }
    }

    // ------------------------------------------------------------------ the graphics driver

    @Volatile
    private var gpuAsked = false

    /**
     * The launcher process asks the graphics driver of the phone for the name of the GPU, once every time it opens,
     * and keeps the answer in the settings. The game process only reads it: it does not open a graphics context of
     * its own while the game starts. Blocking: call it out of the main thread.
     */
    fun cacheGpu() {
        if (gpuAsked) return
        gpuAsked = true
        var found: Pair<String, String>? = null
        try {
            found = queryGpu()
        } catch (e: Throwable) {
            Logger.error(TAG, "Could not ask the graphics driver", e)
        }
        val answer = found ?: return
        AllSettings.deviceGpuName.save(answer.first)
        AllSettings.deviceGlVersion.save(answer.second)
        Logger.info(TAG, "GPU of the phone: ${answer.first} (${answer.second})")
    }

    private fun queryGpu(): Pair<String, String>? {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == null || display == EGL14.EGL_NO_DISPLAY) return null
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return null
        var context: EGLContext = EGL14.EGL_NO_CONTEXT
        var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        try {
            val configAttributes = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, configAttributes, 0, configs, 0, 1, count, 0) || count[0] <= 0) return null
            val config = configs[0] ?: return null
            context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )
            if (context == EGL14.EGL_NO_CONTEXT) return null
            surface = EGL14.eglCreatePbufferSurface(
                display, config,
                intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0
            )
            if (surface == EGL14.EGL_NO_SURFACE) return null
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) return null
            val renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty().trim()
            val glVersion = GLES20.glGetString(GLES20.GL_VERSION).orEmpty().substringBefore(" (").trim()
            if (renderer.isEmpty()) return null
            return renderer to glVersion
        } finally {
            //the display is shared with the rest of the app: it is never terminated, only what was made here goes away
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        }
    }
}
