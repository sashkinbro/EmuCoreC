// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.sbro.emucorec.ui.settings

import com.sbro.emucorec.ui.common.tvFocusGroup
import com.sbro.emucorec.ui.common.tvChosen
import com.sbro.emucorec.ui.common.SliderFocus
import com.sbro.emucorec.ui.common.sliderGroup
import com.sbro.emucorec.ui.common.sliderHelp
import com.sbro.emucorec.core.LocalTvUiEnvironment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.SwapHoriz
import com.sbro.emucorec.ui.theme.style.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sbro.emucorec.R
import com.sbro.emucorec.core.GamepadStickTuning
import com.sbro.emucorec.core.PadRemapKeys
import com.sbro.emucorec.core.PadRemapProfile
import com.sbro.emucorec.core.Ps3CoreConfig
import com.sbro.emucorec.core.TouchFeelConfig
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.ui.common.AppAlertDialog
import com.sbro.emucorec.ui.common.TitleWithHelp
import com.sbro.emucorec.ui.common.SyncedSlider
import com.sbro.emucorec.ui.common.appFilterChipColors
import com.sbro.emucorec.ui.common.appSliderColors
import com.sbro.emucorec.ui.theme.neon.neonChipShape
import com.sbro.emucorec.ui.theme.neon.neonShape
import com.sbro.emucorec.ui.theme.style.FilterChip
import com.sbro.emucorec.ui.theme.style.Surface
import com.sbro.emucorec.ui.theme.style.TextButton
import kotlin.math.roundToInt

/**
 * The row look of the screen hosting the shared control sections: Settings and the per-game
 * manager each draw their own rows, while the sections below decide what is shown.
 */
internal interface ControlSettingRows {
    @Composable
    fun Toggle(
        title: String,
        description: String,
        checked: Boolean,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Boolean) -> Unit
    )

    @Composable
    fun Slider(
        title: String,
        description: String,
        valueText: String,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        steps: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Float) -> Unit
    )

    @Composable
    fun Choice(
        title: String,
        description: String,
        options: List<Pair<Int, String>>,
        selected: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onSelect: (Int) -> Unit
    )

    @Composable
    fun Action(title: String, description: String, onClick: () -> Unit)
}

/** Settings → Controls rows. */
internal object SettingsControlRows : ControlSettingRows {
    @Composable
    override fun Toggle(
        title: String,
        description: String,
        checked: Boolean,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Boolean) -> Unit
    ) = SettingToggleRow(
        title = title,
        description = description,
        checked = checked,
        onCheckedChange = onChange,
        onResetDefault = onReset,
        enabled = enabled
    )

    @Composable
    override fun Slider(
        title: String,
        description: String,
        valueText: String,
        value: Float,
        range: ClosedFloatingPointRange<Float>,
        steps: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onChange: (Float) -> Unit
    ) = SettingSliderRow(title = title, description = description, valueText = valueText, onResetDefault = onReset) {
        SyncedSlider(
            colors = appSliderColors(),
            enabled = enabled,
            value = value,
            onValueChange = onChange,
            valueRange = range,
            steps = steps
        )
    }

    @Composable
    override fun Choice(
        title: String,
        description: String,
        options: List<Pair<Int, String>>,
        selected: Int,
        enabled: Boolean,
        onReset: () -> Unit,
        onSelect: (Int) -> Unit
    ) = SettingChoiceRow(title = title, description = description, onResetDefault = onReset) {
        options.forEach { (value, label) ->
            FilterChip(
                modifier = Modifier.tvChosen(value == selected),
                shape = neonChipShape(),
                selected = value == selected,
                enabled = enabled,
                onClick = { onSelect(value) },
                colors = appFilterChipColors(),
                label = { Text(label) }
            )
        }
    }

    @Composable
    override fun Action(title: String, description: String, onClick: () -> Unit) =
        ActionRow(title = title, description = description, onClick = onClick)
}

/**
 * Button remapping plus the on-screen stick feel and idle dimming. Both live in [Ps3CoreConfig],
 * so the same rows edit the global controls in Settings and one game's profile in the manager.
 */
