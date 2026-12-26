// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import kotlin.math.max
import kotlin.math.roundToInt

/** One complete pad state in the native overlay format: digital bit fields and 0..255 stick axes. */
internal data class PadSnapshot(
    val digital1: Int,
    val digital2: Int,
    val leftX: Int,
    val leftY: Int,
    val rightX: Int,
    val rightY: Int,
)

/**
 * Rewrites a merged pad snapshot (touch, gamepad, keyboard and mouse together) before it reaches
 * the core: swaps, the remap table and D-pad <-> stick conversion, then toggle (hold lock), turbo
 * and the walk modifier. Works on whole snapshots, because that is what the native pad receives.
 *
 * Not thread-safe; the caller holds its own input lock around every call.
 */
internal class PadRemapper {
    private var cachedProfile: PadRemapProfile? = null
    private var keyMap: Map<String, String> = emptyMap()
    private val latched = HashSet<String>()
    private val previouslyPressed = HashSet<String>()

    /** Flipped by the caller's turbo clock; turbo buttons read as released while false. */
    var turboPhase: Boolean = true

    /** True while at least one turbo button is held (or latched), so the caller keeps its clock running. */
    var turboHeld: Boolean = false
        private set

    fun reset() {
        latched.clear()
        previouslyPressed.clear()
        turboHeld = false
        turboPhase = true
    }

    fun apply(input: PadSnapshot, profile: PadRemapProfile): PadSnapshot {
        if (profile.isDefault) {
            if (latched.isNotEmpty() || previouslyPressed.isNotEmpty() || turboHeld) reset()
            cachedProfile = profile
            return input
        }
        if (profile != cachedProfile) {
            // A changed mapping must not strand a latched button.
            cachedProfile = profile
            keyMap = buildKeyMap(profile)
            reset()
        }

        val values = HashMap<String, Float>(24)
        PadRemapKeys.BUTTONS.forEach { key ->
            val flags = digitalFlags(key) ?: return@forEach
            if ((flags.first != 0 && input.digital1 and flags.first != 0) ||
                (flags.second != 0 && input.digital2 and flags.second != 0)
            ) {
                values[key] = 1f
            }
        }
        putStick(values, input.leftX, input.leftY, PadRemapKeys.LEFT_STICK)
        putStick(values, input.rightX, input.rightY, PadRemapKeys.RIGHT_STICK)

        val buttons = HashSet<String>()
        val sticks = HashMap<String, Float>(8)
        var walk = false
        values.forEach { (key, value) ->
            val target = keyMap[key] ?: key
            val fromStick = key in PadRemapKeys.STICK_DIRECTIONS
            when {
                target == PadRemapKeys.NONE -> Unit
                target == PadRemapKeys.WALK -> if (!fromStick || value >= STICK_TO_BUTTON_THRESHOLD) walk = true
                target in PadRemapKeys.STICK_DIRECTIONS ->
                    sticks[target] = max(sticks[target] ?: 0f, if (fromStick) value else 1f)
                // A stick only "presses" a button past half tilt.
                !fromStick || value >= STICK_TO_BUTTON_THRESHOLD -> buttons += target
            }
        }

        // Toggle: an edge of the mapped press flips the latch; the latch is what the game sees.
        profile.toggleKeys.forEach { key ->
            if (key in buttons && key !in previouslyPressed) {
                if (!latched.add(key)) latched.remove(key)
            }
        }
        previouslyPressed.clear()
        previouslyPressed.addAll(buttons)
        profile.toggleKeys.forEach { key -> if (key in latched) buttons += key else buttons -= key }

        turboHeld = profile.turboKeys.any { it in buttons }
        if (!turboHeld) turboPhase = true
        if (!turboPhase) buttons.removeAll(profile.turboKeys)

        if (walk) {
            val factor = profile.walkPercent / 100f
            PadRemapKeys.LEFT_STICK.forEach { key -> sticks[key]?.let { sticks[key] = it * factor } }
        }

        var digital1 = 0
        var digital2 = 0
        buttons.forEach { key ->
            val flags = digitalFlags(key) ?: return@forEach
            digital1 = digital1 or flags.first
            digital2 = digital2 or flags.second
        }
        return PadSnapshot(
            digital1 = digital1,
            digital2 = digital2,
            leftX = axisFrom(sticks, PadRemapKeys.LEFT_STICK_RIGHT, PadRemapKeys.LEFT_STICK_LEFT),
            leftY = axisFrom(sticks, PadRemapKeys.LEFT_STICK_DOWN, PadRemapKeys.LEFT_STICK_UP),
            rightX = axisFrom(sticks, PadRemapKeys.RIGHT_STICK_RIGHT, PadRemapKeys.RIGHT_STICK_LEFT),
            rightY = axisFrom(sticks, PadRemapKeys.RIGHT_STICK_DOWN, PadRemapKeys.RIGHT_STICK_UP),
        )
    }

