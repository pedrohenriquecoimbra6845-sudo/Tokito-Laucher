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

package com.movtery.zalithlauncher.tokito.music

import android.animation.ValueAnimator
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "TokitoMusic"

/** The shelves of the music tab */
enum class MusicCategory(@StringRes val nameRes: Int, @StringRes val descRes: Int) {
    KILLSTREAK(R.string.music_cat_killstreak, R.string.music_cat_killstreak_desc),
    CHILL(R.string.music_cat_chill, R.string.music_cat_chill_desc),
    RETRO(R.string.music_cat_retro, R.string.music_cat_retro_desc)
}

enum class MusicRepeat { OFF, ALL, ONE }

/**
 * One song. All of them are original: they were synthesized for this launcher (tools/dev/music/gen_music.py),
 * there are no samples and no copied melodies.
 *
 * @param badge the number that is written on the cover (the streak of the Killstreak songs)
 * @param level how intense it is, from 1 to 5 (the speed of the little equalizer and the glow of the cover)
 */
data class MusicTrack(
    val id: String,
    @RawRes val raw: Int,
    @StringRes val title: Int,
    val category: MusicCategory,
    val bpm: Int,
    val level: Int,
    val colorA: Color,
    val colorB: Color,
    val badge: String = ""
)

/**
 * Tokito Launcher: the music player of the menus.
 *
 * It is used by the launcher (the music plays while the home screen is open) and by the game menu (it plays while the menu
 * is open, or until the player pauses it). Every process has its own player. Only the main thread talks to it.
 *
 * The player can be turned off in the launcher settings ([AllSettings.menuMusicEnabled]).
 */
object TokitoMusic {
    val tracks: List<MusicTrack> = listOf(
        MusicTrack("streak_05", R.raw.tk_streak_05, R.string.music_track_streak_05, MusicCategory.KILLSTREAK, 140, 1,
            Color(0xFF2D7DFF), Color(0xFF12D8FA), "5"),
        MusicTrack("streak_10", R.raw.tk_streak_10, R.string.music_track_streak_10, MusicCategory.KILLSTREAK, 150, 2,
            Color(0xFF7B2FF7), Color(0xFFF107A3), "10"),
        MusicTrack("streak_25", R.raw.tk_streak_25, R.string.music_track_streak_25, MusicCategory.KILLSTREAK, 160, 3,
            Color(0xFFFF512F), Color(0xFFDD2476), "25"),
        MusicTrack("streak_50", R.raw.tk_streak_50, R.string.music_track_streak_50, MusicCategory.KILLSTREAK, 170, 4,
            Color(0xFFE52D27), Color(0xFFB31217), "50"),
        MusicTrack("streak_100", R.raw.tk_streak_100, R.string.music_track_streak_100, MusicCategory.KILLSTREAK, 174, 5,
            Color(0xFFF7971E), Color(0xFFFFD200), "100"),
        MusicTrack("chill_horizonte", R.raw.tk_chill_horizonte, R.string.music_track_chill_horizonte, MusicCategory.CHILL, 84, 1,
            Color(0xFF11998E), Color(0xFF38EF7D)),
        MusicTrack("chill_luar", R.raw.tk_chill_luar, R.string.music_track_chill_luar, MusicCategory.CHILL, 76, 1,
            Color(0xFF4568DC), Color(0xFFB06AB3)),
        MusicTrack("retro_aventura", R.raw.tk_retro_aventura, R.string.music_track_retro_aventura, MusicCategory.RETRO, 138, 2,
            Color(0xFFFC5C7D), Color(0xFF6A82FB)),
        MusicTrack("retro_nivel", R.raw.tk_retro_nivel, R.string.music_track_retro_nivel, MusicCategory.RETRO, 150, 3,
            Color(0xFF00C6FF), Color(0xFF0072FF))
    )

    fun byCategory(category: MusicCategory?): List<MusicTrack> =
        if (category == null) tracks else tracks.filter { it.category == category }

    /** The song that is loaded (null: nothing was played yet) */
    var current by mutableStateOf<MusicTrack?>(null)
        private set

