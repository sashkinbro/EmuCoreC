// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.emulation

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** A touch layout as a portable document: a name plus every on-screen control, custom buttons included. */
internal data class TouchLayoutDocument(
    val name: String,
    val elements: List<TouchControlElement>
) {
    fun encode(): String = JSONObject().apply {
        put("formatVersion", FORMAT_VERSION)
        put("id", "user-layout")
        put("version", 1)
        put("name", name.take(MAX_NAME_LENGTH))
        put("layout", JSONObject().put("elements", encodeTouchLayout(elements)))
    }.toString(2)

    companion object {
        const val FORMAT_VERSION = 1
        const val MAX_NAME_LENGTH = 40
        /** Files above this are not layouts; refuse them before parsing. */
        const val MAX_DOCUMENT_BYTES = 512 * 1024

        /** Null when [raw] holds no touch layout. */
        fun decodeOrNull(raw: String?, fallbackName: String = ""): TouchLayoutDocument? {
            if (raw.isNullOrBlank() || raw.length > MAX_DOCUMENT_BYTES) return null
            return runCatching {
                val json = JSONObject(raw)
                val array = json.optJSONObject("layout")?.optJSONArray("elements") ?: return null
                val elements = decodeTouchLayout(array)
                    .filter { isKnownTouchControlAction(it.actionId) }
                    .distinctBy { it.id }
                if (elements.isEmpty()) return null
                TouchLayoutDocument(
                    name = json.optString("name").trim().ifEmpty { fallbackName }.take(MAX_NAME_LENGTH),
                    elements = elements
                )
            }.getOrNull()
        }
    }
}

internal data class TouchLayoutPreset(
    val id: String,
    val createdAtMillis: Long,
    val document: TouchLayoutDocument
)

/** The user's saved touch layouts ("slots"), kept in one small JSON file in app storage. */
internal class TouchLayoutPresetRepository(context: Context) {
    private val file = File(context.applicationContext.filesDir, "touch-layout-presets.json")

    suspend fun list(): List<TouchLayoutPreset> = lock.withLock { withContext(Dispatchers.IO) { read() } }

    suspend fun add(document: TouchLayoutDocument): List<TouchLayoutPreset> = lock.withLock {
        withContext(Dispatchers.IO) {
            val preset = TouchLayoutPreset(UUID.randomUUID().toString(), System.currentTimeMillis(), document)
            val updated = (listOf(preset) + read()).take(MAX_PRESETS)
            write(updated)
            updated
        }
    }

    suspend fun remove(id: String): List<TouchLayoutPreset> = lock.withLock {
        withContext(Dispatchers.IO) {
            val updated = read().filterNot { it.id == id }
            write(updated)
            updated
        }
    }

    suspend fun exportJson(): JSONArray = encode(list())

    /** Puts back saved layouts from a copy. Those saved since then stay, after them. */
    suspend fun importJson(array: JSONArray) = lock.withLock {
        withContext(Dispatchers.IO) {
            val incoming = decode(array)
            val ids = incoming.mapTo(HashSet()) { it.id }
            write((incoming + read().filterNot { it.id in ids }).take(MAX_PRESETS))
        }
    }

    /** Exactly what [array] holds, for undoing a restore. */
    suspend fun replaceWith(array: JSONArray) = lock.withLock { withContext(Dispatchers.IO) { write(decode(array)) } }

    private fun read(): List<TouchLayoutPreset> {
        if (!file.isFile) return emptyList()
        return runCatching { decode(JSONArray(file.readText())) }.getOrDefault(emptyList())
    }

    private fun decode(array: JSONArray): List<TouchLayoutPreset> =
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val document = TouchLayoutDocument.decodeOrNull(item.optJSONObject("document")?.toString())
                ?: return@mapNotNull null
            TouchLayoutPreset(
                id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                createdAtMillis = item.optLong("createdAt"),
                document = document
            )
        }

    private fun encode(presets: List<TouchLayoutPreset>): JSONArray = JSONArray().also { array ->
        presets.forEach { preset ->
            array.put(JSONObject().apply {
                put("id", preset.id)
                put("createdAt", preset.createdAtMillis)
                put("document", JSONObject(preset.document.encode()))
            })
        }
    }

    private fun write(presets: List<TouchLayoutPreset>) {
        val array = encode(presets)
        // Write beside the target, then swap it in, so a crash never leaves half a file.
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(array.toString(), Charsets.UTF_8)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    companion object {
        const val MAX_PRESETS = 20
        private val lock = Mutex()
    }
}
