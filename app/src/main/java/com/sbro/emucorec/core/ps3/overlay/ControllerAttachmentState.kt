// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core.ps3.overlay

/**
 * Keeps the SDL virtual controller stable while the Compose overlay recomposes.
 *
 * Re-attaching an already attached controller resets its native joystick state,
 * which can drop held buttons and briefly stall input.
 */
internal class ControllerAttachmentState {
    var isAttached: Boolean = false
        private set

    fun synchronize(
        shouldAttach: Boolean,
        attach: () -> Boolean,
        detach: () -> Unit
    ) {
        if (shouldAttach == isAttached) return
        if (shouldAttach) {
            isAttached = attach()
        } else {
            detach()
            isAttached = false
        }
    }
}
