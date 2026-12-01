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

package com.movtery.zalithlauncher.ui.screens.game.elements

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.launch.FpsGovernorState
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.FpsDisplayMode
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.tokito.TokitoRestart
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.components.FpsGreen
import com.movtery.zalithlauncher.ui.components.FpsRed
import com.movtery.zalithlauncher.ui.components.FpsYellow
import com.movtery.zalithlauncher.ui.components.MenuListLayout
import com.movtery.zalithlauncher.ui.components.MenuSliderLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.components.SyncHzRow
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.ensureCustomResolutionInitialized
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel

/*
 * Tokito Launcher: the pages of the game menu that are made of the settings the old two-sided menu had, now separated
 * by category: Game, Performance, Screen and Controls. Each page uses the whole width (two columns) because the menu is
 * a wide panel at the bottom of the screen.
 */

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.padding(start = 2.dp, top = 2.dp),
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

/** A small rounded button with an icon on top and its name below */
@Composable
private fun ActionTile(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg = if (danger) cs.errorContainer.copy(alpha = 0.75f) else cs.surfaceVariant.copy(alpha = 0.55f)
    val fg = if (danger) cs.onErrorContainer else cs.onSurfaceVariant
    Column(
        modifier = modifier
            .width(108.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            modifier = Modifier.size(24.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = fg
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}

/** The tab chips of the menu and the sub tabs of the controls: icon and name in a rounded pill */
@Composable
internal fun PillChip(
    selected: Boolean,
    iconRes: Int,
    text: String,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primaryContainer else cs.surfaceVariant.copy(alpha = if (compact) 0.35f else 0.5f),
        label = "pillBg"
    )
    val fg by animateColorAsState(
        if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        label = "pillFg"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 13.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            modifier = Modifier.size(if (compact) 15.dp else 17.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = fg
        )
        Text(
            text = text,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1
        )
        if (badge > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(cs.error)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badge > 99) "99+" else badge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onError
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------------------------------------- Game

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TokitoGamePage(
    enableTerracotta: Boolean,
    onOpenTerracottaMenu: () -> Unit,
    onSwitchLog: () -> Unit,
    onInputMethod: () -> Unit,
    onSendKeycode: () -> Unit,
    onForceClose: () -> Unit,
    onShowToast: (AndroidStringText, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1.4f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle(stringResource(R.string.game_section_actions))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionTile(R.drawable.ic_tk_keyboard, stringResource(R.string.game_menu_option_input_method), onClick = onInputMethod)
                ActionTile(R.drawable.ic_tk_key, stringResource(R.string.game_menu_option_send_keycode), onClick = onSendKeycode)
                ActionTile(R.drawable.ic_list_alt_check_outlined, stringResource(R.string.game_menu_option_switch_log), onClick = onSwitchLog)
                if (enableTerracotta) {
                    ActionTile(R.drawable.ic_link, stringResource(R.string.terracotta_menu), onClick = onOpenTerracottaMenu)
                }
                ActionTile(
                    R.drawable.ic_refresh,
                    stringResource(R.string.game_action_restart),
                    onClick = { TokitoRestart.ask(TokitoRestart.Reason.MENU) }
                )
                ActionTile(R.drawable.ic_tk_power, stringResource(R.string.game_button_force_close), danger = true, onClick = onForceClose)
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle(stringResource(R.string.game_section_ball))
            //开启菜单悬浮窗
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.game_menu_option_show_menu),
                switch = AllSettings.showMenuBall.state,
                onSwitch = { value ->
                    AllSettings.showMenuBall.save(value)
                    if (!value) {
                        onShowToast(
                            androidText(R.string.game_menu_option_show_menu_hided),
                            Toast.LENGTH_LONG
                        )
                    }
                },
                color = color,
                contentColor = contentColor,
            )
            //菜单悬浮窗不透明度
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.game_menu_option_menu_ball_opacity),
                value = AllSettings.menuBallOpacity.state,
                valueRange = AllSettings.menuBallOpacity.floatRange,
                onValueChange = { value ->
                    AllSettings.menuBallOpacity.updateState(value)
                },
                onValueChangeFinished = { value ->
                    AllSettings.menuBallOpacity.save(value)
                },
                suffix = "%",
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showMenuBall.state
            )
        }
    }
}

