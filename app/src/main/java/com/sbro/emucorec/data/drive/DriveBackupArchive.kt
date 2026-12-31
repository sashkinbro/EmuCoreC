// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.data.drive

import com.sbro.emucorec.data.DeviceMarketName
import android.content.Context
import android.util.AtomicFile
import com.sbro.emucorec.BuildConfig
import com.sbro.emucorec.core.BackupSessionGate
import com.sbro.emucorec.core.EmulatorStorage
import com.sbro.emucorec.core.SettingsBackupRepository
import com.sbro.emucorec.core.Ps3CoreConfigRepository
import com.sbro.emucorec.core.Ps3CoreSettingOverrides
import com.sbro.emucorec.core.Ps3GameSettingsRepository
import com.sbro.emucorec.data.AppPreferences
import com.sbro.emucorec.data.BundledPatches
import com.sbro.emucorec.data.CustomizationPreferences
import com.sbro.emucorec.data.ProfileDeviceInfoProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import com.sbro.emucorec.ui.emulation.TouchControlLayoutRepository
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.util.zip.ZipException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class DriveSnapshot(val file: File, val digest: String, val manifest: JSONObject)

/** An explicit data allowlist; never archives filesDir, databases, credentials, games or BIOS. */
class DriveBackupArchive(private val context: Context) {
    private val preferences = AppPreferences(context)
    private val settingsRepository = SettingsBackupRepository(
        context,
        preferences,
        Ps3CoreConfigRepository(context),
        CustomizationPreferences(context)
    )
    private val gameSettings = Ps3GameSettingsRepository(context)
    private val touchLayouts = TouchControlLayoutRepository(context)
    val workDir = File(context.noBackupFilesDir, "drive-backup").apply { mkdirs() }
    private val transaction = File(context.noBackupFilesDir, "drive-restore")
    private val journal get() = AtomicFile(File(transaction, "journal.json"))

    private fun roots(): Map<String, File> {
        val storage = EmulatorStorage.storageRoot(context)
        if (!storage.isDirectory || !storage.canRead() || !storage.canWrite()) {
            throw DriveBackupException("storage")
        }
        val coreRoot = File(EmulatorStorage.ps3Root(context), "config")
        val homeRoot = File(coreRoot, "dev_hdd0/home")
        return linkedMapOf(
            "customization" to File(context.filesDir, "customization"),
            "cheats" to coreRoot,
            "save-data" to homeRoot,
            "trophies" to homeRoot
        )
    }

