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
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.setting.AllSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** A server of the chat: [code] is the secret that opens it, [label] is the name that only this phone shows */
data class ChatRoom(val code: String, val label: String, val channels: List<String>)

class ChatMessage(
    val id: String,
    val channel: String,
    val name: String,
    val text: String,
    val time: Long,
    val mine: Boolean,
    val voicePath: String? = null,
    val voiceMs: Int = 0
)

enum class ChatLink { OFF, CONNECTING, ON }

/**
 * Plag Launcher: the chat of the friends (home screen and inside the game).
 *
 * How it works, with no server of ours:
 * - A "server" is a code of 12 letters and numbers. Who has the code can enter, read and write.
 * - The code gives (PBKDF2) an AES-256 key and the name of a topic on a free public MQTT service. Each message
 *   (text or a short voice recording) is encrypted with AES-GCM on this phone before it leaves, so the service only
 *   sees noise. The channels (#geral, #jogo...) are inside the encrypted message.
 * - No history: only what arrives while the app is open is shown. Voice is a short recording, not a live call.
 *
 * The state is plain Compose state, so the screens just read it.
 */
object TokitoChat {
    val DEFAULT_CHANNELS = listOf("geral", "jogo")
    const val CODE_LENGTH = 12
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val MAX_MESSAGES = 200
    private const val MAX_TEXT = 400
    private const val MAX_ROOMS = 8
    private const val MAX_CHANNELS = 12
    private const val MAX_VOICE_BYTES = 90_000
    private val SALT = "plag-launcher-chat-v1".toByteArray(Charsets.UTF_8)

