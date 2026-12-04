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

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.game.version.installed.VersionInfo
import com.movtery.zalithlauncher.game.version.mod.DISABLED_MOD_SUFFIX
import com.movtery.zalithlauncher.path.DOWNLOAD_OKHTTP_CLIENT
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

private const val TAG = "TokitoModrinth"

/** What the player can get inside the game, and the folder of the game where each kind goes */
enum class ModrinthKind(
    val projectType: String,
    val folder: String,
    val extensions: Set<String>,
    @StringRes val labelRes: Int,
    val needsLoader: Boolean
) {
    MOD("mod", "mods", setOf("jar"), R.string.mods_kind_mods, true),
    RESOURCE_PACK("resourcepack", "resourcepacks", setOf("zip"), R.string.mods_kind_textures, false),
    SHADER("shader", "shaderpacks", setOf("zip"), R.string.mods_kind_shaders, false)
}

data class ModrinthHit(
    val id: String,
    val title: String,
    val author: String,
    val description: String,
    val iconUrl: String?,
    val downloads: Long
)

/** A file in the folder of the game. A mod that is turned off ends with ".disabled" (the same rule of the launcher). */
data class InstalledItem(val file: File, val enabled: Boolean, val title: String)

/** A text for the player: the id of a string and its arguments */
class ModsMessage(@StringRes val res: Int, vararg val args: Any)

private class ModrinthException(val msg: ModsMessage) : Exception()

private class Plan(val projectId: String, val title: String, val file: PlanFile, val deps: List<String>)

private class PlanFile(val url: String, val name: String, val sha512: String?, val sha1: String?)

private class LedgerEntry(val title: String, val file: String)

/**
 * Plag Launcher: mods, textures and shaders from Modrinth, inside the game menu.
 *
 * What it does, and the limits that keep it safe:
 * - Only the API of Modrinth is asked, and a file is only downloaded from `cdn.modrinth.com` over https.
 * - The newest **release** that fits the version of the game (and its loader) is chosen; when there is no release,
 *   the newest beta or alpha is used.
 * - The required dependencies are downloaded too (up to three levels). A dependency that is already in the folder is kept.
 * - The file is checked with the SHA hash that Modrinth gives (SHA-512, or SHA-1). A different hash deletes the file.
 * - It never replaces a file and never deletes one. A mod that already has another version in the folder is not
 *   installed (two copies of the same mod make the game crash).
 * - What was installed is written in `plag_installed.json` in the folder of the game, to show "Installed" and to
 *   know the real name of the mod.
 *
 * The downloads keep going when the player changes the tab of the menu.
 */
object TokitoModrinth {
    private const val API = "https://api.modrinth.com/v2"
    private const val CDN = "https://cdn.modrinth.com/"
    private const val MAX_JSON_CHARS = 3 * 1024 * 1024
    private const val MAX_FILE_BYTES = 256L * 1024L * 1024L
    private const val MAX_DEPTH = 3
    private const val LEDGER = "plag_installed.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The project that is being installed now (null = none) */
    var busyId by mutableStateOf<String?>(null)
        private set

    /** What the status line of the page says (the install progress, the result or the error) */
    var message by mutableStateOf<ModsMessage?>(null)

    /** Goes up every time an install ends, so the lists of the page read the folder again */
    var doneCount by mutableIntStateOf(0)
        private set

    /** The words that Modrinth uses for the loader of the version (empty = the version has no loader that can load mods) */
    fun loadersOf(info: VersionInfo?): List<String> {
        val loader = info?.primaryLoader?.loader ?: return emptyList()
        return when (loader) {
            ModLoader.FORGE -> listOf("forge")
            ModLoader.NEOFORGE -> listOf("neoforge")
            ModLoader.FABRIC, ModLoader.LEGACY_FABRIC, ModLoader.BABRIC -> listOf("fabric")
            ModLoader.QUILT -> listOf("quilt", "fabric")
            else -> emptyList()
        }
    }

    // ------------------------------------------------------------------------------------------------------ search

