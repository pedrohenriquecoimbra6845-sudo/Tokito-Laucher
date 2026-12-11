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

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.TokitoBoot
import com.movtery.zalithlauncher.tokito.TokitoSystemInfo
import com.movtery.zalithlauncher.ui.components.FpsGreen
import com.movtery.zalithlauncher.ui.components.FpsRed
import com.movtery.zalithlauncher.ui.components.FpsYellow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Plag Launcher: the loading screen of the game. It covers the loading bar of Minecraft and shows
 *  - the real progress (the steps and the last line of the log of the game), the time that passed and the goal;
 *  - the phone (model, Android, processor, GPU and driver, RAM, storage, screen with its refresh rate, battery and
 *    the root app) and the game (version, Java, renderer, driver, memory, mods);
 *  - the skin of the player, turning and walking on the side;
 *  - in one of the themes (see [com.movtery.zalithlauncher.setting.enums.LoadingTheme]).
 * It goes away by itself when the game says that it is ready, and the time that the game took is shown in a message.
 *
 * What moves (the skin and the background) is drawn from one clock that is only read while drawing, about 30 times a
 * second, so the screen is not composed again at every frame. The numbers of the phone are read once a second.
 */
@Composable
fun TokitoLoadingOverlay(
    versionName: String = "",
    game: TokitoSystemInfo.GameFacts? = null,
    player: TokitoSystemInfo.Player? = null
) {
    val context = LocalContext.current
    val loading = TokitoBoot.loading

    //the game said that it is ready: a short pause, then the loading screen goes away
    LaunchedEffect(TokitoBoot.ready) {
        if (TokitoBoot.ready) {
            delay(3500L)
            val seconds = TokitoBoot.elapsedSeconds()
            TokitoBoot.finish(context)
            Toast.makeText(
                context,
                context.getString(R.string.tokito_boot_done, seconds, TokitoBoot.TARGET_SECONDS),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    //the game stopped writing in the log after its textures: it is at the title screen
    LaunchedEffect(loading) {
        while (loading) {
            delay(1000L)
            if (!TokitoBoot.ready && TokitoBoot.stage >= TokitoBoot.Stage.TEXTURES && TokitoBoot.quietMillis() > 12_000L) {
                TokitoBoot.markReadyByQuiet()
            }
        }
    }
    //the game never said it: do not keep the player waiting for ever
    LaunchedEffect(loading) {
        if (loading) {
            delay(TokitoBoot.MAX_LOADING_SECONDS * 1000L)
            TokitoBoot.finish(context)
        }
    }

    AnimatedVisibility(
        visible = loading,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(450))
    ) {
        LoadingContent(
            versionName = versionName,
            game = game,
            player = player,
            onSkip = { TokitoBoot.finish(context) }
        )
    }
}

/** A line of the cards of information */
private class InfoRow(val label: String, val value: String, val color: Color? = null)

@Composable
private fun LoadingContent(
    versionName: String,
    game: TokitoSystemInfo.GameFacts?,
    player: TokitoSystemInfo.Player?,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    var elapsed by remember { mutableIntStateOf(TokitoBoot.elapsedSeconds()) }
    var logLine by remember { mutableStateOf("") }
    var javaText by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf<TokitoSystemInfo.Phone?>(null) }
    var live by remember { mutableStateOf<TokitoSystemInfo.Live?>(null) }

    //what does not change is read once, out of the main thread
    LaunchedEffect(Unit) {
        phone = withContext(Dispatchers.IO) { runCatching { TokitoSystemInfo.phone(context) }.getOrNull() }
    }
    //what changes is read once a second
    LaunchedEffect(Unit) {
        while (true) {
            elapsed = TokitoBoot.elapsedSeconds()
            logLine = TokitoBoot.lastLogLine()
            javaText = TokitoBoot.javaText()
            live = withContext(Dispatchers.IO) { runCatching { TokitoSystemInfo.live(context) }.getOrNull() }
            delay(1000L)
        }
    }
    //the clock of the drawings (about 30 frames a second is enough to see the skin walk)
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (nanos - last >= 33_000_000L) {
                    last = nanos
                    clock.longValue = nanos / 1_000_000L
                }
            }
        }
    }

    val progress by animateFloatAsState(
        targetValue = TokitoBoot.progress,
        animationSpec = tween(durationMillis = 900),
        label = "boot-progress"
    )
    val lastSeconds = remember { TokitoBoot.lastSeconds(context) }
    val tip = stringResource(
        when ((elapsed / 6) % 6) {
            0 -> R.string.boot_tip_1
            1 -> R.string.boot_tip_2
            2 -> R.string.boot_tip_3
            3 -> R.string.boot_tip_4
            4 -> R.string.boot_tip_5
            else -> R.string.boot_tip_6
        }
    )
    //green while it is inside the goal, yellow after it
    val timeColor = if (elapsed <= TokitoBoot.TARGET_SECONDS) FpsGreen else FpsYellow

    val theme = rememberEffectiveTheme()
    val palette = remember(theme) { theme.palette() }
    val skin = rememberLoadingSkin(player?.skinPath, player?.slimHint)

    val header: @Composable (Modifier) -> Unit = { modifier ->
        LoadingHeader(modifier, palette, versionName)
    }
    val skinColumn: @Composable (Modifier) -> Unit = { modifier ->
        PlayerColumn(modifier, palette, skin, clock, player)
    }
    val steps: @Composable (Modifier) -> Unit = { modifier ->
        LoadingSteps(
            modifier = modifier,
            palette = palette,
            progress = progress,
            elapsed = elapsed,
            timeColor = timeColor,
            lastSeconds = lastSeconds,
            logLine = logLine,
            tip = tip
        )
    }
    val phoneList = phoneRows(phone, live)
    val gameList = gameRows(game, javaText, player)
    val cards: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoCard(stringResource(R.string.boot_sys_title), phoneList, palette)
            InfoCard(stringResource(R.string.boot_game_title), gameList, palette)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            //the loading screen does not let a tap through to the game only while it starts; after that it never holds
            //the touch (an unresponsive screen was one of the reported bugs)
            .then(
                if (elapsed < TokitoBoot.SKIP_AFTER_SECONDS) {
                    Modifier.pointerInput(Unit) { detectTapGestures { } }
                } else {
                    Modifier
                }
            )
    ) {
        LoadingBackdrop(theme, palette, clock)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            if (maxWidth >= 640.dp) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    skinColumn(Modifier.weight(0.62f).fillMaxHeight())
                    Column(
                        modifier = Modifier.weight(1.1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        header(Modifier.fillMaxWidth())
                        steps(Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        cards(Modifier.verticalScroll(rememberScrollState()))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    header(Modifier.fillMaxWidth())
                    skinColumn(Modifier.fillMaxWidth().height(190.dp))
                    steps(Modifier.fillMaxWidth())
                    cards(Modifier.fillMaxWidth())
                }
            }
        }

        ThemeChip(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            palette = palette
        )

        if (elapsed >= TokitoBoot.SKIP_AFTER_SECONDS) {
            TextButton(
                shape = PlagCorners.buttonShape,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
                onClick = onSkip
            ) {
                Text(text = stringResource(R.string.tokito_boot_skip), color = palette.text.copy(alpha = 0.8f))
            }
        }
    }
}

