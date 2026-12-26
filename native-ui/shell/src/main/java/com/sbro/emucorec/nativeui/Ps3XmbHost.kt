// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.nativeui

import android.view.KeyEvent

object Ps3XmbHost {
    @Volatile var swapConfirmButton: Boolean = false
    @Volatile var onPlaySoundListener: ((Int) -> Unit)? = null
    @Volatile var onGameFocusedListener: ((Int) -> Unit)? = null
    @Volatile var onGameSelectedListener: ((Int) -> Unit)? = null
    @Volatile var onSaveStateSelectedListener: ((Int) -> Unit)? = null
    @Volatile var onDeleteGameListener: ((Int) -> Unit)? = null
    @Volatile var onDeleteSaveDataListener: ((Int) -> Unit)? = null
    @Volatile var onDeleteSaveStateListener: ((Int) -> Unit)? = null
    @Volatile var onOpenInstallerListener: (() -> Unit)? = null
    @Volatile var onOpenFirmwareUpdateListener: (() -> Unit)? = null
    @Volatile var onOpenBrowserListener: ((String) -> Unit)? = null
    @Volatile var onSettingsChangedListener: ((IntArray) -> Unit)? = null
    @Volatile var onExitRequestedListener: (() -> Unit)? = null
    @Volatile var onKeyListener: ((Int) -> Unit)? = null

    @JvmStatic fun onPlaySound(id: Int) { onPlaySoundListener?.invoke(id) }
    @JvmStatic fun onGameFocused(index: Int) { onGameFocusedListener?.invoke(index) }
    @JvmStatic fun onGameSelected(index: Int) { onGameSelectedListener?.invoke(index) }
    @JvmStatic fun onSaveStateSelected(index: Int) { onSaveStateSelectedListener?.invoke(index) }
    @JvmStatic fun onDeleteGame(index: Int) { onDeleteGameListener?.invoke(index) }
    @JvmStatic fun onDeleteSaveData(index: Int) { onDeleteSaveDataListener?.invoke(index) }
    @JvmStatic fun onDeleteSaveState(index: Int) { onDeleteSaveStateListener?.invoke(index) }
    @JvmStatic fun onOpenInstaller() { onOpenInstallerListener?.invoke() }
    @JvmStatic fun onOpenFirmwareUpdate() { onOpenFirmwareUpdateListener?.invoke() }
    @JvmStatic fun onOpenBrowser(url: String) { onOpenBrowserListener?.invoke(url) }
    @JvmStatic fun onSettingsChanged(values: IntArray) { onSettingsChangedListener?.invoke(values) }
    @JvmStatic fun onExitRequested() { onExitRequestedListener?.invoke() }

    @JvmStatic
    fun rasterizeTextLine(text: String, fontPx: Int, bold: Boolean, maxWidthPx: Int, outWH: IntArray): ByteArray? =
        Ps3FontFallback.rasterize(text, fontPx, bold, maxWidthPx, outWH)

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val code = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> 0
            KeyEvent.KEYCODE_DPAD_DOWN -> 1
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_L1 -> 2
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1 -> 3
            KeyEvent.KEYCODE_BUTTON_A -> if (swapConfirmButton) 5 else 4
            KeyEvent.KEYCODE_BUTTON_B -> if (swapConfirmButton) 4 else 5
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_START -> 4
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BACK -> 5
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_SPACE -> 6
            KeyEvent.KEYCODE_BUTTON_MODE -> 7
            else -> return false
        }
        if (event.repeatCount > 0 && code >= 4) return true
        onKeyListener?.invoke(code)
        return true
    }

    fun clearListeners() {
        onPlaySoundListener = null
        onGameFocusedListener = null
        onGameSelectedListener = null
        onSaveStateSelectedListener = null
        onDeleteGameListener = null
        onDeleteSaveDataListener = null
        onDeleteSaveStateListener = null
        onOpenInstallerListener = null
        onOpenFirmwareUpdateListener = null
        onOpenBrowserListener = null
        onSettingsChangedListener = null
        onExitRequestedListener = null
        onKeyListener = null
    }
}