@Composable
internal fun RemapAndTouchFeelRows(
    config: Ps3CoreConfig,
    defaults: Ps3CoreConfig,
    onUpdate: ((Ps3CoreConfig) -> Ps3CoreConfig) -> Unit,
    rows: ControlSettingRows
) {
    var showRemap by remember { mutableStateOf(false) }
    rows.Action(
        title = stringResource(R.string.controls_remap_title),
        description = stringResource(R.string.controls_remap_desc),
        onClick = { showRemap = true }
    )
    if (touchSettingsShown()) rows.Toggle(
        title = stringResource(R.string.settings_gamepad_hide_overlay),
        description = stringResource(R.string.settings_help_hide_overlay_on_gamepad),
        checked = config.hideOverlayOnGamepad,
        enabled = config.enableGamepadOverlay,
        onReset = { onUpdate { it.copy(hideOverlayOnGamepad = defaults.hideOverlayOnGamepad) } },
        onChange = { enabled -> onUpdate { it.copy(hideOverlayOnGamepad = enabled) } }
    )
    if (touchSettingsShown()) TouchFeelRows(config.touchFeel, defaults.touchFeel, { transform -> onUpdate { it.copy(touchFeel = transform(it.touchFeel)) } }, rows)
    if (showRemap) {
        PadRemapDialog(
            profile = config.remap,
            onChange = { next -> onUpdate { it.copy(remap = next) } },
            onDismiss = { showRemap = false }
        )
    }
}

@Composable
private fun TouchFeelRows(
    feel: TouchFeelConfig,
    defaults: TouchFeelConfig,
    onUpdate: ((TouchFeelConfig) -> TouchFeelConfig) -> Unit,
    rows: ControlSettingRows
) {
    rows.Toggle(
        title = stringResource(R.string.controls_floating_left_stick),
        description = stringResource(R.string.controls_floating_stick_desc),
        checked = feel.floatingLeft,
        enabled = true,
        onReset = { onUpdate { it.copy(floatingLeft = defaults.floatingLeft) } },
        onChange = { enabled -> onUpdate { it.copy(floatingLeft = enabled) } }
    )
    rows.Toggle(
        title = stringResource(R.string.controls_floating_right_stick),
        description = stringResource(R.string.controls_floating_stick_desc),
        checked = feel.floatingRight,
        enabled = true,
        onReset = { onUpdate { it.copy(floatingRight = defaults.floatingRight) } },
        onChange = { enabled -> onUpdate { it.copy(floatingRight = enabled) } }
    )
    rows.Slider(
        title = stringResource(R.string.controls_touch_stick_deadzone),
        description = stringResource(R.string.controls_touch_stick_deadzone_help),
        valueText = stringResource(R.string.settings_gamepad_percent_value, feel.stickDeadzone),
        value = feel.stickDeadzone.toFloat(),
        range = 0f..TouchFeelConfig.MAX_STICK_DEADZONE.toFloat(),
        steps = TouchFeelConfig.MAX_STICK_DEADZONE / 2 - 1,
        enabled = true,
        onReset = { onUpdate { it.copy(stickDeadzone = defaults.stickDeadzone) } },
        onChange = { value -> onUpdate { it.copy(stickDeadzone = (value / 2f).roundToInt() * 2) } }
    )
    rows.Choice(
        title = stringResource(R.string.controls_touch_stick_response),
        description = stringResource(R.string.controls_touch_stick_response_help),
        options = listOf(
            TouchFeelConfig.RESPONSE_LINEAR to stringResource(R.string.controls_touch_stick_response_linear),
            TouchFeelConfig.RESPONSE_PRECISE to stringResource(R.string.controls_touch_stick_response_precise),
            TouchFeelConfig.RESPONSE_FAST to stringResource(R.string.controls_touch_stick_response_fast)
        ),
        selected = feel.stickResponse,
        enabled = true,
        onReset = { onUpdate { it.copy(stickResponse = defaults.stickResponse) } },
        onSelect = { value -> onUpdate { it.copy(stickResponse = value) } }
    )
    rows.Toggle(
        title = stringResource(R.string.controls_touch_stick_snap8),
        description = stringResource(R.string.controls_touch_stick_snap8_desc),
        checked = feel.snap8,
        enabled = true,
        onReset = { onUpdate { it.copy(snap8 = defaults.snap8) } },
        onChange = { enabled -> onUpdate { it.copy(snap8 = enabled) } }
    )
    rows.Choice(
        title = stringResource(R.string.controls_overlay_auto_dim),
        description = stringResource(R.string.controls_overlay_auto_dim_help),
        options = listOf(
            0 to stringResource(R.string.controls_overlay_auto_dim_off),
            3 to stringResource(R.string.controls_seconds_value, 3),
            5 to stringResource(R.string.controls_seconds_value, 5),
            10 to stringResource(R.string.controls_seconds_value, 10)
        ),
        selected = feel.autoDimSeconds,
        enabled = true,
        onReset = { onUpdate { it.copy(autoDimSeconds = defaults.autoDimSeconds) } },
        onSelect = { value -> onUpdate { it.copy(autoDimSeconds = value) } }
    )
    if (feel.autoDimSeconds > 0) {
        rows.Slider(
            title = stringResource(R.string.controls_overlay_dim_opacity),
            description = stringResource(R.string.help_input_overlay_dim_opacity),
            valueText = stringResource(R.string.settings_gamepad_percent_value, feel.dimOpacity),
            value = feel.dimOpacity.toFloat(),
            range = TouchFeelConfig.MIN_DIM_OPACITY.toFloat()..TouchFeelConfig.MAX_DIM_OPACITY.toFloat(),
            steps = (TouchFeelConfig.MAX_DIM_OPACITY - TouchFeelConfig.MIN_DIM_OPACITY) / 5 - 1,
            enabled = true,
            onReset = { onUpdate { it.copy(dimOpacity = defaults.dimOpacity) } },
            onChange = { value -> onUpdate { it.copy(dimOpacity = (value / 5f).roundToInt() * 5) } }
        )
    }
}