// ----------------------------------------------------------------------------------------------------- Performance

@Composable
internal fun TokitoPerformancePage(modifier: Modifier = Modifier) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    val mode = AllSettings.launcherOptimizationMode.state
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1.3f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle(stringResource(R.string.tokito_sheet_modes))
            //the modes as cards, two in each row
            OptimizationMode.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { entry ->
                        ModeCard(
                            modifier = Modifier.weight(1f),
                            mode = entry,
                            selected = entry == mode,
                            onClick = { AllSettings.launcherOptimizationMode.save(entry) }
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
            Text(
                text = stringResource(mode.descRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LiveStatus(mode)
            SyncHzRow()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle(stringResource(R.string.game_section_overlay))
            //帧率显示
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.game_menu_option_switch_fps),
                switch = AllSettings.showFPS.state,
                onSwitch = { AllSettings.showFPS.save(it) },
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showMenuBall.state
            )
            //帧率显示模式
            MenuListLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.game_menu_option_fps_display_mode),
                items = FpsDisplayMode.entries,
                currentItem = AllSettings.fpsDisplayMode.state,
                onItemChange = { entry ->
                    AllSettings.fpsDisplayMode.save(entry)
                },
                getItemText = { stringResource(it.nameRes) },
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showMenuBall.state && AllSettings.showFPS.state
            )
            //内存显示
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.game_menu_option_switch_memory),
                switch = AllSettings.showMemory.state,
                onSwitch = { AllSettings.showMemory.save(it) },
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showMenuBall.state
            )
            SectionTitle(stringResource(R.string.game_section_refresh))
            //请求最高刷新率
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.settings_renderer_max_refresh_rate_title),
                switch = AllSettings.requestMaxRefreshRate.state,
                onSwitch = { AllSettings.requestMaxRefreshRate.save(it) },
                color = color,
                contentColor = contentColor,
            )
        }
    }
}

@Composable
private fun ModeCard(
    mode: OptimizationMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.5f),
        label = "modeBg"
    )
    val fg by animateColorAsState(
        if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        label = "modeFg"
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (selected) cs.primary else fg.copy(alpha = 0.3f))
        )
        Text(
            text = stringResource(mode.chipRes),
            style = MaterialTheme.typography.titleSmall,
            color = fg,
            maxLines = 1
        )
    }
}

