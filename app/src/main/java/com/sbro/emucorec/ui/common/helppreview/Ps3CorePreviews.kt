// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

/**
 * Help previews for the RPCS3 core options outside the video section: PPU/SPU decoders and threads,
 * accuracy, timing, savestates, audio, network, input and devices, system and the miscellaneous options.
 * The drawings live in the Ps3*Previews.kt files, one family per file.
 */
internal val ps3CorePreviews: List<Pair<Int, CustomPreview>> by lazy {
    ps3CpuEntries + ps3DeviceEntries + ps3SystemEntries
}