    /** The sound is coming out now */
    var playing by mutableStateOf(false)
        private set

    /** The song is being opened */
    var preparing by mutableStateOf(false)
        private set

    var durationMs by mutableLongStateOf(0L)
        private set

    var shuffle by mutableStateOf(false)
        private set

    var repeat by mutableStateOf(MusicRepeat.ALL)
        private set

    private var settingsRead = false
    private var player: MediaPlayer? = null
    private var appContext: Context? = null
    private var queue: List<MusicTrack> = tracks

    /** The player wants sound: the menu is open or the player pressed play */
    private var wantPlaying = false

    /** The player pressed pause by hand: the menu does not start the music again by itself */
    private var userPaused = false

    private var fade = 1f
    private var fader: ValueAnimator? = null

    private fun readSettings() {
        if (settingsRead) return
        settingsRead = true
        shuffle = AllSettings.menuMusicShuffle.getValue()
        repeat = MusicRepeat.entries.getOrElse(AllSettings.menuMusicRepeat.getValue()) { MusicRepeat.ALL }
    }

    private fun isEnabled() = AllSettings.menuMusicEnabled.getValue()

    // ------------------------------------------------------------------------------------------------- what the player does

    /** The player chose a song (it becomes the playlist: the songs of the shelf that is open) */
    fun play(context: Context, track: MusicTrack, playlist: List<MusicTrack> = tracks) {
        appContext = context.applicationContext
        readSettings()
        queue = playlist.ifEmpty { tracks }
        userPaused = false
        startTrack(track)
    }

    /** Play / pause button */
    fun toggle(context: Context) {
        appContext = context.applicationContext
        readSettings()
        val p = player
        when {
            playing -> {
                userPaused = true
                pauseSoft()
            }
            p != null && current != null -> {
                userPaused = false
                resumeSoft()
            }
            else -> {
                userPaused = false
                startFirst()
            }
        }
    }

    fun next(context: Context) {
        appContext = context.applicationContext
        readSettings()
        val list = queue.ifEmpty { tracks }
        val cur = current
        val next = when {
            shuffle && list.size > 1 -> list.filter { it.id != cur?.id }.random()
            cur == null -> list.first()
            else -> {
                val index = list.indexOfFirst { it.id == cur.id }
                list[(index + 1).mod(list.size)]
            }
        }
        userPaused = false
        startTrack(next)
    }

    /** Like the music apps: after 3 seconds the button goes back to the start of the song, before it goes to the one before */
    fun previous(context: Context) {
        appContext = context.applicationContext
        readSettings()
        if (positionMs() > 3000L) {
            runCatching { player?.seekTo(0) }
            return
        }
        val list = queue.ifEmpty { tracks }
        val cur = current
        val prev = when {
            cur == null -> list.first()
            else -> {
                val index = list.indexOfFirst { it.id == cur.id }
                list[(index - 1).mod(list.size)]
            }
        }
        userPaused = false
        startTrack(prev)
    }

    fun seekTo(fraction: Float) {
        val duration = durationMs
        if (duration <= 0L) return
        runCatching { player?.seekTo((duration * fraction.coerceIn(0f, 1f)).toInt()) }
    }

    fun positionMs(): Long = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L

