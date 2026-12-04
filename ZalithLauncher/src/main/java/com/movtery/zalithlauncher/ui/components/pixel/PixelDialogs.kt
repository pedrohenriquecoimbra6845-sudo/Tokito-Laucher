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

package com.movtery.zalithlauncher.ui.components.pixel

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor

/*
 * Tokito Launcher: the dialogs in pixel art (the look of the window "Mudar mini wallpaper"). The switch is in
 * Settings > Launcher ("Estilo pixel nos dialogos"). With it off every dialog is the normal Material one.
 */

/** Whether the dialogs are drawn in pixel art */
@Composable
fun pixelDialogsOn(): Boolean = AllSettings.pixelDialogs.state

/** The Material colors that the content of a pixel dialog sees (dark, with the accent of the chosen theme) */
private fun pixelColorScheme(p: PixelPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentDark,
    onPrimaryContainer = Color.White,
    secondary = PixelColors.Cyan,
    onSecondary = p.night,
    secondaryContainer = p.secondDark,
    onSecondaryContainer = p.text,
    tertiary = PixelColors.Yellow,
    onTertiary = p.night,
    background = p.panel,
    onBackground = p.text,
    surface = p.panel,
    onSurface = p.text,
    surfaceVariant = p.panelAlt,
    onSurfaceVariant = p.textDim,
    outline = p.second,
    outlineVariant = p.line,
    error = PixelColors.Red,
    onError = Color.White,
    errorContainer = Color(0xFF7A1D22),
    onErrorContainer = Color(0xFFFFD9DA),
    surfaceContainerLowest = p.night,
    surfaceContainerLow = p.well,
    surfaceContainer = p.panelAlt,
    surfaceContainerHigh = lerp(p.panelAlt, p.line, 0.30f),
    surfaceContainerHighest = lerp(p.panelAlt, p.line, 0.55f),
    //cardColor() of the launcher is surfaceBright: the old dialogs get the panel of the pixel dialogs
    surfaceBright = p.panel,
    surfaceDim = p.night
)

/** Square corners everywhere inside a pixel dialog (buttons, fields, cards, surfaces) */
private val PixelShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

/** The titles and the labels of the buttons are in the pixel font; the body text stays readable */
@Composable
private fun pixelTypography(): Typography {
    val base = MaterialTheme.typography
    val normal = pixelTextStyle(PixelTextSize.NORMAL, Color.Unspecified)
    val small = pixelTextStyle(PixelTextSize.SMALL, Color.Unspecified)
    val micro = pixelTextStyle(PixelTextSize.MICRO, Color.Unspecified)
    return remember(base, normal, small, micro) {
        base.copy(
            titleLarge = normal,
            titleMedium = normal,
            titleSmall = small,
            labelLarge = small,
            labelMedium = small,
            labelSmall = micro
        )
    }
}

/** Everything inside gets the dark pixel colors (a dialog is dark in every theme of the launcher) */
@Composable
fun PixelTheme(content: @Composable () -> Unit) {
    val palette = PixelState.palette
    val scheme = remember(palette) { pixelColorScheme(palette) }
    MaterialTheme(
        colorScheme = scheme,
        typography = pixelTypography(),
        shapes = PixelShapes
    ) {
        CompositionLocalProvider(LocalContentColor provides PixelColors.Text, content = content)
    }
}

/** The bar on top of a pixel dialog: pink with scan lines, a heart on each side of the title and a red close button */
@Composable
private fun PixelTitleBar(onClose: (() -> Unit)?, title: @Composable () -> Unit) {
    val p = pixelUnit()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val pf = p.toFloat()
                drawRect(PixelColors.Pink, Offset.Zero, size)
                var y = pf
                while (y < size.height) {
                    drawRect(Color(0x26000000), Offset(0f, y), Size(size.width, pf))
                    y += 2 * pf
                }
                drawRect(PixelColors.PinkLight, Offset.Zero, Size(size.width, pf))
                drawRect(PixelColors.PinkDark, Offset(0f, size.height - pf), Size(size.width, pf))
            }
            .padding(horizontal = pxDp(4 * p), vertical = pxDp(3 * p)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pxDp(3 * p))
    ) {
        PixelSpriteIcon(PixelSprites.Heart)
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { title() }
        PixelSpriteIcon(PixelSprites.Heart)
        if (onClose != null) PixelCloseButton(onClick = onClose)
    }
}