    /** Looks for projects. An empty [query] lists the most downloaded ones. Throws when Modrinth cannot be reached. */
    suspend fun search(
        kind: ModrinthKind,
        query: String,
        gameVersion: String,
        loaders: List<String>
    ): List<ModrinthHit> = withContext(Dispatchers.IO) {
        val facets = JSONArray().apply {
            put(JSONArray().put("project_type:${kind.projectType}"))
            if (gameVersion.isNotBlank()) put(JSONArray().put("versions:$gameVersion"))
            if (kind.needsLoader && loaders.isNotEmpty()) {
                put(JSONArray().apply { loaders.forEach { put("categories:$it") } })
            }
            //a mod that only works on a server is of no use here
            if (kind == ModrinthKind.MOD) put(JSONArray().put("client_side:required").put("client_side:optional"))
        }
        val index = if (query.isBlank()) "downloads" else "relevance"
        val url = buildString {
            append(API).append("/search?limit=20&index=").append(index)
            append("&facets=").append(enc(facets.toString()))
            if (query.isNotBlank()) append("&query=").append(enc(query.trim().take(80)))
        }
        val hits = JSONObject(get(url)).optJSONArray("hits") ?: return@withContext emptyList()
        val list = ArrayList<ModrinthHit>(hits.length())
        for (i in 0 until hits.length()) {
            val hit = hits.optJSONObject(i) ?: continue
            val id = hit.optString("project_id")
            val title = hit.optString("title")
            if (id.isBlank() || title.isBlank()) continue
            list += ModrinthHit(
                id = id,
                title = title,
                author = hit.optString("author"),
                description = hit.optString("description"),
                iconUrl = hit.optString("icon_url").takeIf { it.startsWith("https://") },
                downloads = hit.optLong("downloads", 0L)
            )
        }
        list
    }

    // ----------------------------------------------------------------------------------------------------- install

    /**
     * Installs a project in the background. The result goes to [message]; [busyId] tells which one is running.
     * Does nothing when another install is running.
     */
    fun startInstall(
        hit: ModrinthHit,
        kind: ModrinthKind,
        gameVersion: String,
        loaders: List<String>,
        gameDir: File
    ) {
        if (busyId != null) return
        busyId = hit.id
        message = ModsMessage(R.string.mods_installing, hit.title)
        scope.launch {
            var done: ModsMessage
            var askRestart = false
            try {
                install(hit, kind, gameVersion, loaders, gameDir)
                done = ModsMessage(
                    if (kind == ModrinthKind.MOD) R.string.mods_done_restart else R.string.mods_done,
                    hit.title
                )
                askRestart = kind == ModrinthKind.MOD
            } catch (e: CancellationException) {
                throw e
            } catch (e: ModrinthException) {
                done = e.msg
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not install ${hit.title}", e)
                done = ModsMessage(R.string.mods_err_network)
            }
            withContext(Dispatchers.Main) {
                message = done
                busyId = null
                doneCount += 1
                if (askRestart) TokitoRestart.ask(TokitoRestart.Reason.MOD, hit.title)
            }
        }
    }

    private suspend fun install(
        hit: ModrinthHit,
        kind: ModrinthKind,
        gameVersion: String,
        loaders: List<String>,
        gameDir: File
    ) {
        val folder = File(gameDir, kind.folder)
        if (!folder.exists() && !folder.mkdirs()) throw ModrinthException(ModsMessage(R.string.mods_err_write))

        val plans = LinkedHashMap<String, Plan>()
        val visiting = HashSet<String>()

        //the dependencies go in the map before the project that needs them
        fun collect(id: String, depth: Int) {
            if (id in plans || !visiting.add(id)) return
            val plan = resolve(id, hit.title.takeIf { id == hit.id }, kind, gameVersion, loaders)
            if (kind == ModrinthKind.MOD && depth < MAX_DEPTH) {
                plan.deps.forEach { dep ->
                    if (!inLedger(folder, dep)) collect(dep, depth + 1)
                }
            }
            plans[id] = plan
        }
        collect(hit.id, 0)

        //a mod that already has another version in the folder is not installed (two copies make the game crash)
        val main = plans.getValue(hit.id)
        if (kind == ModrinthKind.MOD && family(folder, main.file.name) != null) {
            throw ModrinthException(ModsMessage(R.string.mods_err_already, hit.title))
        }

        val ledger = readLedger(gameDir)
        for (plan in plans.values) {
            coroutineContext.ensureActive()
            if (plan.projectId != hit.id) {
                //a dependency that is already in the folder (same file or another version of the same mod) is kept
                if (family(folder, plan.file.name) != null || File(folder, plan.file.name).exists()) continue
            }
            withContext(Dispatchers.Main) {
                message = ModsMessage(
                    if (plan.projectId == hit.id) R.string.mods_installing else R.string.mods_installing_dep,
                    plan.title
                )
            }
            val saved = download(plan.file, folder)
            ledger[kind.projectType + ":" + plan.projectId] = LedgerEntry(plan.title, saved.name)
        }
        writeLedger(gameDir, ledger)
    }

