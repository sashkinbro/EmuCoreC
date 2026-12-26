// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import com.sbro.emucorec.R

private val LESS_MORE = R.string.help_preview_less to R.string.help_preview_more
private val SIDE = PreviewLayout.SideBySide

/**
 * Previews for the app and input options whose help text was written later: the game-menu handle (side, size,
 * opacity), the turbo speed and the idle opacity of the on-screen controls. Theme and language are in
 * ExtraAppPreviewsUi.kt. The drawings are the shared ones in the other family files.
 */
internal val appHelpPreviews: List<Pair<Int, CustomPreview>> = listOf(
    R.string.help_input_handle_side to CustomPreview(
        handleSideDrawer, usesScene = true, layout = SIDE,
        labels = R.string.game_menu_handle_side_right to R.string.game_menu_handle_side_left
    ),
    R.string.help_input_handle_size to CustomPreview(handleSizeDrawer, usesScene = true, layout = SIDE, labels = LESS_MORE),
    R.string.help_input_handle_opacity to CustomPreview(handleOpacityDrawer, usesScene = true, layout = SIDE, labels = LESS_MORE),
    R.string.help_input_turbo_rate to CustomPreview(TurboDrawer(rateBefore = 5, rateAfter = 18), layout = SIDE, labels = LESS_MORE),
    R.string.help_input_overlay_dim_opacity to CustomPreview(dimOpacityDrawer, usesScene = true, labels = LESS_MORE)
)
