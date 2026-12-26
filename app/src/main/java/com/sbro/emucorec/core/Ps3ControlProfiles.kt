// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pad inputs as the remapper names them. The ids match the keyboard/mouse action ids, so one
 * vocabulary covers every input source (touch overlay, gamepad, keyboard and mouse).
 */
object PadRemapKeys {
    const val NONE = "none"
    const val CROSS = "cross"
    const val CIRCLE = "circle"
    const val SQUARE = "square"
    const val TRIANGLE = "triangle"
    const val L1 = "l1"
    const val R1 = "r1"
    const val L2 = "l2"
    const val R2 = "r2"
    const val L3 = "l3"
    const val R3 = "r3"
    const val START = "start"
    const val SELECT = "select"
    const val UP = "dpad_up"
    const val DOWN = "dpad_down"
    const val LEFT = "dpad_left"
    const val RIGHT = "dpad_right"
    const val LEFT_STICK_UP = "left_stick_up"
    const val LEFT_STICK_RIGHT = "left_stick_right"
    const val LEFT_STICK_DOWN = "left_stick_down"
    const val LEFT_STICK_LEFT = "left_stick_left"
    const val RIGHT_STICK_UP = "right_stick_up"
    const val RIGHT_STICK_RIGHT = "right_stick_right"
    const val RIGHT_STICK_DOWN = "right_stick_down"
    const val RIGHT_STICK_LEFT = "right_stick_left"

    /** Virtual: while held, the left stick tilt is scaled to [PadRemapProfile.walkPercent]. Never reaches the game. */
    const val WALK = "walk"

    val DPAD = listOf(UP, RIGHT, DOWN, LEFT)
    val LEFT_STICK = listOf(LEFT_STICK_UP, LEFT_STICK_RIGHT, LEFT_STICK_DOWN, LEFT_STICK_LEFT)
    val RIGHT_STICK = listOf(RIGHT_STICK_UP, RIGHT_STICK_RIGHT, RIGHT_STICK_DOWN, RIGHT_STICK_LEFT)
    val STICK_DIRECTIONS: Set<String> = (LEFT_STICK + RIGHT_STICK).toSet()

    /** Buttons offered in the remap table, in pad order. */
    val BUTTONS = listOf(CROSS, CIRCLE, SQUARE, TRIANGLE, L1, R1, L2, R2, L3, R3, START, SELECT, UP, DOWN, LEFT, RIGHT)
    val REMAPPABLE: Set<String> = (BUTTONS + LEFT_STICK + RIGHT_STICK).toSet()

    /** What a source can be remapped to: any pad input plus the walk modifier. */
    val TARGETS: List<String> = BUTTONS + LEFT_STICK + RIGHT_STICK + WALK
    val TURBO_CAPABLE: Set<String> = setOf(CROSS, CIRCLE, SQUARE, TRIANGLE, L1, R1, L2, R2, L3, R3, UP, DOWN, LEFT, RIGHT)

    fun label(key: String): String = when (key) {
        CROSS -> "✕"
        CIRCLE -> "○"
        SQUARE -> "□"
        TRIANGLE -> "△"
        L1 -> "L1"
        R1 -> "R1"
        L2 -> "L2"
        R2 -> "R2"
        L3 -> "L3"
        R3 -> "R3"
        START -> "Start"
        SELECT -> "Select"
        UP -> "↑"
        DOWN -> "↓"
        LEFT -> "←"
        RIGHT -> "→"
        LEFT_STICK_UP -> "L↑"
        LEFT_STICK_DOWN -> "L↓"
        LEFT_STICK_LEFT -> "L←"
        LEFT_STICK_RIGHT -> "L→"
        RIGHT_STICK_UP -> "R↑"
        RIGHT_STICK_DOWN -> "R↓"
        RIGHT_STICK_LEFT -> "R←"
        RIGHT_STICK_RIGHT -> "R→"
        else -> "—"
    }
}

/**
 * What the game sees for each pad input, on top of every input device. Lives inside
 * [Ps3CoreConfig], so the global controls and every per-game profile carry their own copy.
 */
