// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import com.sbro.emucorec.R

private val OFF_ON = R.string.help_preview_off to R.string.help_preview_on
private val LESS_MORE = R.string.help_preview_less to R.string.help_preview_more
private val SIDE = PreviewLayout.SideBySide

/**
 * Previews for the input options whose help text was already in the app: touch stick feel, button
 * remapping, gamepad sticks, vibration, gyro axes, keyboard and mouse. The drawings are the shared
 * ones in the other family files; only the help-text keys are this app's own.
 */
internal val portedInputPreviews: List<Pair<Int, CustomPreview>> = listOf(
    // Touch stick feel.
    R.string.controls_floating_stick_desc to CustomPreview(FloatingStickDrawer(right = false), usesScene = true, layout = SIDE, labels = OFF_ON),
    R.string.controls_touch_stick_snap8_desc to CustomPreview(snap8Drawer, layout = SIDE, labels = OFF_ON),
    R.string.controls_walk_remap_help to CustomPreview(walkDrawer, layout = SIDE, labels = LESS_MORE),

    // Remap switches.
    R.string.controls_swap_confirm_desc to CustomPreview(SwapPairDrawer(shoulders = false), layout = SIDE, labels = OFF_ON),
    R.string.controls_swap_shoulders_desc to CustomPreview(SwapPairDrawer(shoulders = true), layout = SIDE, labels = OFF_ON),
    R.string.controls_swap_sticks_desc to CustomPreview(swapSticksDrawer, layout = SIDE, labels = OFF_ON),
    R.string.settings_help_gamepad_swap_sticks to CustomPreview(swapSticksDrawer, layout = SIDE, labels = OFF_ON),
    R.string.controls_dpad_as_stick_desc to CustomPreview(dpadAsStickDrawer, layout = SIDE, labels = OFF_ON),
    R.string.controls_stick_as_dpad_desc to CustomPreview(DpadStickDrawer(), layout = SIDE, labels = OFF_ON),
    R.string.controls_turbo_desc to CustomPreview(TurboDrawer(rateBefore = 0, rateAfter = 10), layout = SIDE, labels = OFF_ON),
    // A latched button is the same idea as racing mode: one tap holds it until the next.
    R.string.controls_toggle_buttons_desc to CustomPreview(racingModeDrawer, usesScene = true, layout = SIDE, labels = OFF_ON),

    // Physical gamepad.
    R.string.settings_help_gamepad_deadzone to
        CustomPreview(DeadzoneDrawer(physical = true, dzBefore = 0.04f, dzAfter = 0.25f, tagBefore = "4%", tagAfter = "25%"), layout = SIDE, labels = LESS_MORE),
    R.string.settings_help_analog_multiplier to
        CustomPreview(SensitivityDrawer(aim = false, physical = true, name = "L"), layout = SIDE, labels = LESS_MORE),
    R.string.settings_help_gamepad_trigger_threshold to CustomPreview(triggerDeadzoneDrawer, layout = SIDE, labels = LESS_MORE),
    R.string.settings_help_gamepad_invert_x to CustomPreview(InvertDrawer(vertical = false, aim = true, name = "R"), layout = SIDE, labels = OFF_ON),
    R.string.settings_help_gamepad_invert_y to CustomPreview(InvertDrawer(vertical = true, aim = true, name = "R"), layout = SIDE, labels = OFF_ON),
    R.string.settings_help_vibration_enable to CustomPreview(PadRumbleDrawer(buttons = false, ampBefore = 0f, ampAfter = 1f), layout = SIDE, labels = OFF_ON),
    R.string.settings_help_vibration_strength to CustomPreview(PadRumbleDrawer(buttons = false, ampBefore = 0.35f, ampAfter = 1f), layout = SIDE, labels = LESS_MORE),

    // Gyro axes.
    R.string.settings_gyro_invert_x_desc to CustomPreview(GyroInvertDrawer(vertical = false), layout = SIDE, labels = OFF_ON),
    R.string.settings_gyro_invert_y_desc to CustomPreview(GyroInvertDrawer(vertical = true), layout = SIDE, labels = OFF_ON),

    // Keyboard and mouse.
    R.string.settings_keyboard_input_desc to CustomPreview(keyboardInputDrawer, layout = SIDE, labels = OFF_ON),
    R.string.settings_mouse_input_desc to CustomPreview(MouseButtonsDrawer(leftHanded = false), layout = SIDE, labels = OFF_ON),
    R.string.settings_mouse_capture_desc to CustomPreview(mouseCaptureDrawer, usesScene = true, layout = SIDE, labels = OFF_ON),
    R.string.settings_mouse_left_handed_desc to CustomPreview(MouseButtonsDrawer(leftHanded = true), layout = SIDE, labels = OFF_ON),
    R.string.settings_mouse_wheel_desc to CustomPreview(
        mouseWheelDrawer, layout = SIDE,
        labels = R.string.settings_mouse_wheel_off to R.string.settings_mouse_wheel_shoulders
    ),
    R.string.settings_mouse_wheel_pulse_desc to CustomPreview(wheelPulseDrawer, layout = SIDE, labels = LESS_MORE),
    R.string.settings_mouse_sensitivity_desc to CustomPreview(MouseGainDrawer(vertical = false), layout = SIDE, labels = LESS_MORE),
    R.string.settings_mouse_vertical_sensitivity_desc to CustomPreview(MouseGainDrawer(vertical = true), layout = SIDE, labels = LESS_MORE),
    R.string.settings_mouse_smoothing_desc to CustomPreview(mouseSmoothingDrawer, layout = SIDE, labels = LESS_MORE),
    R.string.settings_mouse_deadzone_desc to CustomPreview(mouseDeadzoneDrawer, layout = SIDE, labels = LESS_MORE),
    R.string.settings_mouse_invert_x_desc to CustomPreview(MouseInvertDrawer(vertical = false), layout = SIDE, labels = OFF_ON),
    R.string.settings_mouse_invert_y_desc to CustomPreview(MouseInvertDrawer(vertical = true), layout = SIDE, labels = OFF_ON)
)