/** Per-stick negative dead zone, anti-dead zone and response curve for physical controllers. */
@Composable
internal fun GamepadStickTuningRows(
    config: Ps3CoreConfig,
    defaults: Ps3CoreConfig,
    onUpdate: ((Ps3CoreConfig) -> Ps3CoreConfig) -> Unit,
    rows: ControlSettingRows,
    enabled: Boolean = true
) {
    val tuning = config.stickTuning
    val defaultTuning = defaults.stickTuning
    fun update(transform: (GamepadStickTuning) -> GamepadStickTuning) =
        onUpdate { it.copy(stickTuning = transform(it.stickTuning)) }

    listOf(true, false).forEach { left ->
        rows.Slider(
            title = stringResource(
                if (left) R.string.settings_gamepad_left_stick_negative_deadzone
                else R.string.settings_gamepad_right_stick_negative_deadzone
            ),
            description = stringResource(R.string.settings_help_gamepad_stick_negative_deadzone),
            valueText = stringResource(
                R.string.settings_gamepad_percent_value,
                if (left) tuning.leftNegativeDeadzone else tuning.rightNegativeDeadzone
            ),
            value = (if (left) tuning.leftNegativeDeadzone else tuning.rightNegativeDeadzone).toFloat(),
            range = 0f..GamepadStickTuning.MAX_NEGATIVE_DEADZONE.toFloat(),
            steps = GamepadStickTuning.MAX_NEGATIVE_DEADZONE / 5 - 1,
            enabled = enabled,
            onReset = {
                update {
                    if (left) it.copy(leftNegativeDeadzone = defaultTuning.leftNegativeDeadzone)
                    else it.copy(rightNegativeDeadzone = defaultTuning.rightNegativeDeadzone)
                }
            },
            onChange = { value ->
                val stepped = (value / 5f).roundToInt() * 5
                update { if (left) it.copy(leftNegativeDeadzone = stepped) else it.copy(rightNegativeDeadzone = stepped) }
            }
        )
        rows.Slider(
            title = stringResource(
                if (left) R.string.settings_gamepad_left_stick_anti_deadzone
                else R.string.settings_gamepad_right_stick_anti_deadzone
            ),
            description = stringResource(R.string.settings_help_gamepad_stick_anti_deadzone),
            valueText = stringResource(
                R.string.settings_gamepad_percent_value,
                if (left) tuning.leftAntiDeadzone else tuning.rightAntiDeadzone
            ),
            value = (if (left) tuning.leftAntiDeadzone else tuning.rightAntiDeadzone).toFloat(),
            range = 0f..GamepadStickTuning.MAX_ANTI_DEADZONE.toFloat(),
            steps = GamepadStickTuning.MAX_ANTI_DEADZONE / 5 - 1,
            enabled = enabled,
            onReset = {
                update {
                    if (left) it.copy(leftAntiDeadzone = defaultTuning.leftAntiDeadzone)
                    else it.copy(rightAntiDeadzone = defaultTuning.rightAntiDeadzone)
                }
            },
            onChange = { value ->
                val stepped = (value / 5f).roundToInt() * 5
                update { if (left) it.copy(leftAntiDeadzone = stepped) else it.copy(rightAntiDeadzone = stepped) }
            }
        )
        rows.Slider(
            title = stringResource(
                if (left) R.string.settings_gamepad_left_stick_curve else R.string.settings_gamepad_right_stick_curve
            ),
            description = stringResource(R.string.settings_help_gamepad_stick_curve),
            valueText = stringResource(R.string.settings_gamepad_percent_value, if (left) tuning.leftCurve else tuning.rightCurve),
            value = (if (left) tuning.leftCurve else tuning.rightCurve).toFloat(),
            range = GamepadStickTuning.MIN_CURVE.toFloat()..GamepadStickTuning.MAX_CURVE.toFloat(),
            steps = (GamepadStickTuning.MAX_CURVE - GamepadStickTuning.MIN_CURVE) / 10 - 1,
            enabled = enabled,
            onReset = {
                update {
                    if (left) it.copy(leftCurve = defaultTuning.leftCurve) else it.copy(rightCurve = defaultTuning.rightCurve)
                }
            },
            onChange = { value ->
                val stepped = (value / 10f).roundToInt() * 10
                update { if (left) it.copy(leftCurve = stepped) else it.copy(rightCurve = stepped) }
            }
        )
    }
}

