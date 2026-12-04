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

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "TokitoVoiceBridge"

/**
 * Plag Launcher: "My voice in the live".
 *
 * A live app of the phone records the screen and the sound that the apps play (Android 10 and newer lets it
 * capture the sound of games), but the microphone is another story: only one app hears it at a time, and the app
 * that is on the screen wins. While Minecraft is on the screen, a live app in the background hears nothing from the
 * microphone, so the viewers do not hear the player.
 *
 * This bridge runs inside the game process (the app on the screen): it listens to the microphone and plays the voice
 * again, as game sound. The live app already records the game sound, so the viewers hear the player. The game
 * (and the Simple Voice Chat mod, which is in the same app) keep using the microphone at the same time: the same app
 * can open the microphone more than once.
 *
 * What it cannot do, and the panel says so: it does not send the voice to a Discord call (Discord is another app and
 * does not hear the microphone while this app uses it, so it is off in the Discord mode), and it does not bring the
 * voices of a Discord call into the live (Android does not let apps record the sound of a call).
 * It only works with headphones: with the speaker the voice would come back into the microphone and howl, so it
 * stops by itself when the headphones are unplugged.
 */
class TokitoVoiceBridge(context: Context) {
    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var callback: AudioDeviceCallback? = null
    private var worker: Thread? = null

    @Volatile
    private var capturing = false

    /** Starts watching: the voice is played again when everything is right and stops when something changes */
    fun start() {
        if (callback != null) return
        val watcher = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = update()
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = update()
        }
        callback = watcher
        runCatching { audio?.registerAudioDeviceCallback(watcher, main) }
        update()
    }

    fun stop() {
        callback?.let { watcher -> runCatching { audio?.unregisterAudioDeviceCallback(watcher) } }
        callback = null
        stopCapture()
    }

    /** Looks at the settings, the permission and the headphones, and starts or stops the voice. Call it on the main thread */
    fun update() {
        val wanted = wanted(appContext)
        if (wanted && worker == null) startCapture() else if (!wanted && worker != null) stopCapture()
    }

    private fun startCapture() {
        val minIn = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val minOut = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minIn <= 0 || minOut <= 0) return

        val record = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minIn * 2, FRAME_BYTES * 8))
                .build()
        } catch (e: Exception) {
            Logger.warning(TAG, "Could not open the microphone", e)
            return
        }
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return
        }

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        //USAGE_GAME: the sound that a live app is allowed to record
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minOut, FRAME_BYTES * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
        } catch (e: Exception) {
            Logger.warning(TAG, "Could not open the sound output", e)
            record.release()
            return
        }

        //noise reduction and an even volume, when the phone has them
        val effects = listOfNotNull<AudioEffect>(
            if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(record.audioSessionId) }.getOrNull() else null,
            if (AutomaticGainControl.isAvailable()) runCatching { AutomaticGainControl.create(record.audioSessionId) }.getOrNull() else null
        )
        effects.forEach { effect -> runCatching { effect.setEnabled(true) } }

        capturing = true
        val thread = Thread({ loop(record, track, effects) }, "PlagVoiceBridge")
        thread.isDaemon = true
        thread.priority = Thread.MAX_PRIORITY
        worker = thread
        running = true
        thread.start()
    }

    private fun loop(record: AudioRecord, track: AudioTrack, effects: List<AudioEffect>) {
        val buffer = ShortArray(FRAME_SAMPLES)
        try {
            record.startRecording()
            track.play()
            while (capturing) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) {
                    track.write(buffer, 0, read)
                } else if (read < 0) {
                    break
                }
            }
        } catch (e: Exception) {
            Logger.warning(TAG, "The voice stopped", e)
        } finally {
            runCatching { record.stop() }
            runCatching { track.stop() }
            effects.forEach { effect -> runCatching { effect.release() } }
            runCatching { record.release() }
            runCatching { track.release() }
            val me = Thread.currentThread()
            main.post {
                //it ended by itself (an error): the next update() may start it again
                if (worker === me) {
                    worker = null
                    capturing = false
                    running = false
                }
            }
        }
    }

    private fun stopCapture() {
        capturing = false
        worker = null
        running = false
    }

    companion object {
        /** Voice chat mode: only the sound of the game */
        const val MODE_GAME = 0

        /** Voice chat mode: the Simple Voice Chat mod inside the game */
        const val MODE_SVC = 1

        /** Voice chat mode: a Discord call (the launcher stays out of the way of the microphone) */
        const val MODE_DISCORD = 2

        private const val SAMPLE_RATE = 48_000

        /** 10 ms of sound */
        private const val FRAME_SAMPLES = SAMPLE_RATE / 100
        private const val FRAME_BYTES = FRAME_SAMPLES * 2

        /** The voice is being played again right now (only true inside the game, where the bridge runs) */
        var running by mutableStateOf(false)
            private set

        /** Android 10: the first one where a live app can record the sound of other apps */
        fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

        fun hasMicPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        /** Wired or Bluetooth headphones (or a USB headset) are connected */
        fun headsetConnected(context: Context): Boolean {
            val audio = context.getSystemService(AudioManager::class.java) ?: return false
            return try {
                audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
                    when (device.type) {
                        AudioDeviceInfo.TYPE_WIRED_HEADSET,
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                        AudioDeviceInfo.TYPE_USB_HEADSET,
                        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                        AudioDeviceInfo.TYPE_HEARING_AID -> true
                        else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                device.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                }
            } catch (_: Exception) {
                false
            }
        }

        /** Everything that is needed for the voice to be played again right now */
        fun wanted(context: Context): Boolean =
            supported() &&
                    AllSettings.liveVoiceBridge.getValue() &&
                    AllSettings.liveVoiceMode.getValue() != MODE_DISCORD &&
                    hasMicPermission(context) &&
                    headsetConnected(context)
    }
}
