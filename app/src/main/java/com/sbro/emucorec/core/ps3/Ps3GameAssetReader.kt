// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core.ps3

import android.content.Context
import com.sbro.emucorec.data.InstalledPs3Game
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class Ps3XmbGameAssets(
    val iconPath: String,
    val pic0Path: String,
    val pic1Path: String,
    val snd0Path: String,
)

/**
 * Extracts and caches ICON0.PNG, PIC0.PNG, PIC1.PNG, and SND0.AT3 for both
 * folder PS3 games and ISO disc images without starting the RPCS3 core.
 */
object Ps3GameAssetReader {
    fun loadForGame(context: Context, game: InstalledPs3Game): Ps3XmbGameAssets {
        val dir = File(game.installPath)
        if (dir.isDirectory) {
            val ps3Game = File(dir, "PS3_GAME").takeIf(File::isDirectory) ?: dir
            fun pick(name: String): String {
                val c1 = File(ps3Game, name)
                if (c1.isFile) return c1.absolutePath
                val c2 = File(dir, name)
                if (c2.isFile) return c2.absolutePath
                return ""
            }
            return Ps3XmbGameAssets(
                iconPath = game.iconPath?.takeIf { File(it).isFile } ?: pick("ICON0.PNG"),
                pic0Path = pick("PIC0.PNG"),
                pic1Path = pick("PIC1.PNG"),
                snd0Path = pick("SND0.AT3"),
            )
        }
        if (dir.isFile && dir.extension.lowercase() in setOf("iso", "bin", "img")) {
            val cacheDir = File(context.cacheDir, "ps3_xmb_assets/${game.titleId}").apply { mkdirs() }
            val pic0 = File(cacheDir, "PIC0.PNG")
            val pic1 = File(cacheDir, "PIC1.PNG")
            val icon = File(cacheDir, "ICON0.PNG")
            val snd0 = File(cacheDir, "SND0.AT3")
            if (!pic1.isFile && !File(cacheDir, ".scanned").isFile) {
                runCatching { extractFromIso(dir, cacheDir) }
                runCatching { File(cacheDir, ".scanned").writeText("1") }
            }
            return Ps3XmbGameAssets(
                iconPath = game.iconPath?.takeIf { File(it).isFile } ?: icon.takeIf(File::isFile)?.absolutePath.orEmpty(),
                pic0Path = pic0.takeIf(File::isFile)?.absolutePath.orEmpty(),
                pic1Path = pic1.takeIf(File::isFile)?.absolutePath.orEmpty(),
                snd0Path = snd0.takeIf(File::isFile)?.absolutePath.orEmpty(),
            )
        }
        return Ps3XmbGameAssets(
            iconPath = game.iconPath?.takeIf { File(it).isFile }.orEmpty(),
            pic0Path = "",
            pic1Path = "",
            snd0Path = "",
        )
    }

    private fun extractFromIso(iso: File, outDir: File) {
        RandomAccessFile(iso, "r").use { raf ->
            val pvdOffset = 16L * 2048L
            if (raf.length() < pvdOffset + 2048L) return
            raf.seek(pvdOffset)
            val pvd = ByteArray(2048)
            raf.readFully(pvd)
            if (String(pvd, 1, 5, Charsets.ISO_8859_1) != "CD001") return

            val rootRec = ByteBuffer.wrap(pvd, 156, 34).order(ByteOrder.LITTLE_ENDIAN)
            if ((rootRec.get().toInt() and 0xFF) < 34) return
            rootRec.get()
            val rootLba = rootRec.getInt()
            rootRec.getInt()
            val rootLen = rootRec.getInt()

            val rootEntries = readRecords(raf, rootLba.toLong() * 2048L, rootLen.toLong())
            val ps3Game = rootEntries.firstOrNull { it.name.equals("PS3_GAME", ignoreCase = true) && it.isDir } ?: return
            val entries = readRecords(raf, ps3Game.lba.toLong() * 2048L, ps3Game.len.toLong())
            for ((target, maxBytes) in listOf(
                "ICON0.PNG" to 12 * 1024 * 1024,
                "PIC0.PNG" to 12 * 1024 * 1024,
                "PIC1.PNG" to 12 * 1024 * 1024,
                "SND0.AT3" to 16 * 1024 * 1024,
            )) {
                val e = entries.firstOrNull { it.name.startsWith(target, ignoreCase = true) && !it.isDir } ?: continue
                if (e.len !in 1..maxBytes) continue
                val buf = ByteArray(e.len)
                raf.seek(e.lba.toLong() * 2048L)
                raf.readFully(buf)
                File(outDir, target).writeBytes(buf)
            }
        }
    }

    private data class Rec(val name: String, val lba: Int, val len: Int, val isDir: Boolean)

    private fun readRecords(raf: RandomAccessFile, offset: Long, length: Long): List<Rec> {
        val out = mutableListOf<Rec>()
        val maxLen = length.coerceAtMost(raf.length() - offset).toInt()
        if (maxLen <= 0) return out
        raf.seek(offset)
        val data = ByteArray(maxLen)
        raf.readFully(data)
        var pos = 0
        while (pos < maxLen) {
            val rlen = data[pos].toInt() and 0xFF
            if (rlen == 0) {
                val next = ((pos / 2048) + 1) * 2048
                if (next <= pos || next >= maxLen) break
                pos = next
                continue
            }
            if (pos + rlen > maxLen) break
            val buf = ByteBuffer.wrap(data, pos, rlen).order(ByteOrder.LITTLE_ENDIAN)
            buf.get(); buf.get()
            val lba = buf.getInt(); buf.getInt()
            val dlen = buf.getInt(); buf.getInt()
            buf.position(buf.position() + 7)
            val isDir = (buf.get().toInt() and 0x02) != 0
            buf.get(); buf.get(); buf.getInt()
            val nlen = buf.get().toInt() and 0xFF
            if (nlen > 0 && buf.position() + nlen <= pos + rlen) {
                val nb = ByteArray(nlen)
                buf.get(nb)
                val name = String(nb, Charsets.ISO_8859_1).substringBefore(';')
                if (name.isNotEmpty() && name != "\u0000" && name != "\u0001") {
                    out.add(Rec(name, lba, dlen, isDir))
                }
            }
            pos += rlen
        }
        return out
    }
}