/** Swaps, the remap table, turbo, toggle and the walk modifier of one profile. */
@Composable
internal fun PadRemapDialog(
    profile: PadRemapProfile,
    onChange: (PadRemapProfile) -> Unit,
    onDismiss: () -> Unit
) {
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.controls_remap_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.controls_remap_help), style = MaterialTheme.typography.bodyMedium)
                RemapProfileEditor(profile = profile, onChange = onChange)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
        dismissButton = if (!profile.isDefault) {
            { TextButton(onClick = { onChange(PadRemapProfile.DEFAULT) }) { Text(stringResource(R.string.controls_remap_reset)) } }
        } else null
    )
}

@Composable
private fun RemapProfileEditor(profile: PadRemapProfile, onChange: (PadRemapProfile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RemapGroupTitle(stringResource(R.string.controls_remap_swaps))
        RemapToggle(stringResource(R.string.controls_swap_confirm), stringResource(R.string.controls_swap_confirm_desc), profile.swapConfirm) {
            onChange(profile.copy(swapConfirm = it))
        }
        RemapToggle(stringResource(R.string.controls_swap_shoulders), stringResource(R.string.controls_swap_shoulders_desc), profile.swapShoulders) {
            onChange(profile.copy(swapShoulders = it))
        }
        RemapToggle(stringResource(R.string.controls_swap_sticks), stringResource(R.string.controls_swap_sticks_desc), profile.swapSticks) {
            onChange(profile.copy(swapSticks = it))
        }
        RemapToggle(stringResource(R.string.controls_dpad_as_stick), stringResource(R.string.controls_dpad_as_stick_desc), profile.dpadAsLeftStick) {
            onChange(profile.copy(dpadAsLeftStick = it))
        }
        RemapToggle(stringResource(R.string.controls_stick_as_dpad), stringResource(R.string.controls_stick_as_dpad_desc), profile.leftStickAsDpad) {
            onChange(profile.copy(leftStickAsDpad = it))
        }

        RemapGroupTitle(stringResource(R.string.controls_remap_buttons))
        Text(
            stringResource(
                if (LocalTvUiEnvironment.current.enabled) R.string.controls_remap_buttons_desc_tv
                else R.string.controls_remap_buttons_desc
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PadRemapKeys.BUTTONS.forEach { source ->
                RemapRow(
                    source = source,
                    target = profile.buttonRemap[source],
                    onSelect = { target ->
                        val next = if (target == null || target == source) profile.buttonRemap - source
                        else profile.buttonRemap + (source to target)
                        onChange(profile.copy(buttonRemap = next))
                    }
                )
            }
        }

        RemapGroupTitle(stringResource(R.string.controls_turbo))
        Text(
            stringResource(R.string.controls_turbo_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        KeyChips(selected = profile.turboKeys) { key ->
            onChange(profile.copy(turboKeys = profile.turboKeys.toggle(key), toggleKeys = profile.toggleKeys - key))
        }
        if (profile.turboKeys.isNotEmpty()) {
            RemapSlider(
                title = stringResource(R.string.controls_turbo_rate),
                help = stringResource(R.string.help_input_turbo_rate),
                valueText = stringResource(R.string.controls_turbo_rate_value, profile.turboRateHz),
                value = profile.turboRateHz.toFloat(),
                range = PadRemapProfile.MIN_TURBO_RATE_HZ.toFloat()..PadRemapProfile.MAX_TURBO_RATE_HZ.toFloat(),
                steps = PadRemapProfile.MAX_TURBO_RATE_HZ - PadRemapProfile.MIN_TURBO_RATE_HZ - 1,
                onChange = { onChange(profile.copy(turboRateHz = it.roundToInt())) }
            )
        }

        RemapGroupTitle(stringResource(R.string.controls_toggle_buttons))
        Text(
            stringResource(R.string.controls_toggle_buttons_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        KeyChips(selected = profile.toggleKeys) { key ->
            onChange(profile.copy(toggleKeys = profile.toggleKeys.toggle(key), turboKeys = profile.turboKeys - key))
        }

        RemapGroupTitle(stringResource(R.string.controls_action_walk))
        Text(
            stringResource(R.string.controls_walk_remap_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        RemapSlider(
            title = stringResource(R.string.controls_walk_percent),
            valueText = stringResource(R.string.settings_gamepad_percent_value, profile.walkPercent),
            value = profile.walkPercent.toFloat(),
            range = PadRemapProfile.MIN_WALK_PERCENT.toFloat()..PadRemapProfile.MAX_WALK_PERCENT.toFloat(),
            steps = (PadRemapProfile.MAX_WALK_PERCENT - PadRemapProfile.MIN_WALK_PERCENT) / 5 - 1,
            onChange = { onChange(profile.copy(walkPercent = (it / 5f).roundToInt() * 5)) }
        )
    }
}

private fun Set<String>.toggle(key: String): Set<String> = if (key in this) this - key else this + key

@Composable
private fun RemapGroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun RemapToggle(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    SettingToggleRow(
        title = title,
        description = description,
        checked = checked,
        onCheckedChange = onChange,
        onResetDefault = { onChange(false) },
        compact = true
    )

@Composable
private fun RemapSlider(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    help: String? = null
) {
    val sliderFocus = remember { SliderFocus() }
    Column(Modifier.sliderGroup(sliderFocus)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TitleWithHelp(title, help, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).sliderHelp(sliderFocus))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        SyncedSlider(colors = appSliderColors(), value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun KeyChips(selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(Modifier.tvFocusGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PadRemapKeys.BUTTONS.filter { it in PadRemapKeys.TURBO_CAPABLE }.forEach { key ->
            FilterChip(
                selected = key in selected,
                onClick = { onToggle(key) },
                shape = neonChipShape(),
                colors = appFilterChipColors(),
                label = { Text(PadRemapKeys.label(key)) }
            )
        }
    }
}

@Composable
private fun remapTargetLabel(key: String): String = when (key) {
    PadRemapKeys.NONE -> stringResource(R.string.controls_remap_disabled)
    PadRemapKeys.WALK -> stringResource(R.string.controls_action_walk)
    else -> PadRemapKeys.label(key)
}

@Composable
private fun RemapRow(source: String, target: String?, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val changed = target != null
    Box {
        Surface(
            onClick = { expanded = true },
            shape = neonShape(12.dp),
            color = if (changed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.widthIn(min = 96.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(PadRemapKeys.label(source), style = MaterialTheme.typography.titleSmall)
                Text("→", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (target == null) PadRemapKeys.label(source) else remapTargetLabel(target),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (changed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.controls_remap_default, PadRemapKeys.label(source))) },
                onClick = { expanded = false; onSelect(null) }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.controls_remap_disabled)) },
                onClick = { expanded = false; onSelect(PadRemapKeys.NONE) }
            )
            PadRemapKeys.TARGETS.filter { it != source }.forEach { key ->
                DropdownMenuItem(
                    text = { Text(remapTargetLabel(key)) },
                    onClick = { expanded = false; onSelect(key) }
                )
            }
        }
    }
}

/** Settings → Controls: Select + button hotkeys for physical controllers. */
@Composable
internal fun GamepadHotkeyRows(rows: ControlSettingRows) {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val enabled by remember(preferences) { preferences.gamepadHotkeysEnabledFlow }
        .collectAsState(initial = preferences.gamepadHotkeysEnabled)
    var showDialog by remember { mutableStateOf(false) }
    rows.Toggle(
        title = stringResource(R.string.controls_hotkeys),
        description = stringResource(R.string.controls_hotkeys_help),
        checked = enabled,
        enabled = true,
        onReset = { preferences.setGamepadHotkeysEnabled(false) },
        onChange = preferences::setGamepadHotkeysEnabled
    )
    if (enabled) {
        rows.Action(
            title = stringResource(R.string.controls_hotkeys_configure),
            description = stringResource(R.string.controls_hotkeys_configure_desc),
            onClick = { showDialog = true }
        )
    }
    if (showDialog) HotkeysDialog(preferences = preferences, onDismiss = { showDialog = false })
}

@Composable
private fun HotkeysDialog(preferences: AppPreferences, onDismiss: () -> Unit) {
    val hotkeys by remember(preferences) { preferences.gamepadHotkeysFlow }.collectAsState(initial = preferences.gamepadHotkeys)
    AppAlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(stringResource(R.string.controls_hotkeys)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.controls_hotkeys_dialog_desc), style = MaterialTheme.typography.bodyMedium)
                AppPreferences.HOTKEY_ACTIONS.forEach { action ->
                    HotkeyRow(
                        label = hotkeyActionLabel(action),
                        partner = hotkeys[action],
                        onSelect = { key -> preferences.setGamepadHotkey(action, key) }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) } }
    )
}

@Composable
private fun hotkeyActionLabel(action: String): String = when (action) {
    AppPreferences.HOTKEY_QUICK_SAVE -> stringResource(R.string.emulation_quickbar_quick_save)
    AppPreferences.HOTKEY_QUICK_LOAD -> stringResource(R.string.emulation_quickbar_quick_load)
    AppPreferences.HOTKEY_PAUSE -> stringResource(R.string.emulation_pause)
    AppPreferences.HOTKEY_OPEN_GUIDE -> stringResource(R.string.guide_open)
    else -> stringResource(R.string.emulation_quickbar_open_menu)
}

@Composable
private fun HotkeyRow(label: String, partner: String?, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        onClick = { expanded = true },
        shape = neonShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Box {
                Text(
                    if (partner == null) stringResource(R.string.controls_remap_disabled)
                    else "Select + ${PadRemapKeys.label(partner)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.controls_remap_disabled)) },
                        onClick = { expanded = false; onSelect(null) }
                    )
                    PadRemapKeys.BUTTONS.filter { it != PadRemapKeys.SELECT }.forEach { key ->
                        DropdownMenuItem(
                            text = { Text("Select + ${PadRemapKeys.label(key)}") },
                            onClick = { expanded = false; onSelect(key) }
                        )
                    }
                }
            }
        }
    }
}
