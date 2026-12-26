// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.emulation

import androidx.compose.runtime.staticCompositionLocalOf
import com.sbro.emucorec.core.TouchFeelConfig
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** How the on-screen sticks respond: where they appear, their dead zone, curve and 8-way snapping. */
data class TouchStickFeel(
    val floatingLeft: Boolean = false,
    val floatingRight: Boolean = false,
    val deadzonePercent: Int = TouchFeelConfig.DEFAULT_STICK_DEADZONE,
    val response: Int = TouchFeelConfig.RESPONSE_LINEAR,
    val snap8: Boolean = false
) {
    val deadzone: Float get() = deadzonePercent.coerceIn(0, TouchFeelConfig.MAX_STICK_DEADZONE) / 100f

    /**
     * Turns a raw stick vector in [-1, 1] into what the game receives: a radial dead zone (rescaled so
     * full tilt still reaches 1), then the response curve and 8-way snapping.
     */
    fun shape(x: Float, y: Float): Pair<Float, Float> {
        val raw = hypot(x, y).coerceAtMost(1f)
        val inner = deadzone
        if (raw <= inner || raw <= 0f) return 0f to 0f
        val magnitude = ((raw - inner) / (1f - inner)).coerceIn(0f, 1f)
        val curved = when (response) {
            TouchFeelConfig.RESPONSE_PRECISE -> magnitude.pow(2f)
            TouchFeelConfig.RESPONSE_FAST -> magnitude.pow(0.6f)
            else -> magnitude
        }
        var angle = atan2(y, x)
        if (snap8) {
            val step = (Math.PI / 4).toFloat()
            angle = (angle / step).roundToInt() * step
        }
        return (cos(angle) * curved) to (sin(angle) * curved)
    }

    companion object {
        fun from(config: TouchFeelConfig) = TouchStickFeel(
            floatingLeft = config.floatingLeft,
            floatingRight = config.floatingRight,
            deadzonePercent = config.stickDeadzone,
            response = config.stickResponse,
            snap8 = config.snap8,
        )
    }
}

val LocalTouchStickFeel = staticCompositionLocalOf { TouchStickFeel() }
