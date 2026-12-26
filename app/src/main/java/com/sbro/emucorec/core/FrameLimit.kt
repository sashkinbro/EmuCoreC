// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

object FrameLimit {
    const val UNLIMITED = 0
    val supportedValues: List<Int> = listOf(UNLIMITED, 30, 45, 60)

    fun normalize(value: Int): Int = value.takeIf(supportedValues::contains) ?: UNLIMITED
}
