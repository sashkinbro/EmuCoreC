package com.sbro.emucorec.core

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.io.path.readText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mistakes in the native code that compile fine and only show up on a device. */
class CoreSourceContractTest {
    private val root = repositoryRoot()

    @Test
    fun everyOverlayStringHasAndroidText() {
        val header = root.resolve("core/ecc/Emu/localized_string_id.h").readText()
        val ids = Regex("""(?m)^\t([A-Z][A-Z0-9_]+),?\s*(?://.*)?$""")
            .findAll(header.substringAfter("enum class localized_string_id").substringBefore("};"))
            .map { it.groupValues[1] }
            .toList()
        val defined = Regex("""MAKE_STRING\(\s*([A-Z0-9_]+)""")
            .findAll(androidGlue())
            .map { it.groupValues[1] }
            .toSet()

        assertTrue("The enum was not parsed", ids.size > 300)
        assertEquals("Strings missing from g_strings", emptyList<String>(), ids.filterNot { it in defined })
    }

    @Test
    fun debugSwitchesAreReadOnlyThroughDebugEnv() {
        // ecc::debug_env() is a constant nullptr in a release build, std::getenv() is not
        val direct = Regex("""getenv\s*\(\s*"(?:ECC|EMUCOREC)_""")
        val offenders = nativeSources().filter { direct.containsMatchIn(it.readText()) }
            .map { root.relativize(it).toString() }

        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun releaseCoreIsBuiltWithoutDebugTools() {
        val cmake = root.resolve("core/CMakeLists.txt").readText()
        val gradle = root.resolve("app/build.gradle.kts").readText()

        assertTrue("Debug tools must be off by default", Regex("""option\(ECC_DEBUG_TOOLS\s+"[^"]*"\s+OFF\)""").containsMatchIn(cmake))
        assertTrue("Gradle must pass the switch on", "ECC_DEBUG_TOOLS" in gradle)

        val opened = androidGlue().lines().filter { "\"driver_env.txt\"" in it }
        assertTrue("driver_env.txt is not read any more", opened.isNotEmpty())
        assertTrue("driver_env.txt is a debug tool", opened.all { "ecc::debug_tools" in it })
    }

    @Test
    fun perInstructionCompilerMessagesStayOutOfTheLog() {
        // One line per block or per shader: thousands in a session
        val spam = listOf("Unmatched spu_re", "Unmatched spu_rsqrte", "Atomic Loop Hack", "Program compiled successfully")
        val loud = Regex("""_log\.(?:always|fatal|error|todo|success|warning|notice)\(""")
        val offenders = nativeSources().flatMap { file ->
            file.readText().lineSequence()
                .filter { line -> spam.any { it in line } && loud.containsMatchIn(line) }
                .map { "${file.name}: ${it.trim()}" }
        }

        assertEquals(emptyList<String>(), offenders)
    }

    /**
     * A thread parked in WFE counts as running, and the scheduler makes it wait for a core when it has
     * work again. Long waits have to sleep: this was dozens of dropped frames in every fight.
     */
    @Test
    fun longWaitsSleepInsteadOfHoldingACore() {
        val allowed = setOf("asm.hpp", "idle_wait.hpp", "RSXFIFO.cpp")
        val parked = nativeSources()
            .filter { it.fileName.toString() !in allowed && it.readText().contains("wait_for_event()") }
            .map { root.relativize(it).toString() }
        assertEquals("Use utils::idle_wait() for a wait that can last", emptyList<String>(), parked)

        for (file in listOf("Emu/RSX/RSXFIFO.cpp", "Emu/RSX/NV47/HW/nv406e.cpp", "Emu/Cell/lv2/sys_ppu_thread.cpp")) {
            assertTrue(file, root.resolve("core/ecc/$file").readText().contains("utils::idle_wait()"))
        }
    }

    private fun androidGlue() = root.resolve("android/src/emucorec-android.cpp").readText()

    private fun nativeSources(): List<Path> =
        listOf("core/ecc/Emu", "core/ecc/util", "core/Utilities", "android/src").flatMap { directory ->
            Files.walk(root.resolve(directory)).use { files ->
                files.filter { it.extension in setOf("cpp", "h", "hpp") }.toList()
            }
        }

    private fun repositoryRoot(): Path {
        val workingDirectory = Path.of(System.getProperty("user.dir")).toAbsolutePath()
        return generateSequence(workingDirectory) { it.parent }
            .firstOrNull { Files.isDirectory(it.resolve("core/ecc")) }
            ?: error("Unable to locate the repository from $workingDirectory")
    }
}
