// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.emulation

/**
 * Keeps a very short on-screen button tap pressed for at least [minimumMillis], so the game sees it.
 *
 * The core hands the game the state of the pad at the moment the game asks for it, usually once per
 * frame, so a tap that begins and ends between two polls would be lost. 40 ms is more than one frame
 * at 30 Hz; any real tap is still a tap.
 *
 * Only the digital buttons of the touch controls go through here, before the button remapper: sticks
 * stay immediate, and turbo (generated later, from a held button) keeps its exact timing.
 *
 * Main thread only. A tap allocates one callback; a long press allocates nothing.
 */
internal class MinimumPressFilter(
    private val minimumMillis: Long = DEFAULT_MINIMUM_MILLIS,
    private val clock: () -> Long,
    private val postDelayed: (delayMillis: Long, Runnable) -> Unit,
    private val removeCallbacks: (Runnable) -> Unit,
    private val send: (button: Int, pressed: Boolean) -> Unit
) {
    private val pressedAt = HashMap<Int, Long>()
    private val pendingRelease = HashMap<Int, Runnable>()

    fun input(button: Int, pressed: Boolean) {
        if (pressed) {
            // Pressed again before a delayed release went out: the button simply stays down.
            pendingRelease.remove(button)?.let(removeCallbacks)
            pressedAt[button] = clock()
            send(button, true)
            return
        }
        if (button in pendingRelease) return
        val held = pressedAt[button]?.let { clock() - it } ?: minimumMillis
        if (held >= minimumMillis) {
            pressedAt.remove(button)
            send(button, false)
            return
        }
        val release = Runnable {
            pendingRelease.remove(button)
            pressedAt.remove(button)
            send(button, false)
        }
        pendingRelease[button] = release
        postDelayed(minimumMillis - held, release)
    }

    /** Sends every delayed release now. */
    fun flush() {
        pendingRelease.values.toList().forEach { release ->
            removeCallbacks(release)
            release.run()
        }
    }

    internal companion object {
        const val DEFAULT_MINIMUM_MILLIS = 40L
    }
}
