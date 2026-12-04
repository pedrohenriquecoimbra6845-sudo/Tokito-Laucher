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

import androidx.compose.runtime.mutableStateOf
import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.path.createOkHttpClientBuilder
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "LiveAccounts"

/** What the platform said about the sign-in the last time the launcher asked */
enum class LiveAccountStatus {
    /** The platform confirmed the account */
    OK,

    /** The platform refused the saved sign-in: the player has to sign in again */
    EXPIRED,

    /** Nobody can confirm it (TikTok has no way to do that for other apps): it is only the name that the player typed */
    UNVERIFIED
}

/**
 * An account that the player linked to be allowed to turn the Live mode on.
 * The tokens are the keys that the platform gave to the launcher; they stay in a private file of the launcher that
 * Android does not copy to the cloud backup, and they are never written to the log.
 */
data class LiveAccount(
    val platform: StreamPlatform,
    val name: String,
    /** The id of the channel (Twitch user id, YouTube channel id). Empty for TikTok */
    val channelId: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val status: LiveAccountStatus
)

/** The code that the player types on the page of the platform to allow the launcher */
data class LiveDeviceCode(
    val platform: StreamPlatform,
    val deviceCode: String,
    val userCode: String,
    /** The page where the player allows it (it opens in the browser of the phone, never inside the launcher) */
    val verifyUrl: String,
    val intervalSec: Int,
    val expiresAtMs: Long
)

/** The answer of the platform while the launcher waits for the player to allow it */
sealed interface LiveDevicePoll {
    data object Pending : LiveDevicePoll
    data object SlowDown : LiveDevicePoll

    /** The player allowed it: the account is already saved */
    data class Done(val account: LiveAccount) : LiveDevicePoll
    data object Denied : LiveDevicePoll
    data object Expired : LiveDevicePoll

    /** The Google account works, but it has no YouTube channel */
    data object NoChannel : LiveDevicePoll
    data object Failed : LiveDevicePoll
}

/**
 * Plag Launcher: the accounts that allow the Live mode (Twitch, YouTube and TikTok).
 *
 * - Twitch and YouTube use the real sign-in of the platform that is made for phones and TVs ("device code": the
 *   launcher shows a short code, the player types it on the page of the platform and allows it). The launcher never
 *   sees the password. It asks only to read the name of the channel and whether the live is on, and it never posts.
 *   The platforms ask for an app of the player (free): the Client ID goes in the launcher, see [saveTwitchClient]
 *   and [saveGoogleClient].
 * - TikTok has no sign-in for other apps (and no way to know if a live is on), so the launcher only keeps the
 *   @name that the player types, and says so. The sign-in itself is made inside the TikTok app.
 *
 * With an account linked, the launcher also notices by itself that the live is on ([isLive]) and lightens its work.
 */
object LiveAccounts {
    private const val FILE = "tokito_live_accounts.json"
    private const val TWITCH_DEVICE = "https://id.twitch.tv/oauth2/device"
    private const val TWITCH_TOKEN = "https://id.twitch.tv/oauth2/token"
    private const val TWITCH_REVOKE = "https://id.twitch.tv/oauth2/revoke"
    private const val TWITCH_API = "https://api.twitch.tv/helix/"
    private const val TWITCH_SCOPE = "user:read:broadcast"
    private const val GOOGLE_DEVICE = "https://oauth2.googleapis.com/device/code"
    private const val GOOGLE_TOKEN = "https://oauth2.googleapis.com/token"
    private const val GOOGLE_REVOKE = "https://oauth2.googleapis.com/revoke"
    private const val YOUTUBE_API = "https://www.googleapis.com/youtube/v3/"
    private const val YOUTUBE_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
    private const val DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code"
    private const val EXPIRY_MARGIN_MS = 90_000L

    private val TIKTOK_NAME = Regex("^[A-Za-z0-9._]{2,24}$")
    private val TWITCH_CLIENT = Regex("^[a-z0-9]{20,40}$")
    private const val GOOGLE_CLIENT_SUFFIX = ".apps.googleusercontent.com"

