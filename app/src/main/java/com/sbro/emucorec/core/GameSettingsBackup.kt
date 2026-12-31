// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import android.content.Context
import com.sbro.emucorec.ui.emulation.TouchControlLayoutRepository
import com.sbro.emucorec.ui.emulation.TouchLayoutPresetRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * The settings games have of their own and the touch layouts, as they go into a settings file and a Drive copy.
 * Reads and writes files: never on the main thread.
 */
class GameSettingsBackup(context: Context) {
    private val profiles = Ps3GameSettingsRepository(context)
    private val layouts = TouchControlLayoutRepository(context)
    private val presets = TouchLayoutPresetRepository(context)

    fun exportJson(): JSONObject = JSONObject()
        .put("profiles", JSONObject(profiles.exportAll().toSortedMap() as Map<*, *>))
        .put("touchLayouts", JSONObject(layouts.exportAll().toSortedMap() as Map<*, *>))
        .put("savedLayouts", runBlocking { presets.exportJson() })

    /** Games that are not in [json] keep what they have. The layout for all games goes with the controls. */
    fun importJson(json: JSONObject, games: Boolean = true, controls: Boolean = true) {
        if (games) profiles.importAll(json.texts("profiles"))
        layouts.importAll(json.texts("touchLayouts").filterKeys {
            if (it == TouchControlLayoutRepository.KEY_LAYOUT) controls else games
        })
        if (controls) json.optJSONArray("savedLayouts")?.let { runBlocking { presets.importJson(it) } }
    }

    /** Everything as it was when [json] was made, for undoing a restore. */
    fun replaceWith(json: JSONObject) {
        profiles.replaceAll(json.texts("profiles"))
        layouts.replaceAll(json.texts("touchLayouts"))
        json.optJSONArray("savedLayouts")?.let { runBlocking { presets.replaceWith(it) } }
    }

    private fun JSONObject.texts(name: String): Map<String, String> = buildMap {
        optJSONObject(name)?.let { json -> json.keys().forEach { key -> put(key, json.optString(key)) } }
    }
}
