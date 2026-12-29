// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.settings

import android.app.Application
import com.sbro.emucorec.R
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The settings search finds every option, and a result leads to the option's own list item. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SettingsSearchTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    private val blocks = settingsBlocks {
        block("card", searchAs(R.string.files_title, R.string.files_desc)) {}
        section("gyro", "Gyro", name = R.string.settings_gyro_mode) {
            row("mode", searchAs(R.string.settings_gyro_mode)) {}
            row("note") {}
            row("resolution", searchAs(R.string.settings_display_resolution, R.string.settings_help_display_resolution)) {}
            hidden("mode", searchAs(R.string.settings_gyro_sensitivity))
        }
    }

    private fun index() = SettingsSearchIndex.build(app, listOf(SettingsTab.Controls to outlineSettings(blocks)))

    @Test
    fun aResultLeadsToTheListItemOfItsOption() {
        // The gap at the top, the card, the title of the section, then its rows.
        assertEquals(1, settingsItemIndex(blocks, "card"))
        assertEquals(2, settingsItemIndex(blocks, "gyro$SECTION_TITLE_KEY"))
        assertEquals(3, settingsItemIndex(blocks, "gyro:mode"))
        assertEquals(5, settingsItemIndex(blocks, "gyro:resolution"))
        assertNull(settingsItemIndex(blocks, "gyro:gone"))
    }

    @Test
    fun anOptionThatIsOffLeadsToTheRowThatTurnsItOn() {
        val off = index().find(app.getString(R.string.settings_gyro_sensitivity)).first().entry
        assertEquals("gyro:mode", off.key)
    }

    @Test
    fun aNameIsFoundWholeInPartAndWithAMistake() {
        val name = app.getString(R.string.settings_display_resolution)
        val index = index()
        assertEquals("gyro:resolution", index.find(name).first().entry.key)
        assertEquals("gyro:resolution", index.find(name.take(5)).first().entry.key)
        assertEquals("gyro:resolution", index.find(name.removeRange(2, 3)).first().entry.key)
        assertTrue(index.find("qqqqqqqq").isEmpty())
    }

    @Test
    @Config(qualifiers = "uk")
    fun theEnglishNameWorksInAnyLanguage() {
        assertEquals("gyro:resolution", index().find("Display resolution").first().entry.key)
    }

    @Test
    fun oneLetterWrongIsForgivenTwoAreNot() {
        assertTrue(isOneMistakeFrom("rendrer", "renderer"))
        assertTrue(isOneMistakeFrom("vsnyc", "vsync"))
        assertFalse(isOneMistakeFrom("vsxyc", "vsync"))
    }

    /**
     * A row added to a tab without search words would be on screen and missing from the search. Reads the
     * sources: every row says what it is found by, and the names it shows are among those words.
     */
    @Test
    fun everyRowSaysWhatItIsFoundBy() {
        // Texts and pictures with nothing to set.
        val silent = setOf("driver-note", "pad-state", "gyro-unavailable", "body", "made-by", "source-note", "preview")
        val call = Regex("""\b(?:row|block)\(\s*"([\w-]+)"""")
        val named = Regex("""(?:\btitle = |\b(?:Toggle|Chips|SliderRow)\(\s*)stringResource\(R\.string\.(\w+)\)""")
        val resource = Regex("""R\.string\.(\w+)""")
        var rows = 0
        for (file in listOf("SettingsTabContent.kt", "CustomizationTab.kt")) {
            val source = File(sourceRoot(), "ui/settings/$file").readText()
            for (match in call.findAll(source)) {
                val open = source.indexOf('(', match.range.first)
                val close = closing(source, open, '(', ')')
                val header = source.substring(open, close + 1)
                val brace = source.indexOf('{', close)
                val body = source.substring(brace, closing(source, brace, '{', '}') + 1)
                rows++
                if (match.groupValues[1] in silent && "searchAs(" !in header) continue
                // Words gathered beforehand, where they depend on the device or on what is on.
                if (Regex("""\*\w*[Tt]erms|gyroRows\[|gyroAimRow""").containsMatchIn(header)) continue
                assertTrue("$file: ${header.take(60)} has no searchAs(...)", "searchAs(" in header)
                val declared = resource.findAll(header).map { it.groupValues[1] }.toSet()
                for (name in named.findAll(body).map { it.groupValues[1] }) {
                    assertTrue("$file: ${header.take(60)} shows R.string.$name; add it to searchAs(...)", name in declared)
                }
            }
        }
        assertTrue("read the rows ($rows)", rows > 60)
    }

    private fun closing(text: String, from: Int, open: Char, close: Char): Int {
        var depth = 0
        for (i in from until text.length) {
            if (text[i] == open) depth++
            if (text[i] == close && --depth == 0) return i
        }
        error("no closing $close")
    }

    private fun sourceRoot(): File = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
        .resolve("java/com/sbro/emucorec")
}
