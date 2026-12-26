// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The "Display resolution" option: how large a picture the GPU has to deliver to the screen. Below the screen's
 * own size the game surface gets fewer pixels and the display hardware stretches it, so every pass that fills
 * the whole surface costs less.
 */
object DisplayResolution {
    /** As many pixels as the screen has. */
    const val SCREEN = 0

    /** Lines of the picture for each choice after [SCREEN]; most PS3 games draw 720. */
    private val LINES = listOf(540, 720, 1080)

    /** The choices in the order the lists show them, the screen first and then upwards; [SCREEN] takes a translated name. */
    fun options(screenLabel: String): List<Pair<Int, String>> =
        listOf(SCREEN to screenLabel) + LINES.mapIndexed { index, lines -> index + 1 to "${lines}p" }

    fun coerce(value: Int): Int = value.coerceIn(SCREEN, LINES.size)

    /**
     * The surface size for a view of [viewWidth] x [viewHeight], or null when the surface should simply follow the
     * view. The 16:9 game picture, not the view, gets the chosen number of lines: held upright, a phone shows it
     * across its width, and counting the view's short side would leave it with far fewer lines.
     */
    fun surfaceSize(value: Int, viewWidth: Int, viewHeight: Int): Pair<Int, Int>? {
        val choice = coerce(value)
        if (choice == SCREEN || viewWidth <= 0 || viewHeight <= 0) return null
        val pictureLines = min(viewHeight.toFloat(), viewWidth * 9f / 16f)
        val scale = LINES[choice - 1] / pictureLines
        if (scale >= 1f) return null
        return even(viewWidth * scale) to even(viewHeight * scale)
    }

    private fun even(value: Float): Int = ((value / 2f).roundToInt() * 2).coerceAtLeast(2)
}
