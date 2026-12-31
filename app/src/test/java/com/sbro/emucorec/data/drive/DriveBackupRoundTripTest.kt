// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data.drive

import android.app.Application
import com.sbro.emucorec.core.EmulatorStorage
import com.sbro.emucorec.core.Ps3CoreSettingOverrides
import com.sbro.emucorec.core.Ps3GameSettingsRepository
import com.sbro.emucorec.data.BundledPatchInstaller
import com.sbro.emucorec.data.BundledPatches
import com.sbro.emucorec.ui.emulation.TouchControlLayoutRepository
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A copy made on the device can be put back, and one that is damaged changes nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DriveBackupRoundTripTest {
    private val context = RuntimeEnvironment.getApplication()
    private val archive = DriveBackupArchive(context)
    private val font = File(context.filesDir, "customization/font.ttf").apply { parentFile!!.mkdirs() }

    // The settings of the core are written by the native core, which a test on a PC does not have.
    private val categories = DriveBackupArchive.ALL_CATEGORIES - "settings"

    @Test fun aCopyIsPutBack() = runBlocking {
        font.writeText("saved")
        // Settings never touched are written out with their defaults the first time.
        archive.restore(archive.extract(archive.create().file), categories)
        val copy = archive.create()
        val saved = parts(copy)
        font.writeText("changed later")
        archive.restore(archive.extract(copy.file), categories)
        assertEquals("saved", font.readText())
        assertFalse(DriveBackupArchive.hasPendingRecovery(context))
        // Settings, games' own settings and files: all of it is as it was.
        assertEquals(saved, parts(archive.create()))
    }

    private fun parts(copy: DriveSnapshot): Map<String, String> = ZipFile(copy.file).use { zip ->
        zip.entries().asSequence().filter { it.name != "manifest.json" }.associate { entry ->
            val text = zip.getInputStream(entry).bufferedReader().use { it.readText() }
            entry.name to if (entry.name.endsWith(".json")) JSONObject(text).run { keys().asSequence().sorted().joinToString("\n") { "$it=${get(it)}" } } else text
        }
    }

    private val games = Ps3GameSettingsRepository(context)
    private val layouts = TouchControlLayoutRepository(context)
    private val patches = File(EmulatorStorage.ps3Root(context), "config/patch_config.yml").apply { parentFile!!.mkdirs() }
    private val root = EmulatorStorage.ps3Root(context).absolutePath
    private val patch = BundledPatchInstaller.defaults.first().key
    private val touch = listOf("layout_v2_game_BLUS30001", "layout_v2")

    private fun state(text: String, turnedOn: Set<String>) {
        games.replaceAll(mapOf("game_BLUS30001" to text))
        layouts.replaceAll(touch.associateWith { "[]" }.filterKeys { text == "saved" })
        patches.writeText(text)
        BundledPatches.setTurnedOn(context, root, turnedOn)
        Ps3CoreSettingOverrides.recordGame(context, "BLUS30001", "Core@@Test", "\"$text\"", "0")
    }

    private fun coreValue() = Ps3CoreSettingOverrides.gameOverrides(context, "BLUS30001")["Core@@Test"]

    @Test fun whatBelongsToGamesIsPutBack() = runBlocking {
        state("saved", setOf(patch))
        val manifest = archive.extract(archive.create().file)
        state("changed later", emptySet())
        games.importAll(mapOf("game_BLES00002" to "of another game"))
        archive.restore(manifest, categories)
        assertEquals(mapOf("game_BLUS30001" to "saved", "game_BLES00002" to "of another game"), games.exportAll())
        // The layout for all games comes with the settings, that were not asked for.
        assertEquals(setOf(touch[0]), layouts.exportAll().keys)
        assertEquals("\"saved\"", coreValue())
        assertEquals("saved", patches.readText())
        assertEquals(setOf(patch), BundledPatches.turnedOn(context, root))
    }

    @Test fun onlyWhatIsChosenIsPutBack() = runBlocking {
        state("saved", setOf(patch))
        val manifest = archive.extract(archive.create().file)
        state("changed later", emptySet())
        archive.restore(manifest, setOf("customization"))
        assertEquals("changed later", games.exportAll()["game_BLUS30001"])
        assertEquals("\"changed later\"", coreValue())
        assertEquals("changed later", patches.readText())
        assertEquals(emptySet<String>(), BundledPatches.turnedOn(context, root))
    }

    @Test fun aRestoreThatFailsLeavesEverythingAsItWas() = runBlocking {
        state("saved", setOf(patch))
        val manifest = archive.extract(archive.create().file)
        state("changed later", emptySet())
        // Without the native core the settings, which come last, cannot be written.
        assertThrows(Throwable::class.java) { runBlocking { archive.restore(manifest, DriveBackupArchive.ALL_CATEGORIES) } }
        assertEquals(mapOf("game_BLUS30001" to "changed later"), games.exportAll())
        assertEquals(emptySet<String>(), layouts.exportAll().keys)
        assertEquals("\"changed later\"", coreValue())
        assertEquals("changed later", patches.readText())
        assertEquals(emptySet<String>(), BundledPatches.turnedOn(context, root))
    }

    @Test fun aDamagedCopyIsRefused() = runBlocking {
        font.writeText("saved")
        val copy = archive.create()
        val bytes = copy.file.readBytes()
        copy.file.writeBytes(bytes.copyOf(bytes.size / 2))
        font.writeText("changed later")
        val error = assertThrows(DriveBackupException::class.java) { runBlocking { archive.extract(copy.file) } }
        assertEquals("invalid", error.reason)
        assertEquals("changed later", font.readText())
    }
}
