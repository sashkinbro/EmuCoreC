// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.nativeui

import android.content.Context
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Manages the on-device PS3 Native-UI resource pack extracted from the user's
 * installed dev_flash firmware. Zero Sony-derived data is bundled in the APK.
 */
object Ps3FirmwarePack {
    private const val TAG = "Ps3FirmwarePack"
    private const val COMPLETE_MARKER = ".complete"
    private const val LOCK_FILE = ".pack.lock"
    private const val ROOT_DIR_NAME = "native-ui-resources"
    private val inProcessLock = Any()

    @Volatile
    private var nativeLoaded = false

    interface ProgressCallback {
        fun onProgress(percent: Int, stage: String)
    }

    private fun ensureNativeLoaded(): Boolean {
        if (nativeLoaded) return true
        synchronized(this) {
            if (nativeLoaded) return true
            return runCatching {
                System.loadLibrary("emucorec_ps3_packjni")
                nativeLoaded = true
                true
            }.getOrElse { error ->
                Log.e(TAG, "Failed to load emucorec_ps3_packjni", error)
                false
            }
        }
    }

    @JvmStatic private external fun nativeExtractorRevision(): Int
    @JvmStatic private external fun nativeSourcesPresent(ps3Root: String): Boolean
    @JvmStatic private external fun nativeExtractPack(
        ps3Root: String,
        outDir: String,
        callback: ProgressCallback?,
    ): String?

    fun sourcesPresent(ps3Root: File): Boolean {
        val df = resolveDevFlash(ps3Root) ?: return false
        return File(df, "vsh/resource/system_plugin.rco").isFile &&
            File(df, "vsh/resource/explore_plugin_full.rco").isFile &&
            File(df, "vsh/resource/qgl/lines.qrc").isFile &&
            File(df, "vsh/resource/qgl/icontex.qrc").isFile &&
            File(df, "data/font").isDirectory
    }

    private fun resolveDevFlash(ps3Root: File): File? {
        val direct = File(ps3Root, "vsh/resource/system_plugin.rco")
        if (direct.isFile) return ps3Root
        val nested = File(ps3Root, "config/dev_flash")
        if (File(nested, "vsh/resource/system_plugin.rco").isFile) return nested
        return null
    }

    fun fingerprint(ps3Root: File): String? {
        val df = resolveDevFlash(ps3Root) ?: return null
        val rev = if (ensureNativeLoaded()) runCatching { nativeExtractorRevision() }.getOrDefault(1) else 1
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("ps3-pack-rev-$rev\n".toByteArray())
        val keyFiles = listOf(
            "vsh/resource/system_plugin.rco",
            "vsh/resource/explore_plugin_full.rco",
            "vsh/resource/qgl/lines.qrc",
            "vsh/resource/qgl/icontex.qrc",
            "vsh/resource/theme/01.p3t",
            "data/font/SCE-PS3-RD-R-LATIN.TTF",
        )
        keyFiles.forEach { rel ->
            val f = File(df, rel)
            val stamp = if (f.isFile) "$rel:${f.length()}:${f.lastModified()}\n" else "$rel:missing\n"
            digest.update(stamp.toByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }.take(24)
    }

    fun activePackDir(context: Context, ps3Root: File): File? {
        val fp = fingerprint(ps3Root) ?: return null
        val dir = File(File(context.noBackupFilesDir, ROOT_DIR_NAME), fp)
        return dir.takeIf { File(it, COMPLETE_MARKER).isFile }
    }

    fun ensureBuilt(
        context: Context,
        ps3Root: File,
        onProgress: ((percent: Int, stage: String) -> Unit)? = null,
    ): File {
        activePackDir(context, ps3Root)?.let { return it }
        return rebuild(context, ps3Root, onProgress)
    }

    fun rebuild(
        context: Context,
        ps3Root: File,
        onProgress: ((percent: Int, stage: String) -> Unit)? = null,
    ): File = synchronized(inProcessLock) {
        if (!sourcesPresent(ps3Root)) {
            error("PS3 firmware sources are missing at ${ps3Root.absolutePath}")
        }
        check(ensureNativeLoaded()) { "Native pack extractor library unavailable" }

        val fp = fingerprint(ps3Root) ?: error("Unable to compute PS3 firmware fingerprint")
        val root = File(context.noBackupFilesDir, ROOT_DIR_NAME).apply { mkdirs() }
        val lockFile = File(root, LOCK_FILE)
        RandomAccessFile(lockFile, "rw").use { raf ->
            raf.channel.lock().use {
                val target = File(root, fp)
                val complete = File(target, COMPLETE_MARKER)
                if (complete.isFile) return@synchronized target

                val staging = File(root, ".staging-$fp-${System.nanoTime()}")
                staging.mkdirs()
                try {
                    val cb = onProgress?.let { fn ->
                        object : ProgressCallback {
                            override fun onProgress(percent: Int, stage: String) {
                                fn(percent, stage)
                            }
                        }
                    }
                    val err = nativeExtractPack(ps3Root.absolutePath, staging.absolutePath, cb)
                    if (err != null) {
                        error("PS3 UI pack extraction failed: $err")
                    }
                    File(staging, COMPLETE_MARKER).writeText("rev=${nativeExtractorRevision()}\n")
                    if (target.exists()) target.deleteRecursively()
                    check(staging.renameTo(target)) { "Failed to commit PS3 UI resource pack" }

                    // Prune stale packs
                    root.listFiles().orEmpty().forEach { child ->
                        if (child.isDirectory && child.name != fp && !child.name.startsWith(".staging-")) {
                            runCatching { child.deleteRecursively() }
                        }
                    }
                    return@synchronized target
                } finally {
                    if (staging.exists()) runCatching { staging.deleteRecursively() }
                }
            }
        }
    }
}