data class PadRemapProfile(
    /** Swap Cross and Circle (Japanese confirm/cancel layout). */
    val swapConfirm: Boolean = false,
    /** L1 <-> L2 and R1 <-> R2. */
    val swapShoulders: Boolean = false,
    /** Left stick <-> right stick, including L3 <-> R3. */
    val swapSticks: Boolean = false,
    /** D-pad drives the left stick (full tilt) instead of the D-pad. */
    val dpadAsLeftStick: Boolean = false,
    /** Left stick drives the D-pad (8 directions) instead of the stick. */
    val leftStickAsDpad: Boolean = false,
    /** Explicit remaps applied after the swaps: source -> target, [PadRemapKeys.NONE] disables. */
    val buttonRemap: Map<String, String> = emptyMap(),
    /** Game buttons that auto-fire while held. */
    val turboKeys: Set<String> = emptySet(),
    val turboRateHz: Int = DEFAULT_TURBO_RATE_HZ,
    /** Game buttons that latch: one press holds, the next releases. */
    val toggleKeys: Set<String> = emptySet(),
    /** Left stick tilt while the walk modifier is held, in percent. */
    val walkPercent: Int = DEFAULT_WALK_PERCENT,
) {
    val isDefault: Boolean get() = this == DEFAULT

    fun sanitized(): PadRemapProfile = copy(
        buttonRemap = buttonRemap.filter { (from, to) ->
            from in PadRemapKeys.REMAPPABLE && from != to &&
                (to in PadRemapKeys.TARGETS || to == PadRemapKeys.NONE)
        },
        turboKeys = turboKeys.filterTo(LinkedHashSet()) { it in PadRemapKeys.TURBO_CAPABLE },
        toggleKeys = toggleKeys.filterTo(LinkedHashSet()) { it in PadRemapKeys.TURBO_CAPABLE },
        turboRateHz = turboRateHz.coerceIn(MIN_TURBO_RATE_HZ, MAX_TURBO_RATE_HZ),
        walkPercent = walkPercent.coerceIn(MIN_WALK_PERCENT, MAX_WALK_PERCENT),
    )

    fun toJsonObject(): JSONObject = JSONObject()
        .put("swapConfirm", swapConfirm)
        .put("swapShoulders", swapShoulders)
        .put("swapSticks", swapSticks)
        .put("dpadAsLeftStick", dpadAsLeftStick)
        .put("leftStickAsDpad", leftStickAsDpad)
        .put("buttonRemap", JSONObject().apply { buttonRemap.toSortedMap().forEach { (from, to) -> put(from, to) } })
        .put("turboKeys", JSONArray(turboKeys.sorted()))
        .put("turboRateHz", turboRateHz)
        .put("toggleKeys", JSONArray(toggleKeys.sorted()))
        .put("walkPercent", walkPercent)

    companion object {
        const val DEFAULT_TURBO_RATE_HZ = 12
        const val MIN_TURBO_RATE_HZ = 4
        const val MAX_TURBO_RATE_HZ = 30
        const val DEFAULT_WALK_PERCENT = 50
        const val MIN_WALK_PERCENT = 10
        const val MAX_WALK_PERCENT = 90
        val DEFAULT = PadRemapProfile()

        fun fromJson(json: JSONObject?): PadRemapProfile {
            if (json == null) return DEFAULT
            return PadRemapProfile(
                swapConfirm = json.optBoolean("swapConfirm", false),
                swapShoulders = json.optBoolean("swapShoulders", false),
                swapSticks = json.optBoolean("swapSticks", false),
                dpadAsLeftStick = json.optBoolean("dpadAsLeftStick", false),
                leftStickAsDpad = json.optBoolean("leftStickAsDpad", false),
                buttonRemap = json.optJSONObject("buttonRemap")?.let { map ->
                    buildMap { map.keys().forEach { from -> put(from, map.optString(from)) } }
                }.orEmpty(),
                turboKeys = json.optJSONArray("turboKeys").toStringSet(),
                turboRateHz = json.optInt("turboRateHz", DEFAULT_TURBO_RATE_HZ),
                toggleKeys = json.optJSONArray("toggleKeys").toStringSet(),
                walkPercent = json.optInt("walkPercent", DEFAULT_WALK_PERCENT),
            ).sanitized()
        }

        private fun JSONArray?.toStringSet(): Set<String> {
            if (this == null) return emptySet()
            return (0 until length()).mapNotNullTo(LinkedHashSet()) { index -> optString(index).takeIf(String::isNotBlank) }
        }
    }
}

