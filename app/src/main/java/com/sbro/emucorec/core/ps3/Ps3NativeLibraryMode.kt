// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core.ps3

import android.content.Context
import android.content.Intent
import com.sbro.emucorec.core.EmulatorStorage
import com.sbro.emucorec.nativeui.Ps3FirmwarePack

/**
 * Controls entry, persistence, and game-return routing for EmuCoreC's standalone
 * native C++ PS3 XMB mode (isolated :native_shell process, zero RPCS3 core load).
 */
object Ps3NativeLibraryMode {
    const val RETURN_TO_NATIVE_LIBRARY = "return_to_ps3_native_library"
    const val EXIT_NATIVE_LIBRARY = "exit_ps3_native_library"
    const val EXTRA_RETURNED_FROM_GAME = "returned_from_game"
    const val EXTRA_OPEN_DESTINATION = "ps3_native_open_destination"
    const val DEST_SETUP = "setup"
    const val DEST_SETTINGS_GENERAL = "settings_general"
    private const val PREFS = "emucorec_library_ui"
    private const val KEY_SELECTED = "ps3_native_mode"

    /** Activities whose game launches automatically return to PS3 Native-UI. */
    interface ReturnTarget

    fun available(context: Context): Boolean =
        Ps3FirmwarePack.sourcesPresent(EmulatorStorage.ps3Root(context))

    fun isSelected(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SELECTED, false)

    fun setSelected(context: Context, selected: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SELECTED, selected)
            .commit()
    }

    fun intent(context: Context, returnedFromGame: Boolean = false): Intent =
        Intent(context, Ps3NativeShellHostActivity::class.java).apply {
            action = "LAUNCH_PS3_NATIVE_LIBRARY"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (returnedFromGame) putExtra(EXTRA_RETURNED_FROM_GAME, true)
        }
}
