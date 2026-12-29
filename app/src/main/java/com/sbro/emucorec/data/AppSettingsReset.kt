// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data

import android.content.Context
import androidx.core.content.edit
import com.sbro.emucorec.core.Ps3CoreConfigRepository
import com.sbro.emucorec.core.Ps3CoreSettingOverrides
import com.sbro.emucorec.ui.emulation.TouchControlLayoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Reset all settings" of the side menu: the app, its look, its controls and the core as after the first start.
 * Games, saves, folders and the settings that single games have of their own are left alone.
 * The caller applies the language, for that starts the screens anew.
 */
object AppSettingsReset {
    suspend fun run(context: Context) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            Ps3CoreSettingOverrides.resetAllToCoreDefaults(app)
            Ps3CoreConfigRepository(app).resetToDefaults()
            CustomizationFileStore(app).clear()
            CustomizationPreferences(app).use(CustomizationPreferences::reset)
            TouchControlLayoutRepository(app).reset()
            app.getSharedPreferences("emucorec_library_prefs", Context.MODE_PRIVATE).edit { clear() }
            AppPreferences(app).resetSettings()
        }
    }
}