    //the services that carry the messages (the first one that answers is used, so everybody meets in the same one)
    private val SERVICES = listOf(
        "broker.hivemq.com" to 8883,
        "broker.emqx.io" to 8883,
        "test.mosquitto.org" to 8886
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val random = SecureRandom()

    val rooms = mutableStateListOf<ChatRoom>()

    /** The messages that arrived, by server code (the last 200 of each) */
    val messages = mutableStateMapOf<String, List<ChatMessage>>()

    /** The messages that were not read, by server code */
    val unread = mutableStateMapOf<String, Int>()

    var link by mutableStateOf(ChatLink.OFF)
        private set

    /** The server that is open on the screen now (its new messages are not counted as unread) */
    @Volatile
    var viewing: String? = null

    val totalUnread: Int get() = unread.values.sum()

    private class RoomKeys(val key: SecretKeySpec, val topic: String, val topicBytes: ByteArray)

    private val keys = HashMap<String, RoomKeys>()
    private val topicToCode = ConcurrentHashMap<String, String>()
    private val subscribed = ConcurrentHashMap.newKeySet<String>()
    private var appContext: Context? = null
    private var job: Job? = null

    @Volatile
    private var client: TokitoMqtt? = null
    private val tag = newToken(6)

    private val userId: String by lazy {
        AllSettings.chatUserId.getValue().ifBlank { newToken(8).also { AllSettings.chatUserId.save(it) } }
    }

    // ---------------------------------------------------------------------------------------------- servers

    /** Reads the servers that are saved and, when there is any, connects (it is safe to call it many times) */
    @Synchronized
    fun start(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        load()
        if (rooms.isEmpty()) return
        if (job?.isActive != true) {
            cleanVoiceCache()
            job = scope.launch { connectLoop() }
        } else {
            syncSubscriptions()
        }
    }

    /** @return the new server, or null when the phone already is in too many */
    fun createRoom(label: String): ChatRoom? {
        if (rooms.size >= MAX_ROOMS) return null
        val code = buildString { repeat(CODE_LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }
        val room = ChatRoom(code, cleanLabel(label, code), DEFAULT_CHANNELS)
        addRoom(room)
        return room
    }

    /** @return the server, or null when the code is not valid or the phone already is in too many */
    fun joinRoom(rawCode: String, label: String): ChatRoom? {
        val code = normalizeCode(rawCode) ?: return null
        rooms.firstOrNull { it.code == code }?.let { return it }
        if (rooms.size >= MAX_ROOMS) return null
        val room = ChatRoom(code, cleanLabel(label, code), DEFAULT_CHANNELS)
        addRoom(room)
        return room
    }

    fun leaveRoom(code: String) {
        rooms.removeAll { it.code == code }
        messages.remove(code)
        unread.remove(code)
        subscribed.remove(code)
        topicToCode.entries.removeAll { it.value == code }
        save()
        if (rooms.isEmpty()) job?.cancel()
    }

    /** @return the name of the channel that was added, or null when the name is not valid or there are too many */
    fun addChannel(code: String, raw: String): String? {
        val name = raw.trim().lowercase().removePrefix("#").filter { it.isLetterOrDigit() || it == '-' }.take(16)
        if (name.isEmpty()) return null
        val index = rooms.indexOfFirst { it.code == code }
        if (index < 0) return null
        val room = rooms[index]
        if (name in room.channels) return name
        if (room.channels.size >= MAX_CHANNELS) return null
        rooms[index] = room.copy(channels = room.channels + name)
        save()
        return name
    }

    fun normalizeCode(raw: String): String? {
        val code = raw.uppercase().filter { it.isLetterOrDigit() }
        if (code.length != CODE_LENGTH || code.any { it !in ALPHABET }) return null
        return code
    }

    /** ABCD-EFGH-JKLM */
    fun prettyCode(code: String): String = code.chunked(4).joinToString("-")

    private fun cleanLabel(label: String, code: String): String =
        label.trim().take(24).ifBlank { "#" + code.take(4) }

    private fun addRoom(room: ChatRoom) {
        rooms.add(room)
        save()
        val context = appContext
        if (job?.isActive == true) {
            syncSubscriptions()
        } else if (context != null) {
            start(context)
        }
    }

    private fun load() {
        try {
            val array = JSONArray(AllSettings.chatRooms.getValue())
            val loaded = ArrayList<ChatRoom>()
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val code = normalizeCode(o.optString("c")) ?: continue
                val list = o.optJSONArray("ch")
                val channels = if (list != null && list.length() > 0) {
                    (0 until list.length()).map { list.getString(it) }
                } else {
                    DEFAULT_CHANNELS
                }
                loaded.add(ChatRoom(code, o.optString("l", "#" + code.take(4)), channels))
            }
            if (loaded != rooms.toList()) {
                rooms.clear()
                rooms.addAll(loaded)
            }
        } catch (e: Throwable) {
            //a broken list is the same as no list
        }
    }

    private fun save() {
        val array = JSONArray()
        rooms.toList().forEach { room ->
            array.put(
                JSONObject()
                    .put("c", room.code)
                    .put("l", room.label)
                    .put("ch", JSONArray(room.channels))
            )
        }
        AllSettings.chatRooms.save(array.toString())
    }

    // ------------------------------------------------------------------------------------------- connection

    private fun connectToAny(closedSignal: CompletableDeferred<Unit>): TokitoMqtt? {
        for ((host, port) in SERVICES) {
            val candidate = TokitoMqtt(
                host = host,
                port = port,
                clientId = "plag-$tag",
                onMessage = { topic, payload -> onPacket(topic, payload) },
                onClosed = { closedSignal.complete(Unit) }
            )
            try {
                candidate.connect()
                return candidate
            } catch (e: Throwable) {
                //try the next service
            }
        }
        return null
    }

    private suspend fun connectLoop() {
        var wait = 2_000L
        try {
            while (rooms.isNotEmpty()) {
                link = ChatLink.CONNECTING
                val closedSignal = CompletableDeferred<Unit>()
                val active = connectToAny(closedSignal)
                if (active != null) {
                    client = active
                    subscribed.clear()
                    try {
                        rooms.toList().forEach { subscribeRoom(active, it.code) }
                        link = ChatLink.ON
                        wait = 2_000L
                        closedSignal.await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        //the connection broke while it was being prepared: connect again
                    } finally {
                        active.close()
                        client = null
                    }
                }
                link = ChatLink.OFF
                delay(wait)
                wait = (wait * 2).coerceAtMost(30_000L)
            }
        } finally {
            link = ChatLink.OFF
            client = null
        }
    }

    private fun syncSubscriptions() {
        val active = client ?: return
        scope.launch {
            try {
                rooms.toList().filter { it.code !in subscribed }.forEach { subscribeRoom(active, it.code) }
            } catch (e: Throwable) {
                //the connection loop connects again
            }
        }
    }

    private fun subscribeRoom(active: TokitoMqtt, code: String) {
        val roomKeys = keysFor(code)
        topicToCode[roomKeys.topic] = code
        active.subscribe(roomKeys.topic)
        subscribed.add(code)
    }

    // ------------------------------------------------------------------------------------------- messages

    /** @return false when nothing was sent (empty text or no connection) */
    fun sendText(code: String, channel: String, name: String, text: String): Boolean {
        val clean = text.trim().take(MAX_TEXT)
        if (clean.isEmpty() || link != ChatLink.ON) return false
        val o = base(channel, name).put("k", "t").put("t", clean)
        scope.launch { publish(code, o) }
        return true
    }

    /** @return false when nothing was sent (no audio, too big or no connection) */
    fun sendVoice(code: String, channel: String, name: String, audio: ByteArray, ms: Int): Boolean {
        if (audio.isEmpty() || audio.size > MAX_VOICE_BYTES || link != ChatLink.ON) return false
        val o = base(channel, name)
            .put("k", "v")
            .put("d", ms)
            .put("v", Base64.encodeToString(audio, Base64.NO_WRAP))
        scope.launch { publish(code, o) }
        return true
    }

    private fun base(channel: String, name: String): JSONObject =
        JSONObject()
            .put("i", newToken(8))
            .put("u", userId)
            .put("n", name.take(24))
            .put("c", channel)
            .put("ts", System.currentTimeMillis())

    private fun publish(code: String, o: JSONObject) {
        val active = client ?: return
        try {
            val roomKeys = keysFor(code)
            active.publish(roomKeys.topic, seal(roomKeys, o.toString().toByteArray(Charsets.UTF_8)))
        } catch (e: Throwable) {
            //the connection loop connects again; the message is lost (there is no queue on purpose)
        }
    }

    private fun onPacket(topic: String, payload: ByteArray) {
        val code = topicToCode[topic] ?: return
        val plain = unseal(keysFor(code), payload) ?: return
        val o = JSONObject(String(plain, Charsets.UTF_8))
        val id = o.optString("i").filter { it.isLetterOrDigit() }.take(32)
        if (id.isEmpty()) return
        val channel = o.optString("c", "geral").lowercase().filter { it.isLetterOrDigit() || it == '-' }.take(16)
            .ifEmpty { "geral" }
        val name = o.optString("n", "?").take(24).ifBlank { "?" }
        val user = o.optString("u")
        var text = ""
        var voicePath: String? = null
        var voiceMs = 0
        if (o.optString("k", "t") == "v") {
            val audio = Base64.decode(o.optString("v"), Base64.DEFAULT)
            if (audio.isEmpty() || audio.size > MAX_VOICE_BYTES) return
            voiceMs = o.optInt("d", 0).coerceIn(0, 15_000)
            voicePath = saveVoice(id, audio) ?: return
        } else {
            text = o.optString("t").take(MAX_TEXT)
            if (text.isBlank()) return
        }
        val message = ChatMessage(
            id = id,
            channel = channel,
            name = name,
            text = text,
            time = System.currentTimeMillis(),
            mine = user == userId,
            voicePath = voicePath,
            voiceMs = voiceMs
        )
        val old = messages[code].orEmpty()
        if (old.any { it.id == id }) return
        messages[code] = (old + message).takeLast(MAX_MESSAGES)
        ensureChannel(code, channel)
        if (!message.mine && viewing != code) unread[code] = (unread[code] ?: 0) + 1
    }

    private fun ensureChannel(code: String, channel: String) {
        val index = rooms.indexOfFirst { it.code == code }
        if (index < 0) return
        val room = rooms[index]
        if (channel in room.channels || room.channels.size >= MAX_CHANNELS) return
        rooms[index] = room.copy(channels = room.channels + channel)
        save()
    }

    private fun saveVoice(id: String, audio: ByteArray): String? {
        return try {
            val dir = File(appContext?.cacheDir ?: return null, "plag_chat")
            dir.mkdirs()
            val file = File(dir, "$id.aac")
            file.writeBytes(audio)
            file.absolutePath
        } catch (e: Throwable) {
            null
        }
    }

    private fun cleanVoiceCache() {
        try {
            val dir = File(appContext?.cacheDir ?: return, "plag_chat")
            val limit = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
        } catch (e: Throwable) {
            //a cache that is not cleaned is not a problem
        }
    }

    // ------------------------------------------------------------------------------------------------ crypto

    private fun newToken(bytes: Int): String {
        val data = ByteArray(bytes)
        random.nextBytes(data)
        return data.joinToString("") { "%02x".format(it) }
    }

    private fun keysFor(code: String): RoomKeys {
        synchronized(keys) {
            keys[code]?.let { return it }
        }
        //slow on purpose (it makes guessing a code expensive): done once per server and kept
        val spec = PBEKeySpec(code.toCharArray(), SALT, 60_000, 512)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val id = bytes.copyOfRange(32, 48).joinToString("") { "%02x".format(it) }
        val created = RoomKeys(
            key = SecretKeySpec(bytes.copyOfRange(0, 32), "AES"),
            topic = "plag/chat/v1/$id",
            topicBytes = id.toByteArray(Charsets.UTF_8)
        )
        synchronized(keys) { keys[code] = created }
        return created
    }

    /** version (1) + IV (12) + the encrypted message with its tag; the topic is part of what is authenticated */
    private fun seal(roomKeys: RoomKeys, plain: ByteArray): ByteArray {
        val iv = ByteArray(12)
        random.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, roomKeys.key, GCMParameterSpec(128, iv))
        cipher.updateAAD(roomKeys.topicBytes)
        return byteArrayOf(1) + iv + cipher.doFinal(plain)
    }