    private fun allowed(name: String): Boolean {
        if (name in JSON_FILES || name in OPTIONAL_JSON_FILES) return true
        val parts = name.split('/')
        if (parts.size < 2 || parts.any { it.isBlank() || it == "." || it == ".." || '\\' in it || ':' in it }) return false
        return when (parts[0]) {
            "customization" -> parts.size == 2 && (
                parts[1].startsWith("background.") && parts[1].substringAfterLast('.').lowercase() in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "mp4", "webm")
                || parts[1].startsWith("font.") && parts[1].substringAfterLast('.').lowercase() in setOf("ttf", "otf")
                )
            // Which patches are on. The patches themselves come with the app or from the net.
            "cheats" -> parts.size == 2 && parts[1] == PATCH_CONFIG
            "save-data" -> parts.size >= 3 && parts[1].matches(Regex("[A-Za-z0-9]{1,16}")) && parts[2] == "savedata"
            "trophies" -> parts.size >= 3 && parts[1].matches(Regex("[A-Za-z0-9]{1,16}")) && parts[2] == "trophy"
            else -> false
        }
    }

    suspend fun create(includeSaveData: Boolean = true): DriveSnapshot = BackupSessionGate.whileStopped {
        recoverPending()
        val file = File(workDir, "snapshot-new.zip")
        val entries = JSONArray()
        val contentHash = MessageDigest.getInstance("SHA-256")
        val sources = sortedMapOf<String, File>()
        roots().forEach { (prefix, root) ->
            if ((prefix == "save-data" || prefix == "trophies") && !includeSaveData) return@forEach
            // Next to the list of patches is the disk of the console, with the games.
            val depth = if (prefix == "cheats") 1 else Int.MAX_VALUE
            if (root.isDirectory) root.walkTopDown().maxDepth(depth).onEnter { !Files.isSymbolicLink(it.toPath()) }.forEach { source ->
                if (source.isFile && !Files.isSymbolicLink(source.toPath())) {
                    val name = "$prefix/${source.relativeTo(root).invariantSeparatorsPath}"
                    if (allowed(name) && source.canonicalPath.startsWith(root.canonicalPath + File.separator)) sources[name] = source
                }
            }
        }
        val json = sortedMapOf(
            "settings.json" to settingsRepository.exportJson(),
            GAMES_JSON to exportGames(),
            PATCHES_JSON to exportPatches()
        )
        val manifest = JSONObject().put("format", FORMAT).put("schema", 1)
            .put("appVersion", BuildConfig.VERSION_NAME).put("coreVersion", ProfileDeviceInfoProvider.CORE_VERSION)
            .put("createdAt", System.currentTimeMillis()).put("device", DeviceMarketName.current)
            .put("deviceId", DriveBackupState.get(context).value.deviceId)
        try {
            ZipOutputStream(file.outputStream().buffered()).use { zip ->
                suspend fun entry(name: String, input: InputStream) {
                    val hash = MessageDigest.getInstance("SHA-256")
                    zip.putNextEntry(ZipEntry(name).apply { time = 0 })
                    val size = input.use { copy(it, zip) { hash.update(it) } }
                    zip.closeEntry()
                    val hex = hash.digest().hex()
                    entries.put(JSONObject().put("name", name).put("size", size).put("sha256", hex))
                    contentHash.update("$name\u0000$size\u0000$hex\n".toByteArray())
                }
                for ((name, value) in json) entry(name, value.toString().byteInputStream())
                for ((name, source) in sources) entry(name, source.inputStream())
                manifest.put("files", entries)
                zip.putNextEntry(ZipEntry("manifest.json").apply { time = 0 })
                zip.write(manifest.toString().toByteArray())
                zip.closeEntry()
            }
            DriveSnapshot(file, contentHash.digest().hex(), manifest)
        } catch (error: Throwable) {
            file.delete()
            if (error is IOException) throw DriveBackupException(if (workDir.usableSpace < SPACE_RESERVE) "space" else "storage", error)
            throw error
        }
    }

    /** Validates every entry before any local state is changed. Extraction stays on private storage. */
    suspend fun extract(archive: File): JSONObject {
        val stage = File(workDir, "extracted")
        clearChild(workDir, stage); stage.mkdirs()
        try {
            ZipFile(archive).use { zip ->
                val metadata = zip.getEntry("manifest.json") ?: invalid()
                if (metadata.size !in 1..MAX_JSON_BYTES) invalid()
                val manifest = JSONObject(zip.getInputStream(metadata).use { it.readBytes().toString(Charsets.UTF_8) })
                if (manifest.optString("format") != FORMAT || manifest.optInt("schema") != 1) invalid()
                val files = manifest.getJSONArray("files")
                if (files.length() !in 1..100_000 || zip.size() != files.length() + 1) invalid()
                val seen = mutableSetOf<String>()
                var total = 0L
                for (i in 0 until files.length()) {
                    val spec = files.getJSONObject(i)
                    val name = spec.getString("name")
                    if (!allowed(name) || !seen.add(name)) invalid()
                    val size = spec.getLong("size")
                    if (size < 0 || size > Long.MAX_VALUE - total) invalid()
                    if ((name in JSON_FILES || name in OPTIONAL_JSON_FILES) && size > MAX_JSON_BYTES) invalid()
                    total += size
                }
                if (!seen.containsAll(JSON_FILES)) invalid()
                if (total > stage.usableSpace - SPACE_RESERVE) throw DriveBackupException("space")
                for (i in 0 until files.length()) {
                    currentCoroutineContext().ensureActive()
                    val spec = files.getJSONObject(i)
                    val name = spec.getString("name")
                    val entry = zip.getEntry(name) ?: invalid()
                    val size = spec.getLong("size")
                    if (entry.isDirectory || entry.size != size) invalid()
                    val target = File(stage, name).canonicalFile
                    if (!target.path.startsWith(stage.canonicalPath + File.separator)) invalid()
                    target.parentFile!!.mkdirs()
                    val hash = MessageDigest.getInstance("SHA-256")
                    val actual = target.outputStream().use { output ->
                        zip.getInputStream(entry).use { input -> copy(input, output, size) { hash.update(it) } }
                    }
                    if (actual != size || hash.digest().hex() != spec.getString("sha256")) invalid()
                }
                JSON_FILES.forEach { JSONObject(File(stage, it).readText()) }
                OPTIONAL_JSON_FILES.forEach { name -> File(stage, name).takeIf { it.isFile }?.let { JSONObject(it.readText()) } }
                return manifest
            }
        } catch (error: Throwable) {
            clearChild(workDir, stage)
            throw when (error) {
                is CancellationException, is DriveBackupException -> error
                is ZipException, is JSONException -> DriveBackupException("invalid", error)
                is IOException -> DriveBackupException("storage", error)
                else -> error
            }
        }
    }

    suspend fun restore(manifest: JSONObject, categories: Set<String>) = BackupSessionGate.whileStopped {
        recoverPending()
        val stage = File(workDir, "extracted")
        val currentRoots = roots()
        clearChild(context.noBackupFilesDir, transaction); transaction.mkdirs()
        val old = File(transaction, "old").apply { mkdirs() }
        val files = manifest.getJSONArray("files")
        val changes = JSONArray()
        var oldSize = 0L
        for (i in 0 until files.length()) {
            val name = files.getJSONObject(i).getString("name")
            val prefix = name.substringBefore('/')
            val category = prefix
            if (category !in categories || prefix !in currentRoots) continue
            val root = currentRoots.getValue(prefix).canonicalFile
            val target = File(root, name.substringAfter('/')).canonicalFile
            if (!target.path.startsWith(root.path + File.separator)) invalid()
            if (target.isDirectory) invalid()
            oldSize += if (target.isFile) target.length() else 0
            changes.put(JSONObject().put("name", name).put("target", target.path).put("existed", target.isFile))
        }
        if (oldSize > old.usableSpace - SPACE_RESERVE) throw DriveBackupException("space")
        // Finish the complete rollback image before publishing a journal or changing any target.
        val oldSettings = settingsRepository.exportJson()
        writeAtomic(File(transaction, "settings.json"), oldSettings)
        writeAtomic(File(transaction, GAMES_JSON), exportGames())
        writeAtomic(File(transaction, PATCHES_JSON), exportPatches())
        for (i in 0 until changes.length()) {
            val change = changes.getJSONObject(i)
            if (change.getBoolean("existed")) {
                val saved = File(old, change.getString("name"))
                saved.parentFile!!.mkdirs()
                File(change.getString("target")).inputStream().use { input ->
                    saved.outputStream().use { output -> copy(input, output); output.fd.sync() }
                }
            }
        }
        val record = JSONObject().put("changes", changes).put("committed", false)
        writeAtomic(journal.baseFile, record)
        try {
            for (i in 0 until changes.length()) {
                currentCoroutineContext().ensureActive()
                val change = changes.getJSONObject(i)
                replaceFile(File(stage, change.getString("name")), File(change.getString("target")))
            }
            // Copies made before these files existed leave what they hold as it is.
            File(stage, GAMES_JSON).takeIf { it.isFile }?.let { importGames(JSONObject(it.readText()), categories) }
            if ("cheats" in categories && File(stage, "cheats/$PATCH_CONFIG").isFile) {
                File(stage, PATCHES_JSON).takeIf { it.isFile }?.let { importPatches(JSONObject(it.readText())) }
            }
            val settings = JSONObject(File(stage, "settings.json").readText())
            // The core keeps the values of games next to the global ones, but here they are chosen apart.
            settings.optJSONObject("nativeCore")?.let { core ->
                if ("per-game" in categories) core.optJSONObject("games")?.let { Ps3CoreSettingOverrides.restoreGames(context, it) }
                core.put("games", Ps3CoreSettingOverrides.exportJson(context).getJSONObject("games"))
            }
            settingsRepository.restoreJson(
                rebaseCustomizationPaths(settings, categories),
                applyApp = "settings" in categories, applyCore = "settings" in categories,
                applyCustomization = "customization" in categories
            )
            writeAtomic(journal.baseFile, record.put("committed", true))
        } catch (error: Throwable) {
            withContext(NonCancellable) { recoverPending() }
            throw error
        }
        // Keep one private rollback image; a later restore replaces it only after recovery.
        journal.delete()
    }

    /** Also called before VM startup so a process death cannot expose a half-restored card. */
    suspend fun recoverPending() {
        if (!journal.baseFile.exists() && !File(transaction, "journal.json.bak").exists()) return
        val record = JSONObject(journal.openRead().bufferedReader().use { it.readText() })
        if (!record.optBoolean("committed")) {
            val changes = record.getJSONArray("changes")
            for (i in 0 until changes.length()) {
                val change = changes.getJSONObject(i)
                val target = File(change.getString("target"))
                if (change.getBoolean("existed")) replaceFile(File(transaction, "old/${change.getString("name")}"), target)
                else if (target.exists() && !target.delete()) throw DriveBackupException("restore")
            }
            File(transaction, GAMES_JSON).takeIf { it.isFile }?.let { file ->
                val games = JSONObject(file.readText())
                gameSettings.replaceAll(games.texts("profiles"))
                touchLayouts.replaceAll(games.texts("touchLayouts"))
            }
            File(transaction, PATCHES_JSON).takeIf { it.isFile }?.let { importPatches(JSONObject(it.readText())) }
            settingsRepository.restoreJson(JSONObject(File(transaction, "settings.json").readText()))
        }
        journal.delete()
    }

    private fun exportGames(): JSONObject = JSONObject()
        .put("profiles", JSONObject(gameSettings.exportAll().toSortedMap() as Map<*, *>))
        .put("touchLayouts", JSONObject(touchLayouts.exportAll().toSortedMap() as Map<*, *>))

    private fun importGames(json: JSONObject, categories: Set<String>) {
        if ("per-game" in categories) gameSettings.importAll(json.texts("profiles"))
        // The layout for all games goes with the controls, the others with their games.
        touchLayouts.importAll(json.texts("touchLayouts").filterKeys {
            (if (it == TouchControlLayoutRepository.KEY_LAYOUT) "settings" else "per-game") in categories
        })
    }

    private fun exportPatches(): JSONObject = JSONObject()
        .put("turnedOn", JSONArray(BundledPatches.turnedOn(context, EmulatorStorage.ps3Root(context).absolutePath)))

    private fun importPatches(json: JSONObject) {
        val keys = json.optJSONArray("turnedOn") ?: return
        BundledPatches.setTurnedOn(context, EmulatorStorage.ps3Root(context).absolutePath,
            (0 until keys.length()).mapTo(mutableSetOf()) { keys.optString(it) })
    }

    private fun JSONObject.texts(name: String): Map<String, String> = buildMap {
        optJSONObject(name)?.let { json -> json.keys().forEach { key -> put(key, json.optString(key)) } }
    }

    /** Archive paths come from the source device, so they must point at the restored local files. */
    private fun rebaseCustomizationPaths(settings: JSONObject, categories: Set<String>): JSONObject {
        if ("customization" !in categories) return settings
        val customizationDir = File(context.filesDir, "customization")
        settings.optJSONObject("customization")?.let { customization ->
            customization.optString("backgroundPath").takeIf { it.isNotBlank() }?.let { stored ->
                val restored = File(customizationDir, stored.substringAfterLast('/'))
                if (restored.isFile) {
                    customization.put("backgroundPath", restored.absolutePath)
                } else {
                    customization.remove("backgroundPath")
                    customization.remove("backgroundMimeType")
                }
            }
            customization.optString("customFontPath").takeIf { it.isNotBlank() }?.let { stored ->
                val restored = File(customizationDir, stored.substringAfterLast('/'))
                if (restored.isFile) customization.put("customFontPath", restored.absolutePath)
                else customization.remove("customFontPath")
            }
        }
        return settings
    }

    private fun replaceFile(source: File, target: File) {
        target.parentFile!!.mkdirs()
        val temporary = File(target.parentFile, ".${target.name}.drive-restore")
        try {
            source.inputStream().use { input -> temporary.outputStream().use { output -> input.copyTo(output); output.fd.sync() } }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally { temporary.delete() }
    }

    private suspend fun copy(input: InputStream, output: OutputStream, limit: Long = Long.MAX_VALUE, consume: (ByteArray) -> Unit = {}): Long {
        val buffer = ByteArray(128 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            BackupSessionGate.checkpoint()
            val count = input.read(buffer)
            if (count < 0) break
            if (count.toLong() > limit - total) invalid()
            total += count
            output.write(buffer, 0, count)
            consume(buffer.copyOf(count))
        }
        return total
    }

    companion object {
        const val FORMAT = "emucorec-drive-backup"
        val ALL_CATEGORIES = setOf("settings", "customization", "save-data", "trophies", "per-game", "cheats")
        private val JSON_FILES = setOf("settings.json")
        private const val GAMES_JSON = "games.json"
        private const val PATCHES_JSON = "patches.json"
        private const val PATCH_CONFIG = "patch_config.yml"
        /** Newer copies have them; the older ones without stay valid. */
        private val OPTIONAL_JSON_FILES = setOf(GAMES_JSON, PATCHES_JSON)
        private const val MAX_JSON_BYTES = 32L * 1024 * 1024
        private const val SPACE_RESERVE = 32L * 1024 * 1024
        fun hasPendingRecovery(context: Context): Boolean =
            File(context.noBackupFilesDir, "drive-restore/journal.json").exists() ||
                File(context.noBackupFilesDir, "drive-restore/journal.json.bak").exists()
        private fun invalid(): Nothing = throw DriveBackupException("invalid")
        fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
        fun writeAtomic(file: File, json: JSONObject) {
            file.parentFile!!.mkdirs()
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try { output.write(json.toString().toByteArray()); atomic.finishWrite(output) }
            catch (error: Throwable) { atomic.failWrite(output); throw error }
        }
        fun clearChild(parent: File, child: File) {
            require(child.canonicalPath.startsWith(parent.canonicalPath + File.separator))
            if (child.exists() && !child.deleteRecursively()) throw DriveBackupException("storage")
        }
    }
}
