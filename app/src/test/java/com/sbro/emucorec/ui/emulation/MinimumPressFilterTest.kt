// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.emulation

import org.junit.Assert.assertEquals
import org.junit.Test

/** A very short tap on an on-screen button reaches the game for at least 40 ms, and nothing else changes. */
class MinimumPressFilterTest {

    private data class Sent(val at: Long, val button: Int, val pressed: Boolean)

    private class Rig {
        var now = 1_000L
        val sent = mutableListOf<Sent>()
        private val queue = mutableListOf<Pair<Long, Runnable>>()
        val filter = MinimumPressFilter(
            clock = { now },
            postDelayed = { delay, r -> queue += (now + delay) to r },
            removeCallbacks = { r -> queue.removeAll { it.second === r } },
            send = { button, pressed -> sent += Sent(now, button, pressed) }
        )

        fun advance(ms: Long) {
            val end = now + ms
            while (true) {
                val next = queue.filter { it.first <= end }.minByOrNull { it.first } ?: break
                queue.remove(next)
                now = next.first
                next.second.run()
            }
            now = end
        }

        val pending: Int get() = queue.size
    }

    @Test
    fun aQuickTapIsHeldForTheMinimum() {
        val rig = Rig()
        rig.filter.input(CROSS, true)
        rig.advance(5)
        rig.filter.input(CROSS, false)
        assertEquals("release not sent yet", 1, rig.sent.size)
        rig.advance(34)
        assertEquals(1, rig.sent.size)
        rig.advance(1)
        assertEquals(Sent(1_040, CROSS, false), rig.sent.last())
    }

    @Test
    fun aLongPressIsReleasedAtOnce() {
        val rig = Rig()
        rig.filter.input(CROSS, true)
        rig.advance(MinimumPressFilter.DEFAULT_MINIMUM_MILLIS)
        rig.filter.input(CROSS, false)
        assertEquals(Sent(1_040, CROSS, false), rig.sent.last())
        assertEquals(0, rig.pending)
    }

    @Test
    fun aSecondTapKeepsTheButtonDown() {
        val rig = Rig()
        rig.filter.input(CROSS, true)
        rig.advance(5)
        rig.filter.input(CROSS, false)
        rig.advance(5)
        rig.filter.input(CROSS, true)
        rig.advance(100)
        assertEquals("no release in between", listOf(true, true), rig.sent.map { it.pressed })
        rig.filter.input(CROSS, false)
        assertEquals(Sent(1_110, CROSS, false), rig.sent.last())
    }

    @Test
    fun otherButtonsAreNotHeldBack() {
        val rig = Rig()
        rig.filter.input(CROSS, true)
        rig.advance(2)
        rig.filter.input(CROSS, false)
        rig.filter.input(SQUARE, true)
        assertEquals(Sent(1_002, SQUARE, true), rig.sent.last())
    }

    @Test
    fun flushSendsTheDelayedReleases() {
        val rig = Rig()
        rig.filter.input(CROSS, true)
        rig.filter.input(CROSS, false)
        rig.filter.flush()
        assertEquals(Sent(1_000, CROSS, false), rig.sent.last())
        assertEquals(0, rig.pending)
    }

    private companion object {
        const val CROSS = 1
        const val SQUARE = 2
    }
}
