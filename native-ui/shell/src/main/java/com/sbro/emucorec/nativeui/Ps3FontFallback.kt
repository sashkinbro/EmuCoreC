// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.nativeui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.ceil
import kotlin.math.max

/**
 * Shapes and rasterizes a single text line via Android StaticLayout using the
 * user's extracted PS3 Rodin TTF for Latin/Cyrillic and system fallback for
 * RTL Arabic/Persian, Devanagari Hindi, and CJK scripts.
 */
object Ps3FontFallback {
    @Volatile
    private var regularTypeface: Typeface? = null

    @Volatile
    private var boldTypeface: Typeface? = null

    fun setFonts(resourceRoot: String) {
        val regFile = File(resourceRoot, "fonts/SCE-PS3-RD-R-LATIN.TTF")
        val boldFile = File(resourceRoot, "fonts/SCE-PS3-RD-B-LATIN.TTF")
        regularTypeface = runCatching { if (regFile.isFile) Typeface.createFromFile(regFile) else null }.getOrNull()
        boldTypeface = runCatching { if (boldFile.isFile) Typeface.createFromFile(boldFile) else null }.getOrNull()
    }

    private fun needsSystemScript(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (code in 0x0590..0x06FF || // Hebrew / Arabic / Persian
                code in 0x0750..0x077F ||
                code in 0x0900..0x0D7F || // Devanagari / Indic
                code in 0x2E80..0x9FFF || // CJK
                code in 0xAC00..0xD7AF || // Hangul
                code in 0xFB50..0xFEFF
            ) return true
        }
        return false
    }

    fun rasterize(text: String, fontPx: Int, bold: Boolean, maxWidthPx: Int, outWH: IntArray): ByteArray? {
        if (text.isEmpty() || fontPx <= 0) return null
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = Color.WHITE
            textSize = fontPx.toFloat()
            typeface = if (needsSystemScript(text)) {
                Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            } else {
                (if (bold) boldTypeface ?: regularTypeface else regularTypeface)
                    ?: Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            }
        }
        val measured = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
        val width = if (maxWidthPx > 0) measured.coerceAtMost(maxWidthPx) else measured
        val displayText = if (maxWidthPx > 0 && measured > maxWidthPx) {
            TextUtils.ellipsize(text, paint, maxWidthPx.toFloat(), TextUtils.TruncateAt.END).toString()
        } else {
            text
        }
        val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setMaxLines(1)
            .setIncludePad(false)
            .build()
        val w = max(1, width + 4)
        val h = max(1, layout.height + 6)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.translate(2f, 3f)
        layout.draw(canvas)

        val buf = ByteBuffer.allocateDirect(w * h * 4)
        bmp.copyPixelsToBuffer(buf)
        val bytes = ByteArray(w * h * 4)
        buf.rewind()
        buf.get(bytes)
        bmp.recycle()

        outWH[0] = w
        outWH[1] = h
        return bytes
    }
}
