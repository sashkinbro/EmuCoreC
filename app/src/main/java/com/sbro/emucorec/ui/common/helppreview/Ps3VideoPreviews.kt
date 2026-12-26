// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import com.sbro.emucorec.R

private val OFF_ON = R.string.help_preview_off to R.string.help_preview_on
private val LESS_MORE = R.string.help_preview_less to R.string.help_preview_more

private fun onScene(drawer: PreviewDrawer, labels: Pair<Int, Int>? = null) =
    CustomPreview(drawer, usesScene = true, labels = labels)

private fun onSceneSideBySide(drawer: PreviewDrawer, labels: Pair<Int, Int>? = null) =
    CustomPreview(drawer, usesScene = true, layout = PreviewLayout.SideBySide, labels = labels)

/**
 * Help previews for the RPCS3 video, overlay and audio options: renderer, resolution, scaling, shaders,
 * ZCULL, buffers, frame pacing, performance overlay, shader loading dialog, 3D/VR, frame generation, audio.
 * The scene effects for resolution, filtering, sharpening, aspect ratio, V-Sync and the frame limiter are
 * registered in HelpPreview.kt; the audio sliders live in the audio family file.
 */
internal val ps3VideoPreviews: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        // The performance overlay: shown or hidden, how much it lists, where it sits and how big it is.
        R.string.core_help_video_performance_overlay_enabled to onScene(gfxShowFps, OFF_ON),
        R.string.core_help_video_performance_overlay_detail_level to onSceneSideBySide(gfxFpsMode, LESS_MORE),
        R.string.core_help_video_performance_overlay_position to onSceneSideBySide(
            gfxFpsPosition, R.string.core_label_bottom_left to R.string.core_label_top_right
        ),
        R.string.core_help_video_performance_overlay_font_size_px to onSceneSideBySide(gfxFpsScale, LESS_MORE)
    ) + ps3GpuEntries + ps3OverlayEntries
}