@Composable
private fun PixelDialogShell(
    onDismiss: () -> Unit,
    maxWidth: Dp,
    caption: String?,
    dismissOnOutside: Boolean,
    onClose: (() -> Unit)?,
    scroll: Boolean,
    title: @Composable () -> Unit,
    backPress: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = backPress, usePlatformDefaultWidth = false)
    ) {
        PixelTheme {
            val p = pixelUnit()
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(dismissOnOutside) {
                        if (dismissOnOutside) detectTapGestures { onDismiss() }
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                PixelSparkles(modifier = Modifier.matchParentSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelPanel(
                        modifier = Modifier
                            .widthIn(max = maxWidth)
                            .fillMaxWidth()
                            .heightIn(max = maxHeight - (if (caption != null) 34.dp else 0.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { },
                        checker = true
                    ) {
                        Column {
                            PixelTitleBar(onClose = onClose, title = title)
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                    .padding(horizontal = pxDp(5 * p), vertical = pxDp(4 * p)),
                                content = content
                            )
                        }
                    }
                    if (caption != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        PixelText(
                            text = caption,
                            color = PixelColors.Yellow,
                            size = PixelTextSize.SMALL,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * A pixel dialog with free content: the title bar, the content (it scrolls when it does not fit) and, under the
 * window, an optional yellow line ([caption]). Used by "Mudar mini wallpaper" and the other windows of the launcher.
 */
@Composable
fun PixelDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    caption: String? = null,
    maxWidth: Dp = 720.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    PixelDialogShell(
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        caption = caption,
        dismissOnOutside = true,
        onClose = onDismiss,
        scroll = true,
        title = {
            PixelText(
                text = title,
                color = PixelColors.OnPink,
                size = PixelTextSize.NORMAL,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        },
        content = content
    )
}

/**
 * The same slots as the Material `AlertDialog`: with the pixel style on it is a pixel dialog (the title goes in the
 * bar, the buttons at the end), otherwise it is the normal dialog. The old dialogs of the launcher use this.
 */
@Composable
fun TokitoAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    if (!pixelDialogsOn()) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            title = title,
            text = text,
            properties = properties
        )
        return
    }
    PixelDialogShell(
        onDismiss = onDismissRequest,
        maxWidth = 460.dp,
        caption = null,
        dismissOnOutside = properties.dismissOnClickOutside,
        onClose = null,
        scroll = false,
        backPress = properties.dismissOnBackPress,
        title = { title?.invoke() },
        content = {
            if (text != null) {
                Box(modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()) { text() }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    )
}

/**
 * The surface of a dialog that has its own window and layout (edit, list, progress...): a pixel panel, or the normal
 * Material surface when the pixel style is off.
 */
@Composable
fun DialogSurface(
    modifier: Modifier = Modifier,
    shadowElevation: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    if (pixelDialogsOn()) {
        PixelTheme {
            PixelPanel(modifier = modifier, checker = true) { content() }
        }
    } else {
        Surface(
            modifier = modifier,
            shape = MaterialTheme.shapes.extraLarge,
            color = cardColor(false),
            contentColor = onCardColor(),
            shadowElevation = shadowElevation,
            content = content
        )
    }
}

/**
 * The button of a dialog. [primary] is the "do it" button (green with a check in pixel art, the filled Material
 * button), the other one is the "give up" button (red with a cross, the tonal Material button).
 */
@Composable
fun TokitoDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    if (pixelDialogsOn()) {
        PixelButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            tone = if (primary) PixelTones.Green else PixelTones.Red,
            icon = if (primary) PixelSprites.Check else PixelSprites.Close,
            enabled = enabled
        )
    } else if (primary) {
        Button(onClick = onClick, modifier = modifier, enabled = enabled) {
            MarqueeText(text = text)
        }
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier, enabled = enabled) {
            MarqueeText(text = text)
        }
    }
}

/**
 * Plag Launcher: the `Dialog` window of the old screens. Everything inside gets the pixel colors, the pixel font and
 * square corners when the pixel style is on (the files import it as `Dialog`), and it is the normal window when off.
 */
@Composable
fun PixelAwareDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        if (pixelDialogsOn()) PixelTheme(content) else content()
    }
}
