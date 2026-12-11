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

package com.movtery.zalithlauncher.ui.components

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.tokito.StatsSnapshot
import com.movtery.zalithlauncher.tokito.TokitoStats
import java.text.DateFormat
import java.util.Date

/**
 * Plag Launcher: the Statistics window of the home screen. The numbers are real (see [TokitoStats]) and stay on
 * this phone. The second button erases them (it asks to be tapped twice).
 */
@Composable
fun TokitoStatsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val stats = remember(refresh) { TokitoStats.snapshot() }
    val none = stringResource(R.string.stats_none)

    SimpleAlertDialog(
        title = stringResource(R.string.stats_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsRow(
                    stringResource(R.string.stats_played), timeText(context, stats.playedMs, none),
                    stringResource(R.string.stats_launches), stats.launches.toString()
                )
                StatsRow(
                    stringResource(R.string.stats_longest), timeText(context, stats.longestMs, none),
                    stringResource(R.string.stats_last_version), stats.lastVersion.ifBlank { none }
                )
                StatsRow(
                    stringResource(R.string.stats_fps_avg), if (stats.avgFps > 0) stats.avgFps.toString() else none,
                    stringResource(R.string.stats_fps_best), if (stats.bestFps > 0) stats.bestFps.toString() else none
                )
                StatsRow(
                    stringResource(R.string.stats_since), dateText(stats, none),
                    stringResource(R.string.stats_last_when), lastText(stats, none)
                )
                Text(
                    text = stringResource(R.string.stats_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmText = stringResource(R.string.tokito_whatsnew_close),
        dismissText = stringResource(if (confirmReset) R.string.stats_reset_confirm else R.string.stats_reset),
        onConfirm = onDismiss,
        onCancel = {
            if (confirmReset) {
                TokitoStats.reset()
                confirmReset = false
                refresh += 1
            } else {
                confirmReset = true
            }
        },
        onDismissRequest = onDismiss
    )
}

@Composable
private fun StatsRow(labelA: String, valueA: String, labelB: String, valueB: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatCard(labelA, valueA, Modifier.weight(1f))
        StatCard(labelB, valueB, Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2
        )
    }
}

private fun timeText(context: Context, ms: Long, none: String): String {
    val minutes = ms / 60_000L
    return when {
        ms <= 0L -> none
        minutes >= 60L -> context.getString(R.string.stats_time_hm, minutes / 60L, minutes % 60L)
        else -> context.getString(R.string.stats_time_m, minutes)
    }
}

private fun dateText(stats: StatsSnapshot, none: String): String =
    if (stats.firstMs <= 0L) none else DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(stats.firstMs))

private fun lastText(stats: StatsSnapshot, none: String): String =
    if (stats.lastMs <= 0L) {
        none
    } else {
        DateUtils.getRelativeTimeSpanString(stats.lastMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }
