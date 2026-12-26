// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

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
