// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DisplayResolutionTest {
    @Test
    fun screenFollowsTheView() {
        assertNull(DisplayResolution.surfaceSize(DisplayResolution.SCREEN, 2400, 1080))
    }

    @Test
    fun landscapeGetsTheChosenNumberOfLines() {
        assertEquals(1200 to 540, DisplayResolution.surfaceSize(1, 2400, 1080))
        assertEquals(1600 to 720, DisplayResolution.surfaceSize(2, 2400, 1080))
        assertEquals(2400 to 1080, DisplayResolution.surfaceSize(3, 3200, 1440))
    }

    @Test
    fun aScreenThatIsAlreadySmallerIsNeverEnlarged() {
        assertNull(DisplayResolution.surfaceSize(3, 2400, 1080))
        assertNull(DisplayResolution.surfaceSize(2, 960, 544))
    }

    @Test
    fun uprightThePictureStillHasItsLines() {
        val (width, height) = DisplayResolution.surfaceSize(1, 1080, 2400)!!
        assertTrue("$width", width * 9 / 16 >= 538)
        assertEquals(1080f / 2400f, width.toFloat() / height, 0.005f)
    }

    @Test
    fun damagedValuesFallBackIntoRange() {
        assertEquals(DisplayResolution.SCREEN, DisplayResolution.coerce(-5))
        assertEquals(3, DisplayResolution.coerce(99))
        assertNull(DisplayResolution.surfaceSize(1, 0, 1080))
    }

    @Test
    fun everyOptionIsAStoredValue() {
        assertEquals(listOf(0 to "Screen", 1 to "540p", 2 to "720p", 3 to "1080p"), DisplayResolution.options("Screen"))
    }

    @Test
    fun theChoiceIsStoredAndAnOlderProfileTakesTheGlobalOne() {
        val stored = Ps3CoreConfig(displayResolution = 2).toJsonObject()
        assertEquals(2, stored.toPs3CoreConfig(Ps3CoreConfig()).displayResolution)
        stored.remove("displayResolution")
        assertEquals(1, stored.toPs3CoreConfig(Ps3CoreConfig(displayResolution = 1)).displayResolution)
    }
}
