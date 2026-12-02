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

package com.movtery.zalithlauncher.game.renderer.renderers

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.RendererInterface
import com.movtery.zalithlauncher.context.GlobalContext

/**
 * Plag Launcher: other ways of running Zink (OpenGL on top of Vulkan).
 *
 * Kopper Zink draws straight on the window of the phone. These three use the "OSMesa" path of the launcher (the
 * `vulkan_zink` renderer of the native bridge), each with a different build of Mesa that already ships in the app.
 * They are the "types of Vulkan" of the Rendering mode window: the newest one for speed, the middle one for
 * compatibility and the classic one that has the most tests behind it.
 */
abstract class ZinkOsMesaRenderer : RendererInterface {
    override fun getRendererId(): String = "vulkan_zink"

    override val mesaBased: Boolean = true

    override val needsZinkDriverOverride: Boolean = true

    override fun getMaxMCVersion(): String = "26.3-snapshot-3"

    override fun getDisplayMaxMCVersion(): String = "26.2"

    override fun getRendererEnv(): Lazy<Map<String, String>> = lazy { mapOf("LIBGL_ES" to "3") }

    override fun getDlopenLibrary(): Lazy<List<String>> = lazy { emptyList() }

    protected fun text(resId: Int, fallback: String): String = runCatching {
        GlobalContext.applicationContext.getString(resId)
    }.getOrDefault(fallback)
}

/** Zink with Mesa 23.0: the newest build, the one that tries to be the fastest (experimental) */
object ZinkMesa23Renderer : ZinkOsMesaRenderer() {
    override fun getUniqueIdentifier(): String = "844738e8-fb87-458a-9c4a-40c299d28948"

    override fun getRendererName(): String = text(R.string.renderer_zink_mesa23_name, "Zink Vulkan - Mesa 23")

    override fun getRendererSummary(): String = text(R.string.renderer_zink_mesa23_summary, "Vulkan, newest Mesa")

    override fun getRendererLibrary(): String = "libOSMesa_2300d.so"
}

/** Zink with Mesa 21.2: the middle one, for the phones where the others show glitches */
object ZinkMesa21Renderer : ZinkOsMesaRenderer() {
    override fun getUniqueIdentifier(): String = "3ffab374-adf8-433f-965c-c19e273bf814"

    override fun getRendererName(): String = text(R.string.renderer_zink_mesa21_name, "Zink Vulkan - Mesa 21.2")

    override fun getRendererSummary(): String = text(R.string.renderer_zink_mesa21_summary, "Vulkan, compatibility")

    override fun getRendererLibrary(): String = "libOSMesa_2121.so"
}

/** Zink with the classic OSMesa build of the launcher */
object ZinkClassicRenderer : ZinkOsMesaRenderer() {
    override fun getUniqueIdentifier(): String = "43738ec8-7520-42c8-b751-c79d43cfb4f0"

    override fun getRendererName(): String = text(R.string.renderer_zink_classic_name, "Zink Vulkan - Classic")

    override fun getRendererSummary(): String = text(R.string.renderer_zink_classic_summary, "Vulkan, classic")

    override fun getRendererLibrary(): String = "libOSMesa_8.so"
}
