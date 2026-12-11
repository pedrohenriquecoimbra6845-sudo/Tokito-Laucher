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
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R

/** Where the files of the Nucleo mod are (the releases of the project on GitHub) */
private const val NUCLEO_DOWNLOADS = "https://github.com/pedrohenriquecoimbra6845-sudo/Tokito-Laucher/releases/tag/nucleo-latest"

/**
 * A launcher that the Nucleo knows. The badge (letters on a color) is drawn by the Plag Launcher when there is no
 * real icon: it is never presented as the official logo.
 */
private class KnownLauncher(
    val name: String,
    val letters: String,
    val color: Color,
    val packages: List<String> = emptyList()
)

private val PHONE_LAUNCHERS = listOf(
    KnownLauncher("Plag Launcher", "P", Color(0xFF3A3A42), listOf("com.plag.launcher", "com.plag.launcher.debug")),
    KnownLauncher("Tokito Launcher", "T", Color(0xFF8E4A9E), listOf(
        "com.tokito.laucher", "com.tokito.laucher.debug", "com.tokito.laucher.preview", "com.tokito.laucher.preview.debug"
    )),
    KnownLauncher("PojavLauncher", "Pj", Color(0xFF3F7D3A), listOf("net.kdt.pojavlaunch", "net.kdt.pojavlaunch.debug")),
    KnownLauncher("Zalith Launcher", "Z", Color(0xFF2E6FB7), listOf("com.movtery.zalithlauncher", "com.movtery.zalithlauncher.debug")),
    KnownLauncher("Fold Craft Launcher", "FCL", Color(0xFFB5651D), listOf("com.tungsten.fcl")),
    KnownLauncher("MojoLauncher", "Mj", Color(0xFF7A4B2A), listOf("git.artdeell.mojo"))
)

private val PC_LAUNCHERS = listOf(
    KnownLauncher("Minecraft Launcher", "MC", Color(0xFF3F8F3A)),
    KnownLauncher("Prism Launcher", "Pr", Color(0xFF7B4FC9)),
    KnownLauncher("MultiMC", "MM", Color(0xFFC77A1E)),
    KnownLauncher("PolyMC", "Po", Color(0xFF4E7FA8)),
    KnownLauncher("ATLauncher", "AT", Color(0xFFB53C3C)),
    KnownLauncher("GDLauncher", "GD", Color(0xFF2F6FD0)),
    KnownLauncher("CurseForge", "CF", Color(0xFFE0642C)),
    KnownLauncher("Modrinth App", "Mr", Color(0xFF1FA55A)),
    KnownLauncher("TLauncher", "TL", Color(0xFF5E6B78)),
    KnownLauncher("SKLauncher", "SK", Color(0xFF8A5A2B)),
    KnownLauncher("HMCL", "HM", Color(0xFF3B8B8B)),
    KnownLauncher("PCL", "PCL", Color(0xFF2D5FA8)),
    KnownLauncher("Lunar Client", "LC", Color(0xFF3563C9)),
    KnownLauncher("Badlion Client", "BC", Color(0xFF2A3A55)),
    KnownLauncher("Feather Client", "Fe", Color(0xFF3C9C8A))
)

/** What was found of one launcher on this phone */
private class FoundLauncher(
    val known: KnownLauncher,
    /** null: not installed */
    val version: String?,
    val icon: ImageBitmap?,
    val inUse: Boolean
)

/**
 * Plag Launcher: the Nucleo window of the home screen. It lists the launchers that are installed on this phone with
 * their real icons (the system gives them), the launchers of the PC (found only inside the game by the Nucleo mod,
 * so here they are just a list) and where the files of the mod are.
 */
@Composable
fun TokitoNucleoDialog(
    onOpenLink: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val found = remember { findOnPhone(context) }

    SimpleAlertDialog(
        title = stringResource(R.string.tokito_main_item_nucleo),
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.nucleo_intro),
                    style = MaterialTheme.typography.bodySmall
                )
                SectionLabel(stringResource(R.string.nucleo_phone))
                found.forEach { item ->
                    LauncherRow(item)
                }
                SectionLabel(stringResource(R.string.nucleo_pc))
                PC_LAUNCHERS.chunked(3).forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        line.forEach { launcher ->
                            PcBadge(launcher, Modifier.weight(1f))
                        }
                        //keeps the last line with the same width of the others
                        repeat(3 - line.size) {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.nucleo_pc_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SectionLabel(stringResource(R.string.nucleo_mod_title))
                Text(
                    text = stringResource(R.string.nucleo_mod_body),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmText = stringResource(R.string.tokito_whatsnew_close),
        dismissText = stringResource(R.string.nucleo_open_downloads),
        onConfirm = onDismiss,
        onCancel = { onOpenLink(NUCLEO_DOWNLOADS) },
        onDismissRequest = onDismiss
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        modifier = Modifier.padding(top = 4.dp),
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun LauncherRow(item: FoundLauncher) {
    val installed = item.version != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (installed) 1f else 0.55f)
            .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (item.icon != null) {
            Image(
                bitmap = item.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(PlagCorners.of(10.dp)))
            )
        } else {
            LetterBadge(item.known, 40.dp)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.known.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    !installed -> stringResource(R.string.nucleo_not_installed)
                    item.version.isNullOrBlank() -> stringResource(R.string.nucleo_installed_plain)
                    else -> stringResource(R.string.nucleo_installed, item.version)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (item.inUse) {
            Text(
                text = stringResource(R.string.nucleo_in_use),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PcBadge(launcher: KnownLauncher, modifier: Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        LetterBadge(launcher, 46.dp)
        Text(
            text = launcher.name,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The letters of the launcher on its color (used when there is no real icon) */
@Composable
private fun LetterBadge(launcher: KnownLauncher, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 4))
            .background(launcher.color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = launcher.letters,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/** Asks the system which launchers are installed (the real icons and versions come from it) */
@Suppress("DEPRECATION")
private fun findOnPhone(context: Context): List<FoundLauncher> {
    val manager = context.packageManager
    return PHONE_LAUNCHERS.map { known ->
        val packageName = known.packages.firstOrNull { name ->
            try {
                manager.getPackageInfo(name, 0)
                true
            } catch (e: PackageManager.NameNotFoundException) {
                false
            } catch (e: Exception) {
                false
            }
        }
        if (packageName == null) {
            FoundLauncher(known, null, null, false)
        } else {
            val version = try {
                manager.getPackageInfo(packageName, 0).versionName.orEmpty()
            } catch (e: Exception) {
                ""
            }
            val icon = try {
                manager.getApplicationIcon(packageName).toImageBitmap(96)
            } catch (e: Exception) {
                null
            }
            FoundLauncher(known, version, icon, packageName == context.packageName)
        }
    }
}

private fun Drawable.toImageBitmap(size: Int): ImageBitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    setBounds(0, 0, size, size)
    draw(canvas)
    return bitmap.asImageBitmap()
}
