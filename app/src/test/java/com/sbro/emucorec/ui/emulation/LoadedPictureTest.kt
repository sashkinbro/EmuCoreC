// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.emulation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadedPictureTest {
    @Test
    fun onlyAPlainPictureThatIsNotBlackIsSkippedAfterALoad() {
        val green = 0x80007F00.toInt()
        val black = 0xFF000000.toInt()
        // 48 x 27 like the real copy, the 4:3 picture between black bars with a mixed column on each side.
        val barred = IntArray(48 * 27) { when (it % 48) { in 0..5, in 42..47 -> black; 6, 41 -> 0xFF004000.toInt(); else -> green } }
        assertTrue(isPlainColour(IntArray(48 * 27) { green }))
        assertTrue(isPlainColour(barred))
        assertFalse(isPlainColour(IntArray(48 * 27) { black }))
        assertFalse(isPlainColour(IntArray(48 * 27) { if (it % 48 == 20) green else black }))
        assertFalse(isPlainColour(IntArray(48 * 27) { if (it % 2 == 0) green else 0xFF406080.toInt() }))
        assertFalse(isPlainColour(IntArray(0)))
    }
}
