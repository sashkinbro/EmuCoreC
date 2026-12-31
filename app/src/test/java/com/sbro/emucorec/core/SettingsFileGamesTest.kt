// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core

import android.app.Application
import android.net.Uri
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.CustomizationPreferences
import com.sbro.emucorec.ui.emulation.TouchControlLayoutRepository
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A settings file saved by the user holds what games have of their own, and the touch layouts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SettingsFileGamesTest {
    private val context = RuntimeEnvironment.getApplication()
    private val file = Uri.parse("content://test/settings.json")
    private val backup = SettingsBackupRepository(
        context, AppPreferences(context), Ps3CoreConfigRepository(context), CustomizationPreferences(context),
    )
    private val games = Ps3GameSettingsRepository(context)
    private val layouts = TouchControlLayoutRepository(context)
    private val touch = mapOf("layout_v2" to "[]", "layout_v2_game_BLUS30001" to "[]")

    private fun saved(): String {
        val output = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(file, output)
        backup.exportTo(file)
        return output.toString("UTF-8")
    }

    private fun restore(text: String) {
        shadowOf(context.contentResolver).registerInputStream(file, text.byteInputStream())
        // The last step belongs to the native core, which a test on a PC does not have.
        try { backup.restoreFrom(file) } catch (_: LinkageError) { }
    }

    @Test fun gamesAndTouchLayoutsComeBackFromTheFile() {
        games.replaceAll(mapOf("game_BLUS30001" to "saved"))
        layouts.replaceAll(touch)
        val text = saved()
        games.replaceAll(mapOf("game_BLUS30001" to "changed later", "game_BLES00002" to "of another game"))
        layouts.replaceAll(emptyMap())
        restore(text)
        assertEquals(mapOf("game_BLUS30001" to "saved", "game_BLES00002" to "of another game"), games.exportAll())
        assertEquals(touch, layouts.exportAll())
    }

    @Test fun aFileFromAnOlderVersionLeavesGamesAlone() {
        games.replaceAll(mapOf("game_BLUS30001" to "mine"))
        layouts.replaceAll(touch)
        restore(JSONObject(saved()).apply { remove("games") }.toString())
        assertEquals(mapOf("game_BLUS30001" to "mine"), games.exportAll())
        assertEquals(touch, layouts.exportAll())
    }
}