    /** The newest release of the project that fits (the newest beta or alpha when there is no release) */
    private fun resolve(
        projectId: String,
        knownTitle: String?,
        kind: ModrinthKind,
        gameVersion: String,
        loaders: List<String>
    ): Plan {
        val url = buildString {
            append(API).append("/project/").append(enc(projectId)).append("/version?")
            if (gameVersion.isNotBlank()) append("game_versions=").append(enc(JSONArray().put(gameVersion).toString())).append('&')
            if (kind.needsLoader && loaders.isNotEmpty()) append("loaders=").append(enc(JSONArray(loaders).toString()))
        }
        val array = JSONArray(get(url))
        var best: JSONObject? = null
        for (i in 0 until array.length()) {
            val version = array.optJSONObject(i) ?: continue
            if (best == null) best = version
            if (version.optString("version_type") == "release") {
                best = version
                break
            }
        }
        val version = best ?: throw ModrinthException(
            ModsMessage(R.string.mods_err_no_version, knownTitle ?: projectId, gameVersion.ifBlank { "?" })
        )

        val files = version.optJSONArray("files") ?: throw ModrinthException(ModsMessage(R.string.mods_err_no_version, knownTitle ?: projectId, gameVersion))
        var chosen: JSONObject? = null
        for (i in 0 until files.length()) {
            val file = files.optJSONObject(i) ?: continue
            if (file.optBoolean("primary", false)) {
                chosen = file
                break
            }
            if (chosen == null) chosen = file
        }
        val file = chosen ?: throw ModrinthException(ModsMessage(R.string.mods_err_no_version, knownTitle ?: projectId, gameVersion))

        val url2 = file.optString("url")
        if (!url2.startsWith(CDN)) throw ModrinthException(ModsMessage(R.string.mods_err_host))
        //only the name of the file is used, never a path that came from the internet
        val name = File(file.optString("filename")).name
        val extension = name.substringAfterLast('.', "").lowercase()
        if (name.isBlank() || name.startsWith(".") || name.contains("..") || extension !in kind.extensions) {
            throw ModrinthException(ModsMessage(R.string.mods_err_write))
        }
        val hashes = file.optJSONObject("hashes")
        val planFile = PlanFile(
            url = url2,
            name = name,
            sha512 = hashes?.optString("sha512")?.takeIf { it.isNotBlank() },
            sha1 = hashes?.optString("sha1")?.takeIf { it.isNotBlank() }
        )

        val deps = ArrayList<String>()
        val dependencies = version.optJSONArray("dependencies")
        if (dependencies != null) {
            for (i in 0 until dependencies.length()) {
                val dep = dependencies.optJSONObject(i) ?: continue
                if (dep.optString("dependency_type") != "required") continue
                val id = dep.optString("project_id")
                if (id.isNotBlank() && id != "null") deps += id
            }
        }
        val title = knownTitle ?: name.removeSuffix(".$extension")
        return Plan(projectId, title, planFile, deps)
    }