    private val http by lazy { createOkHttpClientBuilder { it.callTimeout(20, TimeUnit.SECONDS) }.build() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    /** Everything that is saved: the Client IDs typed by the player and the linked accounts */
    private data class Store(
        val twitchClientId: String = "",
        val googleClientId: String = "",
        val googleClientSecret: String = "",
        val accounts: List<LiveAccount> = emptyList()
    )

    private val state = mutableStateOf(Store())
    private var loaded = false

    // ------------------------------------------------------------------------------------------------------- storage

    /** The private file. It is in the "no backup" folder, so Android never copies the tokens to the cloud */
    private fun file(): File? = try {
        File(GlobalContext.noBackupFilesDir, FILE)
    } catch (_: Throwable) {
        null //the app is still starting
    }

    private fun current(): Store {
        if (!loaded) reload()
        return state.value
    }

    /** Reads the file again (the game runs in another process, which may have renewed a token) */
    fun reload() {
        val file = file() ?: return
        synchronized(lock) {
            state.value = try {
                if (file.isFile) parse(file.readText()) else Store()
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not read the saved accounts", e)
                Store()
            }
            loaded = true
        }
    }

    private fun update(change: (Store) -> Store) {
        synchronized(lock) {
            if (!loaded) reload()
            val next = change(state.value)
            state.value = next
            val file = file() ?: return
            try {
                val temp = File(file.parentFile, "$FILE.tmp")
                temp.writeText(serialize(next))
                if (!temp.renameTo(file)) {
                    file.writeText(serialize(next))
                    temp.delete()
                }
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not save the accounts", e)
            }
        }
    }

    private fun serialize(store: Store): String = JSONObject()
        .put("twitchClientId", store.twitchClientId)
        .put("googleClientId", store.googleClientId)
        .put("googleClientSecret", store.googleClientSecret)
        .put("accounts", JSONArray().also { list ->
            store.accounts.forEach { account ->
                list.put(
                    JSONObject()
                        .put("platform", account.platform.name)
                        .put("name", account.name)
                        .put("channelId", account.channelId)
                        .put("accessToken", account.accessToken)
                        .put("refreshToken", account.refreshToken)
                        .put("expiresAtMs", account.expiresAtMs)
                        .put("status", account.status.name)
                )
            }
        })
        .toString()

    private fun parse(text: String): Store {
        val json = JSONObject(text)
        val list = json.optJSONArray("accounts") ?: JSONArray()
        val accounts = (0 until list.length()).mapNotNull { index ->
            val item = list.optJSONObject(index) ?: return@mapNotNull null
            val platform = StreamPlatform.entries.firstOrNull { it.name == item.optString("platform") }
                ?: return@mapNotNull null
            val status = LiveAccountStatus.entries.firstOrNull { it.name == item.optString("status") }
                ?: LiveAccountStatus.EXPIRED
            LiveAccount(
                platform = platform,
                name = item.optString("name"),
                channelId = item.optString("channelId"),
                accessToken = item.optString("accessToken"),
                refreshToken = item.optString("refreshToken"),
                expiresAtMs = item.optLong("expiresAtMs"),
                status = status
            )
        }
        return Store(
            twitchClientId = json.optString("twitchClientId"),
            googleClientId = json.optString("googleClientId"),
            googleClientSecret = json.optString("googleClientSecret"),
            accounts = accounts
        )
    }

    // ----------------------------------------------------------------------------------------------------- the state

    /** The linked accounts (reading this inside a composable makes it update when an account changes) */
    fun accounts(): List<LiveAccount> = current().accounts

    fun account(platform: StreamPlatform): LiveAccount? = current().accounts.firstOrNull { it.platform == platform }

    /** The player may turn the Live mode on: at least one account is linked and was not refused by its platform */
    fun canGoLive(): Boolean = current().accounts.any { it.status != LiveAccountStatus.EXPIRED }

    /** There is an account that the launcher can ask whether the live is on (TikTok cannot be asked) */
    fun canWatchLive(): Boolean =
        current().accounts.any { it.platform != StreamPlatform.TIKTOK && it.status == LiveAccountStatus.OK }

    private fun replace(account: LiveAccount) = update { store ->
        store.copy(accounts = store.accounts.filterNot { it.platform == account.platform } + account)
    }

    // --------------------------------------------------------------------------------------- the apps of the player

    fun twitchClientId(): String = current().twitchClientId
    fun googleClientId(): String = current().googleClientId
    fun googleClientSecret(): String = current().googleClientSecret

    /** The player already typed what the platform asks for (TikTok asks for nothing) */
    fun hasClient(platform: StreamPlatform): Boolean = when (platform) {
        StreamPlatform.TWITCH -> current().twitchClientId.isNotBlank()
        StreamPlatform.YOUTUBE -> current().googleClientId.isNotBlank() && current().googleClientSecret.isNotBlank()
        StreamPlatform.TIKTOK -> true
    }

    fun isValidTwitchClient(id: String): Boolean = TWITCH_CLIENT.matches(id.trim().lowercase())

    fun isValidGoogleClient(id: String, secret: String): Boolean =
        id.trim().endsWith(GOOGLE_CLIENT_SUFFIX) && id.trim().length > GOOGLE_CLIENT_SUFFIX.length && secret.trim().length >= 8

    fun saveTwitchClient(id: String) = update { it.copy(twitchClientId = id.trim().lowercase()) }

    fun saveGoogleClient(id: String, secret: String) =
        update { it.copy(googleClientId = id.trim(), googleClientSecret = secret.trim()) }

    // --------------------------------------------------------------------------------------------------------- TikTok

    /** The @name without the "@", or null when it cannot be a TikTok name */
    fun tiktokName(raw: String): String? = raw.trim().removePrefix("@").takeIf { TIKTOK_NAME.matches(it) }

    fun linkTikTok(raw: String): Boolean {
        val name = tiktokName(raw) ?: return false
        replace(
            LiveAccount(
                platform = StreamPlatform.TIKTOK,
                name = name,
                channelId = "",
                accessToken = "",
                refreshToken = "",
                expiresAtMs = 0L,
                status = LiveAccountStatus.UNVERIFIED
            )
        )
        return true
    }

    // ------------------------------------------------------------------------------------------------------ sign out

    /**
     * Signs out: the account leaves the launcher right now and, in the background, the platform is told to cancel
     * the key. Without any account left, the Live mode goes off.
     */
    fun signOut(platform: StreamPlatform) {
        val old = account(platform)
        update { store -> store.copy(accounts = store.accounts.filterNot { it.platform == platform }) }
        if (!canGoLive() && AllSettings.launcherOptimizationMode.getValue() == OptimizationMode.LIVE) {
            TokitoStream.setLive(false)
        }
        val token = old?.accessToken?.takeIf { it.isNotBlank() } ?: return
        val twitchId = current().twitchClientId
        scope.launch {
            try {
                when (platform) {
                    StreamPlatform.TWITCH -> post(
                        TWITCH_REVOKE,
                        FormBody.Builder().add("client_id", twitchId).add("token", token).build()
                    )
                    StreamPlatform.YOUTUBE -> post(GOOGLE_REVOKE, FormBody.Builder().add("token", token).build())
                    StreamPlatform.TIKTOK -> Unit
                }
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not tell ${platform.name} to cancel the key", e)
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------- the network

    private class Reply(val code: Int, val json: JSONObject?)

    private fun post(url: String, form: FormBody): Reply =
        http.newCall(createRequestBuilder(url, form).build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            Reply(response.code, runCatching { JSONObject(text) }.getOrNull())
        }

    private fun get(url: String, vararg headers: Pair<String, String>): Reply {
        val request = createRequestBuilder(url).apply { headers.forEach { (key, value) -> header(key, value) } }.build()
        return http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            Reply(response.code, runCatching { JSONObject(text) }.getOrNull())
        }
    }

    private sealed interface Identity {
        data class Found(val id: String, val name: String) : Identity
        data object NoChannel : Identity
        data object Unauthorized : Identity
        data object Unknown : Identity
    }

    private fun identity(platform: StreamPlatform, token: String): Identity = when (platform) {
        StreamPlatform.TWITCH -> {
            val reply = get(
                TWITCH_API + "users",
                "Authorization" to "Bearer $token",
                "Client-Id" to current().twitchClientId
            )
            when (reply.code) {
                200 -> {
                    val user = reply.json?.optJSONArray("data")?.optJSONObject(0)
                    val id = user?.optString("id").orEmpty()
                    if (user == null || id.isBlank()) {
                        Identity.NoChannel
                    } else {
                        Identity.Found(id, user.optString("display_name").ifBlank { user.optString("login") })
                    }
                }
                401 -> Identity.Unauthorized
                else -> Identity.Unknown
            }
        }
        StreamPlatform.YOUTUBE -> {
            val reply = get(YOUTUBE_API + "channels?part=snippet&mine=true", "Authorization" to "Bearer $token")
            when (reply.code) {
                200 -> {
                    val channel = reply.json?.optJSONArray("items")?.optJSONObject(0)
                    val id = channel?.optString("id").orEmpty()
                    if (channel == null || id.isBlank()) {
                        Identity.NoChannel
                    } else {
                        Identity.Found(id, channel.optJSONObject("snippet")?.optString("title").orEmpty().ifBlank { id })
                    }
                }
                401 -> Identity.Unauthorized
                else -> Identity.Unknown
            }
        }
        StreamPlatform.TIKTOK -> Identity.Unknown
    }

    // ---------------------------------------------------------------------------------------------- the device sign-in

    /**
     * Step 1 of the sign-in of Twitch and YouTube: asks the platform for a code.
     * @return null when it did not work (no internet, or the Client ID is wrong)
     */
    suspend fun startDevice(platform: StreamPlatform): LiveDeviceCode? = withContext(Dispatchers.IO) {
        try {
            val reply = when (platform) {
                StreamPlatform.TWITCH -> post(
                    TWITCH_DEVICE,
                    FormBody.Builder().add("client_id", current().twitchClientId).add("scopes", TWITCH_SCOPE).build()
                )
                StreamPlatform.YOUTUBE -> post(
                    GOOGLE_DEVICE,
                    FormBody.Builder().add("client_id", current().googleClientId).add("scope", YOUTUBE_SCOPE).build()
                )
                StreamPlatform.TIKTOK -> return@withContext null
            }
            val json = reply.json
            if (reply.code != 200 || json == null) return@withContext null
            val deviceCode = json.optString("device_code")
            val userCode = json.optString("user_code")
            val url = json.optString("verification_uri").ifBlank { json.optString("verification_url") }
            if (deviceCode.isBlank() || userCode.isBlank() || !url.startsWith("https://")) return@withContext null
            LiveDeviceCode(
                platform = platform,
                deviceCode = deviceCode,
                userCode = userCode,
                verifyUrl = url,
                intervalSec = json.optInt("interval", 5).coerceIn(2, 30),
                expiresAtMs = System.currentTimeMillis() + json.optLong("expires_in", 1800L).coerceIn(60L, 3600L) * 1000L
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warning(TAG, "Could not start the sign-in of ${platform.name}", e)
            null
        }
    }

    /** Step 2: asks whether the player already allowed it. When yes, the account is saved before this returns */
    suspend fun pollDevice(code: LiveDeviceCode): LiveDevicePoll = withContext(Dispatchers.IO) {
        try {
            val platform = code.platform
            val reply = when (platform) {
                StreamPlatform.TWITCH -> post(
                    TWITCH_TOKEN,
                    FormBody.Builder()
                        .add("client_id", current().twitchClientId)
                        .add("scopes", TWITCH_SCOPE)
                        .add("device_code", code.deviceCode)
                        .add("grant_type", DEVICE_GRANT)
                        .build()
                )
                StreamPlatform.YOUTUBE -> post(
                    GOOGLE_TOKEN,
                    FormBody.Builder()
                        .add("client_id", current().googleClientId)
                        .add("client_secret", current().googleClientSecret)
                        .add("device_code", code.deviceCode)
                        .add("grant_type", DEVICE_GRANT)
                        .build()
                )
                StreamPlatform.TIKTOK -> return@withContext LiveDevicePoll.Failed
            }
            val json = reply.json
            val token = json?.optString("access_token").orEmpty()
            if (reply.code == 200 && token.isNotBlank()) {
                return@withContext when (val who = identity(platform, token)) {
                    is Identity.Found -> {
                        val account = LiveAccount(
                            platform = platform,
                            name = who.name,
                            channelId = who.id,
                            accessToken = token,
                            refreshToken = json?.optString("refresh_token").orEmpty(),
                            expiresAtMs = System.currentTimeMillis() + (json?.optLong("expires_in", 3600L) ?: 3600L) * 1000L,
                            status = LiveAccountStatus.OK
                        )
                        replace(account)
                        LiveDevicePoll.Done(account)
                    }
                    Identity.NoChannel -> LiveDevicePoll.NoChannel
                    else -> LiveDevicePoll.Failed
                }
            }
            //Twitch writes the reason in "message", Google in "error"
            val reason = (json?.optString("error").orEmpty().ifBlank { json?.optString("message").orEmpty() }).lowercase()
            when {
                "pending" in reason -> LiveDevicePoll.Pending
                "slow" in reason -> LiveDevicePoll.SlowDown
                "denied" in reason -> LiveDevicePoll.Denied
                "expired" in reason || "invalid_grant" in reason || "invalid device" in reason -> LiveDevicePoll.Expired
                else -> LiveDevicePoll.Failed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            //no internet for a moment: the player keeps waiting, the screen tries again
            Logger.warning(TAG, "Could not ask whether the sign-in was allowed", e)
            LiveDevicePoll.Pending
        }
    }

    // ------------------------------------------------------------------------------------------------ renewing tokens

    /**
     * Gets a new token for the account.
     * @return the account with the new token, null when the platform refused (the player has to sign in again)
     * @throws IOException when the platform could not be reached
     */
    private fun refresh(account: LiveAccount): LiveAccount? {
        if (account.refreshToken.isBlank()) return null
        val form = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", account.refreshToken)
        val url = when (account.platform) {
            StreamPlatform.TWITCH -> {
                form.add("client_id", current().twitchClientId)
                TWITCH_TOKEN
            }
            StreamPlatform.YOUTUBE -> {
                form.add("client_id", current().googleClientId)
                form.add("client_secret", current().googleClientSecret)
                GOOGLE_TOKEN
            }
            StreamPlatform.TIKTOK -> return account
        }
        val reply = post(url, form.build())
        val json = reply.json
        val token = json?.optString("access_token").orEmpty()
        if (reply.code == 200 && token.isNotBlank()) {
            val renewed = account.copy(
                accessToken = token,
                //Twitch gives a new refresh token each time (the old one works only once), Google keeps the same
                refreshToken = json?.optString("refresh_token").orEmpty().ifBlank { account.refreshToken },
                expiresAtMs = System.currentTimeMillis() + (json?.optLong("expires_in", 3600L) ?: 3600L) * 1000L,
                status = LiveAccountStatus.OK
            )
            replace(renewed)
            return renewed
        }
        if (reply.code == 400 || reply.code == 401) {
            //the other process of the launcher may have renewed it a moment ago (the old key works only once)
            reload()
            val saved = account(account.platform)
            if (saved != null && saved.refreshToken != account.refreshToken && saved.status == LiveAccountStatus.OK) return saved
            return null
        }
        throw IOException("The platform answered ${reply.code}")
    }

    /** The account with a token that works now (renewed when it is about to expire), or null when it was refused */
    private fun fresh(account: LiveAccount): LiveAccount? {
        if (System.currentTimeMillis() < account.expiresAtMs - EXPIRY_MARGIN_MS) return account
        return refresh(account)
    }

    /**
     * Asks every platform about its account: renews the tokens, updates the names and marks the accounts that the
     * platform refused. Without internet nothing changes. Meant to run when the Stream panel opens.
     */
    suspend fun refreshAll() = withContext(Dispatchers.IO) {
        reload()
        for (account in accounts()) {
            if (account.platform == StreamPlatform.TIKTOK) continue
            try {
                val usable = fresh(account)
                if (usable == null) {
                    replace(account.copy(status = LiveAccountStatus.EXPIRED))
                    continue
                }
                when (val who = identity(usable.platform, usable.accessToken)) {
                    is Identity.Found -> replace(
                        usable.copy(name = who.name, channelId = who.id, status = LiveAccountStatus.OK)
                    )
                    Identity.Unauthorized -> {
                        val again = refresh(usable)
                        if (again == null) replace(usable.copy(status = LiveAccountStatus.EXPIRED))
                    }
                    else -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not check the ${account.platform.name} account", e)
            }
        }
    }

    // -------------------------------------------------------------------------------------------------- live status

    /**
     * Asks Twitch and YouTube whether the player is live right now.
     * @return true when one of them says yes, false when they were asked and said no, null when nobody could be asked
     */
    suspend fun isLive(): Boolean? = withContext(Dispatchers.IO) {
        var asked = false
        for (account in accounts()) {
            if (account.platform == StreamPlatform.TIKTOK || account.status != LiveAccountStatus.OK) continue
            try {
                val usable = fresh(account) ?: continue
                val live = when (usable.platform) {
                    StreamPlatform.TWITCH -> {
                        val reply = get(
                            TWITCH_API + "streams?user_id=" + usable.channelId,
                            "Authorization" to "Bearer ${usable.accessToken}",
                            "Client-Id" to current().twitchClientId
                        )
                        if (reply.code == 200) (reply.json?.optJSONArray("data")?.length() ?: 0) > 0 else null
                    }
                    StreamPlatform.YOUTUBE -> {
                        val reply = get(
                            YOUTUBE_API + "liveBroadcasts?part=id&broadcastStatus=active",
                            "Authorization" to "Bearer ${usable.accessToken}"
                        )
                        if (reply.code == 200) (reply.json?.optJSONArray("items")?.length() ?: 0) > 0 else null
                    }
                    StreamPlatform.TIKTOK -> null
                }
                if (live != null) asked = true
                if (live == true) return@withContext true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.warning(TAG, "Could not ask whether ${account.platform.name} is live", e)
            }
        }
        if (asked) false else null
    }
}