    private fun unseal(roomKeys: RoomKeys, data: ByteArray): ByteArray? {
        if (data.size < 1 + 12 + 16 || data[0].toInt() != 1) return null
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, roomKeys.key, GCMParameterSpec(128, data.copyOfRange(1, 13)))
            cipher.updateAAD(roomKeys.topicBytes)
            cipher.doFinal(data, 13, data.size - 13)
        } catch (e: Throwable) {
            null
        }
    }
}

/**
 * Plag Launcher: the voice messages of the chat. Hold the button, talk (up to 12 seconds), let go: the recording
 * (AAC, 16 kHz, mono, 24 kbit/s, about 3 KB per second) goes to the channel. It is not a call.
 */
object TokitoChatVoice {
    const val MAX_MS = 12_000

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var player: MediaPlayer? = null

    var recording by mutableStateOf(false)
        private set

    /** The id of the message that is playing now */
    var playingId by mutableStateOf<String?>(null)
        private set

    fun startRecording(context: Context): Boolean {
        stopPlaying()
        return try {
            val target = File(context.cacheDir, "plag_chat_recording.aac")
            target.delete()
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(24_000)
            r.setAudioSamplingRate(16_000)
            r.setAudioChannels(1)
            r.setMaxDuration(MAX_MS)
            r.setOutputFile(target.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = target
            startedAt = SystemClock.elapsedRealtime()
            recording = true
            true
        } catch (e: Throwable) {
            release()
            false
        }
    }

    /** @return the audio and its length in milliseconds, or null when it was too short or the phone failed */
    fun stopRecording(): Pair<ByteArray, Int>? {
        val r = recorder ?: return null
        val ms = (SystemClock.elapsedRealtime() - startedAt).toInt()
        val target = file
        recorder = null
        recording = false
        try {
            r.stop()
        } catch (e: Throwable) {
            //stopped at once: there is no audio
            try {
                r.release()
            } catch (ignored: Throwable) {
            }
            return null
        }
        try {
            r.release()
        } catch (ignored: Throwable) {
        }
        if (target == null || ms < 600 || !target.exists() || target.length() < 800L) return null
        val bytes = target.readBytes()
        target.delete()
        return bytes to ms.coerceAtMost(MAX_MS)
    }

    private fun release() {
        recorder?.let {
            try {
                it.release()
            } catch (ignored: Throwable) {
            }
        }
        recorder = null
        recording = false
    }

    fun toggle(path: String, id: String) {
        if (playingId == id) {
            stopPlaying()
            return
        }
        stopPlaying()
        try {
            val p = MediaPlayer()
            p.setDataSource(path)
            p.setOnCompletionListener { stopPlaying() }
            p.setOnErrorListener { _, _, _ ->
                stopPlaying()
                true
            }
            p.prepare()
            p.start()
            player = p
            playingId = id
        } catch (e: Throwable) {
            stopPlaying()
        }
    }

    fun stopPlaying() {
        player?.let {
            try {
                it.stop()
            } catch (ignored: Throwable) {
            }
            try {
                it.release()
            } catch (ignored: Throwable) {
            }
        }
        player = null
        playingId = null
    }
}
