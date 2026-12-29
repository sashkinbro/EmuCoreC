// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.activity.OnBackPressedCallback
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView

/** A dialog that leaves the system bars as they are under it: hidden ones stay hidden, and nothing behind it moves. */
@Composable
internal fun AppDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    val bars = rememberHiddenBars()
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        KeepBarsHidden(bars)
        content()
    }
}

/**
 * Called inside a sheet, which has a window of its own: Back there calls [onBack]. A sheet listens for Back in the
 * window under it, which does not get the press while the sheet is open.
 */
@Composable
internal fun SheetBackHandler(onBack: () -> Unit) {
    val view = LocalView.current
    val latest = rememberUpdatedState(onBack)
    DisposableEffect(view) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = latest.value()
        }
        view.findViewTreeOnBackPressedDispatcherOwner()?.onBackPressedDispatcher?.addCallback(callback)
        onDispose { callback.remove() }
    }
}