/**
 * Per-stick gamepad shaping on top of the dead zone and sensitivity: negative dead zone, anti-dead
 * zone and response curve, all in percent. Grouped so [Ps3CoreConfig] stays small.
 */
data class GamepadStickTuning(
    val leftNegativeDeadzone: Int = 0,
    val rightNegativeDeadzone: Int = 0,
    val leftAntiDeadzone: Int = 0,
    val rightAntiDeadzone: Int = 0,
    val leftCurve: Int = DEFAULT_CURVE,
    val rightCurve: Int = DEFAULT_CURVE,
) {
    fun sanitized(): GamepadStickTuning = copy(
        leftNegativeDeadzone = leftNegativeDeadzone.coerceIn(0, MAX_NEGATIVE_DEADZONE),
        rightNegativeDeadzone = rightNegativeDeadzone.coerceIn(0, MAX_NEGATIVE_DEADZONE),
        leftAntiDeadzone = leftAntiDeadzone.coerceIn(0, MAX_ANTI_DEADZONE),
        rightAntiDeadzone = rightAntiDeadzone.coerceIn(0, MAX_ANTI_DEADZONE),
        leftCurve = leftCurve.coerceIn(MIN_CURVE, MAX_CURVE),
        rightCurve = rightCurve.coerceIn(MIN_CURVE, MAX_CURVE),
    )

    fun toJsonObject(): JSONObject = JSONObject()
        .put("leftNegativeDeadzone", leftNegativeDeadzone)
        .put("rightNegativeDeadzone", rightNegativeDeadzone)
        .put("leftAntiDeadzone", leftAntiDeadzone)
        .put("rightAntiDeadzone", rightAntiDeadzone)
        .put("leftCurve", leftCurve)
        .put("rightCurve", rightCurve)

    companion object {
        const val DEFAULT_CURVE = 100
        const val MIN_CURVE = 50
        const val MAX_CURVE = 200
        const val MAX_NEGATIVE_DEADZONE = 30
        const val MAX_ANTI_DEADZONE = 50

        fun fromJson(json: JSONObject?): GamepadStickTuning {
            if (json == null) return GamepadStickTuning()
            val defaults = GamepadStickTuning()
            return GamepadStickTuning(
                leftNegativeDeadzone = json.optInt("leftNegativeDeadzone", defaults.leftNegativeDeadzone),
                rightNegativeDeadzone = json.optInt("rightNegativeDeadzone", defaults.rightNegativeDeadzone),
                leftAntiDeadzone = json.optInt("leftAntiDeadzone", defaults.leftAntiDeadzone),
                rightAntiDeadzone = json.optInt("rightAntiDeadzone", defaults.rightAntiDeadzone),
                leftCurve = json.optInt("leftCurve", defaults.leftCurve),
                rightCurve = json.optInt("rightCurve", defaults.rightCurve),
            ).sanitized()
        }

        /**
         * Shapes one stick axis in -1..1: negative dead zone (expands the raw input), inner dead
         * zone, response curve, sensitivity, then anti-dead zone (lifts any non-zero output to a
         * floor). True centre always stays 0.
         */
        fun shapeAxis(
            value: Float,
            deadzone: Float,
            sensitivity: Float,
            negativeDeadzone: Float = 0f,
            antiDeadzone: Float = 0f,
            curve: Float = 1f,
        ): Float {
            val raw = value.coerceIn(-1f, 1f)
            val negative = negativeDeadzone.coerceIn(0f, 0.3f)
            val expanded = if (negative > 0f) (raw / (1f - negative)).coerceIn(-1f, 1f) else raw
            val inner = deadzone.coerceIn(0f, 0.95f)
            val magnitude = kotlin.math.abs(expanded)
            if (magnitude <= inner) return 0f
            val deadzoned = ((magnitude - inner) / (1f - inner)).coerceIn(0f, 1f)
            val exponent = curve.coerceIn(0.5f, 2f)
            val curved = if (exponent != 1f) Math.pow(deadzoned.toDouble(), exponent.toDouble()).toFloat() else deadzoned
            val scaled = (curved * sensitivity.coerceIn(0.5f, 2f)).coerceIn(0f, 1f)
            val anti = antiDeadzone.coerceIn(0f, 0.5f)
            val lifted = if (anti > 0f && scaled > 0f) (anti + scaled * (1f - anti)).coerceIn(0f, 1f) else scaled
            return if (expanded < 0f) -lifted else lifted
        }
    }
}