/** What the governor is doing now: the FPS limit, the screen Hz and the heat (with a colored dot) */
@Composable
private fun LiveStatus(mode: OptimizationMode) {
    if (!mode.isActive) {
        Text(
            text = stringResource(R.string.perf_status_off),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val heat = FpsGovernorState.heat
    val heatName = stringResource(
        when (heat) {
            0 -> R.string.tokito_heat_0
            1 -> R.string.tokito_heat_1
            2 -> R.string.tokito_heat_2
            3 -> R.string.tokito_heat_3
            else -> R.string.tokito_heat_4
        }
    )
    val heatColor = when {
        heat <= 1 -> FpsGreen
        heat == 2 -> FpsYellow
        else -> FpsRed
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatPill(Modifier.weight(1f), stringResource(R.string.perf_stat_fps), FpsGovernorState.targetFps.toString())
        StatPill(Modifier.weight(1f), stringResource(R.string.perf_stat_hz), FpsGovernorState.displayHz.toString() + " Hz")
        StatPill(Modifier.weight(1.2f), stringResource(R.string.perf_stat_heat), heatName, heatColor)
    }
    if (FpsGovernorState.danger) {
        Text(
            text = stringResource(R.string.tokito_danger_toast),
            style = MaterialTheme.typography.labelMedium,
            color = FpsRed
        )
    }
}

@Composable
private fun StatPill(
    modifier: Modifier,
    label: String,
    value: String,
    dot: Color? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dot != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dot)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

// ----------------------------------------------------------------------------------------------------------- Screen

@Composable
internal fun TokitoScreenPage(
    onRefreshWindowSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val color = cardColor(false)
    val contentColor = onCardColor()
    val rule = AllSettings.resolutionRule.state
    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SectionTitle(stringResource(R.string.game_section_resolution))
            // 分辨率规则
            MenuListLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.settings_renderer_resolution_rule_title),
                items = ResolutionRule.entries,
                currentItem = rule,
                onItemChange = { entry ->
                    AllSettings.resolutionRule.save(entry)
                    // 自定义分辨率尚未初始化时，以屏幕真实宽高填充
                    if (entry == ResolutionRule.CUSTOM) {
                        ensureCustomResolutionInitialized(context)
                    }
                    onRefreshWindowSize()
                },
                getItemText = { stringResource(it.nameRes) },
                color = color,
                contentColor = contentColor,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (rule) {
                // 百分比分辨率
                ResolutionRule.PERCENTAGE -> {
                    SectionTitle(stringResource(R.string.game_section_scale))
                    MenuSliderLayout(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.settings_renderer_resolution_scale_title),
                        value = AllSettings.resolutionRatio.state,
                        valueRange = AllSettings.resolutionRatio.floatRange,
                        onValueChange = { value ->
                            AllSettings.resolutionRatio.updateState(value)
                        },
                        onValueChangeFinished = { value ->
                            AllSettings.resolutionRatio.save(value)
                            onRefreshWindowSize()
                        },
                        suffix = "%",
                        color = color,
                        contentColor = contentColor,
                    )
                }
                // 自定义分辨率
                ResolutionRule.CUSTOM -> {
                    SectionTitle(stringResource(R.string.game_section_custom_size))
                    CustomResolutionContent(onValueCommitted = onRefreshWindowSize)
                }
                else -> {
                    Text(
                        modifier = Modifier.padding(top = 6.dp),
                        text = stringResource(R.string.game_screen_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// --------------------------------------------------------------------------------------------------------- Controls

/** Mouse, gamepad, gestures and gyroscope: one chip each (the old tabs of the left side) */
@Composable
internal fun TokitoControlsPage(
    gamepadViewModel: GamepadViewModel,
    closeScreen: () -> Unit,
    onInputMethod: () -> Unit,
    onSendKeycode: () -> Unit,
    onReplacementControl: () -> Unit,
    onEditLayout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sub by remember { mutableIntStateOf(0) }
    val subs = remember {
        listOf(
            R.string.game_tab_overview to R.drawable.ic_dashboard_filled,
            R.string.game_tab_mouse to R.drawable.ic_mouse_filled,
            R.string.game_tab_gamepad to R.drawable.ic_sports_esports_filled,
            R.string.game_tab_gesture to R.drawable.ic_touch_app_filled,
            R.string.game_tab_gyroscope to R.drawable.ic_mobile_rotate_filled
        )
    }
    Column(modifier = modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(subs) { index, (label, icon) ->
                PillChip(
                    selected = sub == index,
                    iconRes = icon,
                    text = stringResource(label),
                    compact = true,
                    onClick = { sub = index }
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (sub) {
                0 -> ControlOverview(
                    modifier = Modifier.fillMaxSize(),
                    closeScreen = closeScreen,
                    onInputMethod = onInputMethod,
                    onSendKeycode = onSendKeycode,
                    onReplacementControl = onReplacementControl,
                    onEditLayout = onEditLayout
                )
                1 -> ControlMouse(modifier = Modifier.fillMaxSize())
                2 -> ControlGamepad(
                    modifier = Modifier.fillMaxSize(),
                    gamepadViewModel = gamepadViewModel
                )
                3 -> ControlGesture(modifier = Modifier.fillMaxSize())
                else -> ControlGyroscope(modifier = Modifier.fillMaxSize())
            }
        }
    }
}
