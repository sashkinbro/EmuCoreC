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

    /**
     * GETLLAR and PUTLLC order their own reads. A barrier in the state check after them waits for the
     * reservation just released to reach the other cores: 6% of all SPU time on Cortex-A76.
     */
    @Test
    fun spuAtomicCommandsCheckTheStateOnceInOrder() {
        val compiler = root.resolve("core/ecc/Emu/Cell/SPULLVMRecompiler.cpp").readText()
        val exec = compiler.substringAfter("static void exec_mfc_cmd(spu_thread* _spu)").substringBefore("_spu->unsavable = false")
        assertTrue("ordered ? _spu->state.observe() : _spu->state.load()" in exec)
        assertTrue("test_stopped()" !in exec)

        val thread = root.resolve("core/ecc/Emu/Cell/SPUThread.cpp").readText().replace("\r\n", "\n")
        val putllc = thread.substringAfter("case MFC_PUTLLC_CMD:\n\t{\n#if").substringBefore("case MFC_PUTLLUC_CMD:")
        // This one stays ordered: without it a GET after a PUTLLC may read memory from before it
        assertTrue("static_cast<void>(test_stopped());\n\t\treturn true;" in putllc)
    }

    /** A picture the GPU was already told to copy must not stop the RSX thread when a game reads it. */
    @Test
    fun readyReadBacksAreTriedBeforeAskingTheRsxThread() {
        val handler = root.resolve("core/ecc/Emu/RSX/VK/VKGSRender.cpp").readText()
            .substringAfter("bool VKGSRender::on_access_violation(").substringBefore("void VKGSRender::on_invalidate_memory_range")
        assertTrue(handler.indexOf("flush_submitted(") in 1 until handler.indexOf("m_flush_requests.post("))
    }

    @Test
    fun constantsChangedInsideADrawAreBoundAgain() {
        // Every draw binds only its own constants, so new ones written halfway are not in the range bound before
        val patch = root.resolve("core/ecc/Emu/RSX/VK/VKGSRender.cpp").readText()
            .substringAfter("void VKGSRender::patch_transform_constants(").substringBefore("void VKGSRender::close_and_submit_command_buffer(")
        assertTrue(patch.indexOf("m_program->bind_uniform(m_vertex_constants_buffer_info") > patch.indexOf("upload_transform_constants("))
    }

    @Test
    fun aReplacedRingBufferMakesTheNextDrawWriteItsStateAgain() {
        val reset = root.resolve("core/ecc/Emu/RSX/VK/VKVertexBuffers.cpp").readText()
            .substringAfter("test_status_interrupt(vk::heap_changed)").substringBefore("clear_status_interrupt(vk::heap_changed)")
        assertTrue("m_draw_env_lost = true" in reset)
        val env = root.resolve("core/ecc/Emu/RSX/VK/VKGSRender.cpp").readText().substringAfter("void VKGSRender::load_program_env()")
        assertTrue("std::exchange(m_draw_env_lost, false)" in env)
    }

    @Test
    fun textureUploadsAreRecordedIntoTheOpenCommandBuffer() {
        // Reading guest memory can submit the buffer the upload was given. Red Dead Redemption and GTA V died
        // on the Adreno 750 writing into it, other drivers just lost the texture.
        val upload = root.resolve("core/ecc/Emu/RSX/Common/texture_cache.h").readText()
            .substringAfter("sampled_image_descriptor upload_texture(").substringBefore("blit_op_result upload_scaled_image(")
        val afterRead = upload.substringAfter("prepare_guest_read(attributes.address", "")
        assertTrue("The guest read is gone", afterRead.isNotEmpty())
        val rest = afterRead.substringAfter("get_recording_commands(cmd)", "")
        assertTrue("Nothing asks which buffer is open", rest.isNotEmpty())
        assertEquals("The old buffer is still used", 0, Regex("""\bcmd\b""").findAll(rest).count())
    }

    @Test
    fun imageCopiesReachTheGpuBeforeGuestMemoryIsPrepared() {
        // Preparing first reads every render target back and waits for the GPU, even when the GPU does the copy
        val copy = root.resolve("core/ecc/Emu/RSX/NV47/HW/nv3089.cpp").readText().substringAfter("void image_in(")
        val onGpu = copy.indexOf("scaled_image_from_memory(")
        assertTrue(onGpu > 0)
        assertTrue(onGpu < copy.indexOf("prepare_guest_write("))
        assertTrue(onGpu < copy.indexOf("prepare_guest_read("))
    }

    @Test
    fun shadersFindNaNByItsBits() {
        // A driver may assume that NaN does not occur and drop a comparison that looks for it: GTA V got white dots
        val source = root.resolve("core/ecc/Emu/RSX/Program/FragmentProgramDecompiler.cpp").readText()
        val clamps = source.split("4 precision_clamp(const in ").drop(1).map { it.substringBefore("}\\n") }
        assertEquals(2, clamps.size)
        clamps.forEach { body ->
            assertTrue(body, body.contains("floatBitsToUint(x)") || body.contains("precision_clamp(${'$'}float4(x)"))
        }
        // At low precision, the Android default, a 0 to 1 clamp is an instruction that defines what NaN becomes
        assertTrue(source.contains("id = 81) %s _builtin_nclamp("))
        assertTrue(source.contains("precision_saturate(const in %s x) { return %s(x"))
        assertTrue(!source.contains("{ return clamp(x, 0., 1.); }"))
    }

    @Test
    fun rootsOfHalfRegistersSurviveFlushedDenormals() {
        // GTA V divides by the root of (1/255)^2: too small for the half floats of Adreno 7xx, 0 there and white dots
        val source = root.resolve("core/ecc/Emu/RSX/Program/FragmentProgramDecompiler.cpp").readText()
        assertTrue(source.contains("_builtin_divsq(${'$'}0, _builtin_half_radicand(${'$'}1.x))"))
        assertTrue(source.contains("_builtin_rsq(_builtin_half_radicand(${'$'}0.x))"))
        val least = Regex("_builtin_half_radicand\\(x\\) max\\(abs\\(float\\(x\\)\\), ([0-9.]+)\\)").find(source)!!.groupValues[1].toDouble()
        assertEquals(Math.pow(2.0, -14.0), least, 0.0) // The smallest normal half float
        // A driver that can keep them is asked to
        assertTrue(root.resolve("core/ecc/Emu/RSX/VK/VKFragmentProgram.cpp").readText().contains("[4464], 4459, 16)"))
    }

    @Test
    fun aBlitIntoAReadBackPictureIsReadBackAgain() {
        // Copied in strips, the last one was lost when the read-back was made before it: flashing blocks in The Last of Us
        val source = root.resolve("core/ecc/Emu/RSX/Common/texture_cache.h").readText().replace("\r\n", "\n")
        val match = source.substringAfter("if (section.matches(test_range))").substringBefore("More than one section matches")
        assertTrue(match, Regex("is_locked\\(\\) && section.is_synchronized\\(\\)\\)\\s*\\{[^}]*section.reprotect\\(").containsMatchIn(match))
        assertTrue(match.indexOf("section.reprotect(") < match.indexOf("section.touch("))
    }

    @Test
    fun everythingPassesWhenTheDepthTestIsOff() {
        // Mali r40 uses the dynamic compare op even then: with NEVER, Red Dead Redemption was black
        val source = root.resolve("core/ecc/Emu/RSX/VK/VKDraw.cpp").readText()
        val dynamicState = source.substringAfter("void VKGSRender::set_extended_dynamic_state()").substringBefore("\n}")
        assertTrue(dynamicState.contains("depth_func()) : VK_COMPARE_OP_ALWAYS;"))
    }

    @Test
    fun storageArraysOfTheVertexShaderHaveNoDeclaredSize() {
        // The size of a uniform window is smaller than the ring these are read from, and an index past the declared
        // end is undefined
        val source = root.resolve("core/ecc/Emu/RSX/VK/VKVertexProgram.cpp").readText()
        listOf("draw_parameters", "constants_addressing_lookup", "instanced_constants_array").forEach { name ->
            assertTrue(name, source.contains("$name[];"))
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
