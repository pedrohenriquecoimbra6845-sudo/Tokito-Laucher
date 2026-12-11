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
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.PlagBooster
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import kotlinx.coroutines.launch
import java.util.Locale

/** "1.9 GB" or "812 MB" */
private fun mbText(mb: Int): String =
    if (mb >= 1024) String.format(Locale.getDefault(), "%.1f GB", mb / 1024f) else "$mb MB"

@Composable
private fun thermalText(status: Int): String = stringResource(
    when (status) {
        0 -> R.string.plag_thermal_none
        1 -> R.string.plag_thermal_light
        2 -> R.string.plag_thermal_moderate
        3 -> R.string.plag_thermal_severe
        4 -> R.string.plag_thermal_critical
        5 -> R.string.plag_thermal_emergency
        6 -> R.string.plag_thermal_shutdown
        else -> R.string.plag_thermal_unknown
    }
)

/**
 * Plag Launcher: the Plag Booster card of the Performance category. It shows when it was used last and how much
 * memory it freed, and opens [PlagBoosterDialog].
 */
@Composable
fun PlagBoosterCard(
    modifier: Modifier = Modifier,
    position: CardPosition = CardPosition.Single
) {
    var showDialog by remember { mutableStateOf(false) }
    val last = AllSettings.plagBoosterLast.state
    val freed = AllSettings.plagBoosterFreedMb.state

    SettingsCard(
        modifier = modifier,
        position = position,
        onClick = { showDialog = true }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.size(28.dp),
                    painter = painterResource(R.drawable.ic_tk_speed),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.plag_booster_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val summary = if (last <= 0L) {
                    stringResource(R.string.plag_booster_summary_never)
                } else {
                    val ago = DateUtils.getRelativeTimeSpanString(
                        last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                    ).toString()
                    stringResource(R.string.plag_booster_summary_last, ago, mbText(freed))
                }
                Text(
                    modifier = Modifier.alpha(0.75f),
                    text = summary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Button(shape = PlagCorners.buttonShape, onClick = { showDialog = true }) {
                Text(stringResource(R.string.plag_booster_button))
            }
        }
    }

    if (showDialog) PlagBoosterDialog(onDismiss = { showDialog = false })
}

/**
 * Plag Launcher: the window of the Plag Booster. Before: what the phone is like now. While it works: a progress
 * circle. After: the real numbers (free memory before and after, apps asked to close), what was done and what
 * could not be done, with a button to undo the settings that it changed.
 */
@Composable
fun PlagBoosterDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<PlagBooster.Report?>(null) }
    var canUndo by remember { mutableStateOf(PlagBooster.canUndo()) }
    val now = remember(report) { PlagBooster.snapshot(context) }

    fun start() {
        if (running) return
        running = true
        scope.launch {
            report = PlagBooster.run(context)
            canUndo = PlagBooster.canUndo()
            running = false
        }
    }

    val result = report
    SimpleAlertDialog(
        title = stringResource(R.string.plag_booster_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    running -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        Text(stringResource(R.string.plag_booster_running), style = MaterialTheme.typography.bodyMedium)
                    }
                    result == null -> {
                        Text(
                            text = stringResource(R.string.plag_booster_intro),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        SnapshotRows(now)
                    }
                    else -> ReportRows(result)
                }
            }
        },
        confirmText = if (result == null) stringResource(R.string.plag_booster_run) else stringResource(R.string.plag_booster_close),
        dismissText = if (result != null && canUndo) stringResource(R.string.plag_booster_undo) else stringResource(R.string.plag_booster_close),
        onConfirm = {
            if (result == null) start() else onDismiss()
        },
        onCancel = {
            if (result != null && canUndo) {
                PlagBooster.undo()
                canUndo = false
            } else {
                onDismiss()
            }
        },
        onDismissRequest = { if (!running) onDismiss() }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            modifier = Modifier.weight(0.45f),
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            modifier = Modifier.weight(0.55f),
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SnapshotRows(snapshot: PlagBooster.Snapshot) {
    InfoRow(
        label = stringResource(R.string.plag_booster_ram),
        value = stringResource(
            R.string.plag_booster_ram_value,
            mbText(snapshot.availMb), mbText(snapshot.totalMb), snapshot.usedPercent
        )
    )
    InfoRow(
        label = stringResource(R.string.plag_booster_temp),
        value = snapshot.batteryTempC?.let {
            stringResource(R.string.plag_booster_temp_value, String.format(Locale.getDefault(), "%.1f", it))
        } ?: stringResource(R.string.plag_booster_unknown)
    )
    InfoRow(
        label = stringResource(R.string.plag_booster_thermal),
        value = thermalText(snapshot.thermalStatus)
    )
    InfoRow(
        label = stringResource(R.string.plag_booster_focus),
        value = stringResource(
            if (snapshot.hot) R.string.plag_booster_focus_cool else R.string.plag_booster_focus_perf
        )
    )
}

@Composable
private fun ReportRows(report: PlagBooster.Report) {
    Text(
        text = stringResource(R.string.plag_booster_result_ram, mbText(report.before.availMb), mbText(report.after.availMb)),
        style = MaterialTheme.typography.titleSmall
    )
    Text(
        text = if (report.freedMb >= 20) {
            stringResource(R.string.plag_booster_result_freed, mbText(report.freedMb))
        } else {
            stringResource(R.string.plag_booster_result_no_change)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
        text = stringResource(R.string.plag_booster_result_apps, report.closedApps),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    HorizontalDivider()
    SnapshotRows(report.after)
    HorizontalDivider()
    Text(
        text = stringResource(R.string.plag_booster_applied),
        style = MaterialTheme.typography.labelLarge
    )
    report.applied.forEach { res ->
        Text(text = "✓  " + stringResource(res), style = MaterialTheme.typography.bodySmall)
    }
    Text(
        text = stringResource(R.string.plag_booster_notes),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 4.dp)
    )
    (report.notes + R.string.plag_booster_note_honest).forEach { res ->
        Text(
            text = "•  " + stringResource(res),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
