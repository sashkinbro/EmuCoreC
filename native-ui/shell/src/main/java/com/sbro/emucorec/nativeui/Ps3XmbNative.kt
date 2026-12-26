// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.nativeui

object Ps3XmbNative {
    @Volatile
    private var loaded = false

    fun load(): Boolean {
        if (loaded) return true
        synchronized(this) {
            if (loaded) return true
            return runCatching {
                System.loadLibrary("emucorec_ps3_shell")
                loaded = true
                true
            }.getOrDefault(false)
        }
    }

    @JvmStatic external fun nativeInit(resourceRoot: String): Boolean
    @JvmStatic external fun nativeResize(w: Int, h: Int)
    @JvmStatic external fun nativeSetSafeArea(left: Float, top: Float, right: Float, bottom: Float)
    @JvmStatic external fun nativeDraw()
    @JvmStatic external fun nativeShutdown()
    @JvmStatic external fun nativeKey(code: Int)
    @JvmStatic external fun nativeTouchTap(normX: Float, normY: Float)
    @JvmStatic external fun nativeTouchSwipe(direction: Int)
    @JvmStatic external fun nativeSetStrings(keys: Array<String>, values: Array<String>)
    @JvmStatic external fun nativeSetGames(
        titleIds: Array<String>,
        titles: Array<String>,
        versions: Array<String>,
        subtitles: Array<String>,
        iconPaths: Array<String>,
        pic0Paths: Array<String>,
        pic1Paths: Array<String>,
        sizeStrs: Array<String>,
        updatedStrs: Array<String>,
    )
    @JvmStatic external fun nativeSetTrophies(
        commIds: Array<String>,
        titles: Array<String>,
        iconPaths: Array<String>,
        counts: IntArray,
        packedItems: Array<String>,
    )
    @JvmStatic external fun nativeSetSaveData(
        ids: Array<String>,
        titles: Array<String>,
        iconPaths: Array<String>,
        sizes: Array<String>,
        dates: Array<String>,
    )
    @JvmStatic external fun nativeSetSaveStates(
        titleIds: Array<String>,
        titles: Array<String>,
        slotLabels: Array<String>,
        thumbPaths: Array<String>,
        sizes: Array<String>,
        dates: Array<String>,
        slots: IntArray,
    )
    @JvmStatic external fun nativeSetSettings(values: IntArray)
    @JvmStatic external fun nativeSetStatus(
        batteryPct: Int,
        charging: Boolean,
        wifi: Boolean,
        bt: Boolean,
        muted: Boolean,
        userName: String,
        freeSpace: String,
    )
    @JvmStatic external fun nativeSetSystemInfo(
        appVer: String,
        fwVer: String,
        deviceInfo: String,
        storageInfo: String,
    )
    @JvmStatic external fun nativeSetTouchMode(active: Boolean, showTutorial: Boolean)
    @JvmStatic external fun nativeSetLoading(loading: Boolean, progress: Float, label: String)
    @JvmStatic external fun nativeTriggerTransition(kind: Int)
    @JvmStatic external fun nativeShowToast(message: String)
    @JvmStatic external fun nativeSetState(cat: Int, item: Int)
    @JvmStatic external fun nativeGetState(): IntArray
    @JvmStatic external fun nativeDecodeAt3ToWav(at3Path: String, wavPath: String): Boolean
}