    private fun putStick(values: MutableMap<String, Float>, x: Int, y: Int, directions: List<String>) {
        // directions: up, right, down, left
        val dx = x - STICK_CENTER
        val dy = y - STICK_CENTER
        if (dx > 0) values[directions[1]] = dx / 127f
        if (dx < 0) values[directions[3]] = -dx / 128f
        if (dy > 0) values[directions[2]] = dy / 127f
        if (dy < 0) values[directions[0]] = -dy / 128f
    }

    private fun axisFrom(sticks: Map<String, Float>, positive: String, negative: String): Int {
        val plus = (sticks[positive] ?: 0f).coerceIn(0f, 1f)
        val minus = (sticks[negative] ?: 0f).coerceIn(0f, 1f)
        return (STICK_CENTER + plus * 127f - minus * 128f).roundToInt().coerceIn(0, 255)
    }

    companion object {
        private const val STICK_CENTER = 128
        private const val STICK_TO_BUTTON_THRESHOLD = 0.5f

        /** Native pad bits for a button key: (digital1 bit, digital2 bit). */
        fun digitalFlags(key: String): Pair<Int, Int>? = when (key) {
            PadRemapKeys.SELECT -> Digital1Flags.CELL_PAD_CTRL_SELECT.bit to 0
            PadRemapKeys.L3 -> Digital1Flags.CELL_PAD_CTRL_L3.bit to 0
            PadRemapKeys.R3 -> Digital1Flags.CELL_PAD_CTRL_R3.bit to 0
            PadRemapKeys.START -> Digital1Flags.CELL_PAD_CTRL_START.bit to 0
            PadRemapKeys.UP -> Digital1Flags.CELL_PAD_CTRL_UP.bit to 0
            PadRemapKeys.DOWN -> Digital1Flags.CELL_PAD_CTRL_DOWN.bit to 0
            PadRemapKeys.LEFT -> Digital1Flags.CELL_PAD_CTRL_LEFT.bit to 0
            PadRemapKeys.RIGHT -> Digital1Flags.CELL_PAD_CTRL_RIGHT.bit to 0
            PadRemapKeys.CROSS -> 0 to Digital2Flags.CELL_PAD_CTRL_CROSS.bit
            PadRemapKeys.CIRCLE -> 0 to Digital2Flags.CELL_PAD_CTRL_CIRCLE.bit
            PadRemapKeys.SQUARE -> 0 to Digital2Flags.CELL_PAD_CTRL_SQUARE.bit
            PadRemapKeys.TRIANGLE -> 0 to Digital2Flags.CELL_PAD_CTRL_TRIANGLE.bit
            PadRemapKeys.L1 -> 0 to Digital2Flags.CELL_PAD_CTRL_L1.bit
            PadRemapKeys.R1 -> 0 to Digital2Flags.CELL_PAD_CTRL_R1.bit
            PadRemapKeys.L2 -> 0 to Digital2Flags.CELL_PAD_CTRL_L2.bit
            PadRemapKeys.R2 -> 0 to Digital2Flags.CELL_PAD_CTRL_R2.bit
            else -> null
        }

        internal fun buildKeyMap(p: PadRemapProfile): Map<String, String> {
            val map = HashMap<String, String>()
            fun swap(a: String, b: String) {
                val ta = map[a] ?: a
                val tb = map[b] ?: b
                map[a] = tb
                map[b] = ta
            }
            if (p.swapConfirm) swap(PadRemapKeys.CROSS, PadRemapKeys.CIRCLE)
            if (p.swapShoulders) {
                swap(PadRemapKeys.L1, PadRemapKeys.L2)
                swap(PadRemapKeys.R1, PadRemapKeys.R2)
            }
            if (p.swapSticks) {
                PadRemapKeys.LEFT_STICK.zip(PadRemapKeys.RIGHT_STICK).forEach { (l, r) -> swap(l, r) }
                swap(PadRemapKeys.L3, PadRemapKeys.R3)
            }
            // Both conversions name the physical control, like the X remapper.
            if (p.dpadAsLeftStick) PadRemapKeys.DPAD.zip(PadRemapKeys.LEFT_STICK).forEach { (d, s) -> map[d] = s }
            if (p.leftStickAsDpad) PadRemapKeys.LEFT_STICK.zip(PadRemapKeys.DPAD).forEach { (s, d) -> map[s] = d }
            map.putAll(p.buttonRemap)
            return map.filter { (k, v) -> k != v }
        }
    }
}