    fun toggleShuffle() {
        shuffle = !shuffle
        AllSettings.menuMusicShuffle.save(shuffle)
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            MusicRepeat.OFF -> MusicRepeat.ALL
            MusicRepeat.ALL -> MusicRepeat.ONE
            MusicRepeat.ONE -> MusicRepeat.OFF
        }
        AllSettings.menuMusicRepeat.save(repeat.ordinal)
        runCatching { player?.isLooping = repeat == MusicRepeat.ONE }
    }

    /** The volume of the settings (or the value of the slider that is being moved) */
    fun applyVolume(percent: Int? = null) {
        val level = (percent ?: AllSettings.menuMusicVolume.getValue()).coerceIn(0, 100) / 100f
        val v = fade * level * level
        runCatching { player?.setVolume(v, v) }
    }

    /** Everything stops and the memory of the player is released */
    fun stop() {
        fader?.cancel()
        wantPlaying = false
        playing = false
        preparing = false
        release()
        current = null
        durationMs = 0L
    }

    // ------------------------------------------------------------------------------------------------- menus

    /** The game menu was opened */
    fun menuOpened(context: Context) {
        if (!isEnabled() || !AllSettings.menuMusicInGame.getValue() || userPaused) return
        appContext = context.applicationContext
        readSettings()
        if (player != null && current != null) resumeSoft() else startFirst()
    }

    /** The game menu was closed (the music goes on if the player asked for it) */
    fun menuClosed() {
        if (AllSettings.menuMusicKeepPlaying.getValue()) return
        if (wantPlaying || playing) pauseSoft()
    }

    /** The launcher is on the screen */
    fun launcherShown(context: Context) {
        if (!isEnabled() || userPaused) return
        appContext = context.applicationContext
        readSettings()
        if (player != null && current != null) resumeSoft() else startFirst()
    }

    /** The launcher left the screen (another app, the game) */
    fun launcherHidden() {
        if (wantPlaying || playing) pauseSoft(150L)
    }

    /** The music was turned off in the settings */
    fun disabledInSettings() {
        userPaused = false
        stop()
    }

    // ------------------------------------------------------------------------------------------------- inside

    private fun startFirst() {
        readSettings()
        val first = current ?: tracks.filter { it.category == MusicCategory.KILLSTREAK }.randomOrNull() ?: tracks.first()
        queue = tracks.filter { it.category == first.category }
        startTrack(first)
    }

    private fun startTrack(track: MusicTrack) {
        val ctx = appContext ?: return
        release()
        current = track
        durationMs = 0L
        wantPlaying = true
        preparing = true
        playing = false
        val mp = MediaPlayer()
        try {
            ctx.resources.openRawResourceFd(track.raw).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.isLooping = repeat == MusicRepeat.ONE
            mp.setOnPreparedListener { p ->
                if (player !== p) return@setOnPreparedListener
                preparing = false
                durationMs = p.duration.toLong()
                if (wantPlaying) {
                    fade = 0f
                    applyVolume()
                    p.start()
                    playing = true
                    fadeTo(1f, 600L)
                }
            }
            mp.setOnCompletionListener { p ->
                if (player === p) onCompleted()
            }
            mp.setOnErrorListener { p, what, extra ->
                Logger.warning(TAG, "Player error $what/$extra")
                if (player === p) {
                    playing = false
                    preparing = false
                }
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (t: Throwable) {
            Logger.warning(TAG, "Could not open the song ${track.id}", t)
            runCatching { mp.release() }
            player = null
            preparing = false
            playing = false
        }
    }

    private fun onCompleted() {
        val list = queue.ifEmpty { tracks }
        val cur = current
        if (repeat == MusicRepeat.OFF && !shuffle && cur != null && list.lastOrNull()?.id == cur.id) {
            //the end of the playlist
            playing = false
            wantPlaying = false
            return
        }
        appContext?.let { next(it) }
    }

    private fun pauseSoft(ms: Long = 350L) {
        wantPlaying = false
        fadeTo(0f, ms) {
            runCatching { player?.pause() }
            playing = false
        }
    }

    private fun resumeSoft() {
        val p = player ?: return
        wantPlaying = true
        if (p.isPlaying && playing) {
            fadeTo(1f, 350L)
            return
        }
        runCatching {
            applyVolume()
            p.start()
            playing = true
        }
        fadeTo(1f, 450L)
    }

    private fun fadeTo(target: Float, ms: Long, onEnd: () -> Unit = {}) {
        fader?.cancel()
        val animator = ValueAnimator.ofFloat(fade, target).apply {
            duration = ms
            addUpdateListener {
                fade = it.animatedValue as Float
                applyVolume()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (!cancelled) onEnd()
                }
            })
        }
        fader = animator
        animator.start()
    }

    private fun release() {
        fader?.cancel()
        val p = player
        player = null
        if (p != null) {
            runCatching { p.setOnCompletionListener(null) }
            runCatching { p.setOnPreparedListener(null) }
            runCatching { p.release() }
        }
    }
}