/** The button that shows the theme and changes to the next one (the choice is kept for the next openings) */
@Composable
private fun ThemeChip(modifier: Modifier, palette: LoadingPalette) {
    val chosen = AllSettings.loadingTheme.state
    val shape = RoundedCornerShape(50)
    Text(
        modifier = modifier
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .clickable { AllSettings.loadingTheme.save(chosen.next()) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        text = stringResource(R.string.boot_theme_chip, stringResource(chosen.nameRes)),
        color = palette.text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** The logo, what is being opened and the version of the launcher */
@Composable
private fun LoadingHeader(
    modifier: Modifier,
    palette: LoadingPalette,
    versionName: String
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val logoShape = RoundedCornerShape(PlagCorners.of(14.dp))
            Image(
                modifier = Modifier
                    .size(48.dp)
                    .clip(logoShape)
                    .border(1.dp, palette.cardBorder, logoShape),
                painter = painterResource(R.drawable.tokito_logo),
                contentDescription = null
            )
            Column {
                Text(
                    text = stringResource(R.string.tokito_boot_title),
                    color = palette.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.boot_launcher_version, BuildConfig.VERSION_NAME),
                    color = palette.dim,
                    fontSize = 11.sp
                )
            }
        }
        if (versionName.isNotBlank()) {
            val pill = RoundedCornerShape(50)
            Text(
                modifier = Modifier
                    .clip(pill)
                    .background(palette.card)
                    .border(1.dp, palette.cardBorder, pill)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                text = versionName,
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The skin that turns and walks, with the name of the player and the kind of account under it */
@Composable
private fun PlayerColumn(
    modifier: Modifier,
    palette: LoadingPalette,
    skin: LoadedSkin,
    clock: MutableLongState,
    player: TokitoSystemInfo.Player?
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LoadingSkinWalker(
            skin = skin,
            clock = clock,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
        if (player != null) {
            Text(
                text = stringResource(R.string.boot_playing_as, player.name),
                color = palette.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(player.kindRes),
                color = palette.dim,
                fontSize = 11.sp
            )
        }
    }
}

/** The real progress: the bar, the steps (done, now, next), the time, the last line of the log and a tip */
@Composable
private fun LoadingSteps(
    modifier: Modifier,
    palette: LoadingPalette,
    progress: Float,
    elapsed: Int,
    timeColor: Color,
    lastSeconds: Int,
    logLine: String,
    tip: String
) {
    val shape = RoundedCornerShape(palette.corner)
    val current = TokitoBoot.stage.ordinal
    val allDone = TokitoBoot.ready
    val labels = listOf(
        R.string.tokito_boot_stage_start,
        R.string.tokito_boot_stage_java,
        R.string.tokito_boot_stage_resources,
        R.string.tokito_boot_stage_textures,
        R.string.tokito_boot_stage_sound
    )
    Column(
        modifier = modifier
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.boot_steps_title),
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.boot_percent, (progress * 100).toInt().coerceIn(0, 100)),
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
        LoadingBar(progress, palette)
        labels.forEachIndexed { index, label ->
            val done = allDone || index < current
            val now = !allDone && index == current
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    modifier = Modifier.width(16.dp),
                    text = if (done) "✓" else if (now) "●" else "○",
                    color = if (done) FpsGreen else if (now) palette.text else palette.text.copy(alpha = 0.35f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(label),
                    color = if (now) palette.text else palette.text.copy(alpha = if (done) 0.75f else 0.4f),
                    fontSize = 13.sp,
                    fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.tokito_boot_time, elapsed, TokitoBoot.TARGET_SECONDS),
                color = timeColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (lastSeconds > 0) {
                Text(
                    text = stringResource(R.string.boot_last_time, lastSeconds),
                    color = palette.dim,
                    fontSize = 12.sp
                )
            }
        }
        if (logLine.isNotBlank()) {
            Text(
                text = logLine,
                color = palette.text.copy(alpha = 0.45f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = tip,
            color = palette.dim,
            fontSize = 12.sp
        )
    }
}

/** A card with a title and lines of "name  value" */
@Composable
private fun InfoCard(
    title: String,
    rows: List<InfoRow>,
    palette: LoadingPalette,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(palette.corner)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    modifier = Modifier.width(88.dp),
                    text = row.label,
                    color = palette.dim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    modifier = Modifier.weight(1f),
                    text = row.value,
                    color = row.color ?: palette.text,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** What is not known yet (the phone is still being read) */
private const val PENDING = "…"

/** The lines of the card of the phone. The colors warn: little free RAM and a hot battery. */
@Composable
private fun phoneRows(phone: TokitoSystemInfo.Phone?, live: TokitoSystemInfo.Live?): List<InfoRow> {
    val rows = mutableListOf<InfoRow>()
    rows += InfoRow(stringResource(R.string.boot_row_model), phone?.model ?: PENDING)
    rows += InfoRow(stringResource(R.string.boot_row_android), phone?.android ?: PENDING)
    rows += InfoRow(stringResource(R.string.boot_row_cpu), phone?.cpu ?: PENDING)
    rows += InfoRow(stringResource(R.string.boot_row_gpu), phone?.gpu ?: PENDING)
    rows += InfoRow(stringResource(R.string.boot_row_driver), phone?.gpuDriver ?: PENDING)

    val ramFree = live?.ramFree ?: 0L
    val ramColor = when {
        ramFree <= 0L -> null
        ramFree < 1_073_741_824L -> FpsRed
        ramFree < 2_147_483_648L -> FpsYellow
        else -> null
    }
    rows += InfoRow(
        stringResource(R.string.boot_row_ram),
        if (phone != null && live != null) {
            stringResource(
                R.string.boot_value_free,
                TokitoSystemInfo.bytes(live.ramFree),
                TokitoSystemInfo.bytes(phone.ramTotal)
            )
        } else {
            PENDING
        },
        ramColor
    )
    rows += InfoRow(
        stringResource(R.string.boot_row_storage),
        if (phone != null) {
            stringResource(
                R.string.boot_value_free,
                TokitoSystemInfo.bytes(phone.storageFree),
                TokitoSystemInfo.bytes(phone.storageTotal)
            )
        } else {
            PENDING
        }
    )

    //the screen and its refresh rate (the rate that is on now, and the highest one that the screen has)
    val hz = (live?.hz ?: 0).takeIf { it > 0 } ?: (phone?.maxHz ?: 0)
    rows += InfoRow(
        stringResource(R.string.boot_row_screen),
        when {
            phone == null || phone.width <= 0 -> if (hz > 0) "$hz Hz" else PENDING
            phone.maxHz > hz && hz > 0 -> stringResource(R.string.boot_value_screen_max, phone.width, phone.height, hz, phone.maxHz)
            else -> stringResource(R.string.boot_value_screen, phone.width, phone.height, hz)
        }
    )

    if (live != null && live.batteryPercent >= 0) {
        val charging = stringResource(R.string.boot_charging)
        val parts = mutableListOf("${live.batteryPercent}%")
        if (live.batteryTemp > 0f) parts += "${Math.round(live.batteryTemp)} °C"
        if (live.charging) parts += charging
        val heat = when {
            live.batteryTemp >= 45f -> FpsRed
            live.batteryTemp >= 40f -> FpsYellow
            else -> null
        }
        rows += InfoRow(stringResource(R.string.boot_row_battery), parts.joinToString(" · "), heat)
    }
    rows += InfoRow(stringResource(R.string.boot_row_root), phone?.root ?: PENDING)
    return rows
}

/** The lines of the card of the game */
@Composable
private fun gameRows(
    game: TokitoSystemInfo.GameFacts?,
    javaText: String,
    player: TokitoSystemInfo.Player?
): List<InfoRow> {
    val rows = mutableListOf<InfoRow>()
    if (game != null && game.minecraft.isNotBlank()) {
        rows += InfoRow(stringResource(R.string.boot_row_minecraft), game.minecraft)
    }
    rows += InfoRow(stringResource(R.string.boot_row_java), javaText.ifBlank { PENDING })
    if (game != null) {
        rows += InfoRow(stringResource(R.string.boot_row_renderer), game.renderer.ifBlank { "—" })
        rows += InfoRow(stringResource(R.string.boot_row_vkdriver), game.vulkanDriver.ifBlank { "—" })
        if (game.ramMb > 0) {
            rows += InfoRow(stringResource(R.string.boot_row_gamemem), stringResource(R.string.boot_value_mb, game.ramMb))
        }
        rows += InfoRow(stringResource(R.string.boot_row_mods), game.mods.toString())
    }
    if (player != null) {
        rows += InfoRow(stringResource(R.string.boot_row_account), stringResource(player.kindRes))
    }
    return rows
}