    /** Downloads the file to a ".part" and renames it when the hash matches. Returns the file in the folder. */
    private suspend fun download(file: PlanFile, folder: File): File {
        val target = File(folder, file.name)
        if (target.exists()) return target
        val temp = File(folder, file.name + ".part")
        try {
            val request = createRequestBuilder(file.url).build()
            DOWNLOAD_OKHTTP_CLIENT.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ModrinthException(ModsMessage(R.string.mods_err_network))
                val body = response.body ?: throw ModrinthException(ModsMessage(R.string.mods_err_network))
                val digest = MessageDigest.getInstance(if (file.sha512 != null) "SHA-512" else "SHA-1")
                var total = 0L
                body.byteStream().use { input ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_FILE_BYTES) throw ModrinthException(ModsMessage(R.string.mods_err_size))
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                        }
                    }
                }
                val expected = file.sha512 ?: file.sha1
                val got = digest.digest().joinToString("") { "%02x".format(it) }
                if (expected != null && !got.equals(expected, ignoreCase = true)) {
                    throw ModrinthException(ModsMessage(R.string.mods_err_hash))
                }
            }
            if (!temp.renameTo(target)) throw ModrinthException(ModsMessage(R.string.mods_err_write))
            return target
        } finally {
            //a half file (error, cancel) never stays in the folder of the game
            if (temp.exists()) temp.delete()
        }
    }

    // ------------------------------------------------------------------------------------------------ the folder

    /** The files of the folder of this kind (what the game would load, plus the mods that are turned off) */
    fun installed(gameDir: File, kind: ModrinthKind): List<InstalledItem> {
        val files = File(gameDir, kind.folder).listFiles() ?: return emptyList()
        val titles = readLedger(gameDir)
            .filterKeys { it.startsWith(kind.projectType + ":") }
            .values
            .associate { it.file to it.title }
        return files
            .filter { it.isFile }
            .mapNotNull { file ->
                val enabled = !file.name.endsWith(DISABLED_MOD_SUFFIX, ignoreCase = true)
                val base = if (enabled) file.name else file.name.dropLast(DISABLED_MOD_SUFFIX.length)
                if (base.substringAfterLast('.', "").lowercase() !in kind.extensions) return@mapNotNull null
                InstalledItem(file, enabled, titles[base] ?: base.substringBeforeLast('.'))
            }
            .sortedBy { it.title.lowercase() }
    }

    /** The projects of this kind that this feature installed and that are still in the folder */
    fun installedIds(gameDir: File, kind: ModrinthKind): Set<String> {
        val folder = File(gameDir, kind.folder)
        return readLedger(gameDir)
            .filterKeys { it.startsWith(kind.projectType + ":") }
            .filterValues { File(folder, it.file).exists() || File(folder, it.file + DISABLED_MOD_SUFFIX).exists() }
            .keys
            .map { it.substringAfter(':') }
            .toSet()
    }

    /** Turns a mod on or off by renaming the file (".disabled"). Returns false when the file could not be renamed. */
    fun setEnabled(item: InstalledItem, enabled: Boolean): Boolean {
        if (item.enabled == enabled) return true
        val path = item.file.absolutePath
        val target = if (enabled) File(path.dropLast(DISABLED_MOD_SUFFIX.length)) else File(path + DISABLED_MOD_SUFFIX)
        if (target.exists()) return false
        return item.file.renameTo(target)
    }

    // ------------------------------------------------------------------------------------------------- helpers

    /**
     * Another file of the folder that looks like the same mod ("fabric-api-0.100.jar" and "fabric-api-0.102.jar"
     * share the part before the version). Null when there is none.
     */
    private fun family(folder: File, fileName: String): File? {
        val mine = familyKey(fileName) ?: return null
        val files = folder.listFiles() ?: return null
        return files.firstOrNull { other ->
            other.isFile && familyKey(other.name) == mine
        }
    }

    /** A dependency is listed by its project id only, so the ledger is the way to know that it is already in the folder */
    private fun inLedger(folder: File, projectId: String): Boolean {
        val gameDir = folder.parentFile ?: return false
        val entry = readLedger(gameDir)[ModrinthKind.MOD.projectType + ":" + projectId] ?: return false
        return File(folder, entry.file).exists() || File(folder, entry.file + DISABLED_MOD_SUFFIX).exists()
    }

    private fun familyKey(fileName: String): String? {
        var stem = fileName.lowercase().removeSuffix(DISABLED_MOD_SUFFIX)
        val extension = stem.substringAfterLast('.', "")
        if (extension != "jar" && extension != "zip") return null
        stem = stem.dropLast(extension.length + 1)
        val match = Regex("""^(.*?)[-_+ ]v?\d""").find(stem)
        val key = (match?.groupValues?.get(1) ?: stem).filter { it.isLetterOrDigit() }
        return key.takeIf { it.length >= 3 }
    }

    private fun enc(text: String): String = URLEncoder.encode(text, "UTF-8")

    private fun get(url: String): String {
        val request = createRequestBuilder(url).build()
        DOWNLOAD_OKHTTP_CLIENT.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ModrinthException(ModsMessage(R.string.mods_err_network))
            val text = response.body?.string() ?: throw ModrinthException(ModsMessage(R.string.mods_err_network))
            if (text.length > MAX_JSON_CHARS) throw ModrinthException(ModsMessage(R.string.mods_err_network))
            return text
        }
    }

    private fun readLedger(gameDir: File): MutableMap<String, LedgerEntry> {
        val map = LinkedHashMap<String, LedgerEntry>()
        val file = File(gameDir, LEDGER)
        if (!file.exists()) return map
        runCatching {
            val root = JSONObject(file.readText())
            root.keys().forEach { key ->
                val item = root.optJSONObject(key) ?: return@forEach
                val name = item.optString("file")
                if (name.isNotBlank()) map[key] = LedgerEntry(item.optString("title", name), name)
            }
        }.onFailure { Logger.warning(TAG, "Could not read the list of installed files", it) }
        return map
    }

    private fun writeLedger(gameDir: File, map: Map<String, LedgerEntry>) {
        runCatching {
            val root = JSONObject()
            map.forEach { (key, entry) ->
                root.put(key, JSONObject().put("title", entry.title).put("file", entry.file))
            }
            File(gameDir, LEDGER).writeText(root.toString())
        }.onFailure { Logger.warning(TAG, "Could not write the list of installed files", it) }
    }
}