/** How the on-screen sticks respond, and how idle on-screen controls fade. */
data class TouchFeelConfig(
    val floatingLeft: Boolean = false,
    val floatingRight: Boolean = false,
    val stickDeadzone: Int = DEFAULT_STICK_DEADZONE,
    val stickResponse: Int = RESPONSE_LINEAR,
    val snap8: Boolean = false,
    /** Seconds without a touch before the on-screen controls fade; 0 turns dimming off. */
    val autoDimSeconds: Int = DEFAULT_AUTO_DIM_SECONDS,
    val dimOpacity: Int = DEFAULT_DIM_OPACITY,
) {
    fun sanitized(): TouchFeelConfig = copy(
        stickDeadzone = stickDeadzone.coerceIn(0, MAX_STICK_DEADZONE),
        stickResponse = stickResponse.coerceIn(RESPONSE_LINEAR, RESPONSE_FAST),
        autoDimSeconds = autoDimSeconds.coerceIn(0, MAX_AUTO_DIM_SECONDS),
        dimOpacity = dimOpacity.coerceIn(MIN_DIM_OPACITY, MAX_DIM_OPACITY),
    )

    fun toJsonObject(): JSONObject = JSONObject()
        .put("floatingLeft", floatingLeft)
        .put("floatingRight", floatingRight)
        .put("stickDeadzone", stickDeadzone)
        .put("stickResponse", stickResponse)
        .put("snap8", snap8)
        .put("autoDimSeconds", autoDimSeconds)
        .put("dimOpacity", dimOpacity)

    companion object {
        const val DEFAULT_STICK_DEADZONE = 12
        const val MAX_STICK_DEADZONE = 40
        const val RESPONSE_LINEAR = 0
        const val RESPONSE_PRECISE = 1
        const val RESPONSE_FAST = 2
        /** On by default: idle on-screen controls fade after 5 s. */
        const val DEFAULT_AUTO_DIM_SECONDS = 5
        const val MAX_AUTO_DIM_SECONDS = 30
        const val DEFAULT_DIM_OPACITY = 30
        const val MIN_DIM_OPACITY = 10
        const val MAX_DIM_OPACITY = 90

        fun fromJson(json: JSONObject?): TouchFeelConfig {
            if (json == null) return TouchFeelConfig()
            val defaults = TouchFeelConfig()
            return TouchFeelConfig(
                floatingLeft = json.optBoolean("floatingLeft", defaults.floatingLeft),
                floatingRight = json.optBoolean("floatingRight", defaults.floatingRight),
                stickDeadzone = json.optInt("stickDeadzone", defaults.stickDeadzone),
                stickResponse = json.optInt("stickResponse", defaults.stickResponse),
                snap8 = json.optBoolean("snap8", defaults.snap8),
                autoDimSeconds = json.optInt("autoDimSeconds", defaults.autoDimSeconds),
                dimOpacity = json.optInt("dimOpacity", defaults.dimOpacity),
            ).sanitized()
        }
    }
}
