// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.onboarding

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.sbro.emucorec.ui.theme.neon.neonShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The animated picture at the top of an onboarding page. */
internal enum class OnboardingScene { Console, Games, Catalog }

/**
 * A small looping animation that shows what an onboarding page is about, drawn in code like the setting
 * help previews. [compact] is for pages that have cards under the picture, so it takes less height there
 * (portrait only: in landscape every page shows the same size).
 */
@Composable
internal fun OnboardingSceneCard(
    scene: OnboardingScene,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    /** Fixes the picture's width (the caller measured the space it has); the usual caps do not apply then. */
    exactWidth: Dp? = null
) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(scene) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> time = (now - start) / 1_000_000_000f }
        }
    }
    val primary = MaterialTheme.colorScheme.primary.toArgb()
    val tertiary = MaterialTheme.colorScheme.tertiary.toArgb()
    val renderer = remember(scene) { OnboardingSceneRenderer(scene) }
    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val aspect = if (compact && !landscape) 2f else 16f / 10f
    // Keep the picture inside a share of the screen height, so a short window never loses the title.
    val share = if (compact) 0.2f else 0.3f
    // No fixed size: the picture follows the screen, so a tablet gets a big picture, not a phone-sized one.
    val maxWidth: Dp = min(configuration.screenWidthDp - 48f, configuration.screenHeightDp * share * aspect).dp
    // In landscape these one-column pages show the picture at one size on every animated page: the height left
    // above the buttons once the title and text under it are counted (a fixed reserve, so it never varies by page).
    val landscapeWidth: Dp = (((configuration.screenHeightDp - LandscapeButtonsReserveDp - LandscapeTextReserveDp)
        .coerceIn(110, 300)) * aspect).dp
    val shape = neonShape(24.dp)
    // Light themes get a light stage (backdrops, routes, marks); devices and screens stay dark, like real ones.
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        // The cap goes first: a fillMaxWidth from the caller would otherwise pin the width and the cap would do nothing.
        modifier = (
            if (exactWidth != null) Modifier.width(exactWidth)
            else if (landscape) Modifier.width(landscapeWidth)
            else Modifier.widthIn(max = maxWidth)
        ).then(modifier),
        shape = shape,
        color = if (light) MaterialTheme.colorScheme.surface else Color.Black,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (light) 0.25f else 0.35f))
    ) {
        ComposeCanvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(shape)
        ) {
            val t = time
            drawIntoCanvas { canvas ->
                renderer.draw(canvas.nativeCanvas, size.width, size.height, t, density, primary, tertiary, light)
            }
        }
    }
}

/** Height of the page indicator and the Back/Next buttons under the pages, and of the title and text under a picture. */
private const val LandscapeButtonsReserveDp = 150 + 32
private const val LandscapeTextReserveDp = 200

private class OnboardingSceneRenderer(private val scene: OnboardingScene) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val path2 = Path()
    private val rect = RectF()
    private var d = 1f
    private var light = false

    fun draw(c: Canvas, w: Float, h: Float, t: Float, density: Float, primary: Int, tertiary: Int, light: Boolean = false) {
        d = density
        this.light = light
        when (scene) {
            OnboardingScene.Console -> console(c, w, h, t, primary, tertiary)
            OnboardingScene.Games -> games(c, w, h, t, primary, tertiary)
            OnboardingScene.Catalog -> catalog(c, w, h, t, primary, tertiary)
        }
    }

    // ---- shared bits ----

    /** Marks drawn straight on the stage: white on the dark stage, deep slate on the light one. */
    private fun ink(alpha: Float): Int = withAlpha(if (light) 0xFF334155.toInt() else 0xFFFFFFFF.toInt(), alpha)

    private fun backdrop(c: Canvas, w: Float, h: Float, accent: Int) {
        fill.color = 0xFF000000.toInt()
        fill.shader = if (light) {
            LinearGradient(0f, 0f, 0f, h, mix(0xFFF8FAFD.toInt(), accent, 0.10f), 0xFFE6ECF4.toInt(), Shader.TileMode.CLAMP)
        } else {
            LinearGradient(0f, 0f, 0f, h, mix(0xFF0B0E16.toInt(), accent, 0.22f), 0xFF06070B.toInt(), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, fill)
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(w * 0.5f, h * 0.35f, max(w, h) * 0.6f, withAlpha(accent, if (light) 0.16f else 0.28f), 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    private fun star(p: Path, cx: Float, cy: Float, outer: Float, inner: Float, points: Int, rot: Float) {
        p.reset()
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outer else inner
            val a = rot - PI.toFloat() / 2 + i * PI.toFloat() / points
            val x = cx + cos(a) * r
            val y = cy + sin(a) * r
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    private fun sparkle(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        star(path2, cx, cy, r, r * 0.28f, 4, 0f)
        fill.color = color
        c.drawPath(path2, fill)
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Float) {
        fill.color = 0xFF000000.toInt()
        fill.shader = RadialGradient(x, y, r, withAlpha(color, alpha), 0, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill)
        fill.shader = null
    }

    private fun bez(a: Float, b: Float, c: Float, q: Float) = (1 - q) * (1 - q) * a + 2 * (1 - q) * q * b + q * q * c

    private fun disc(c: Canvas, x: Float, y: Float, r: Float, spin: Float, squash: Float, accent: Int) {
        c.save()
        c.translate(x, y)
        c.scale(1f, squash)
        fill.color = 0xFF000000.toInt()
        fill.shader = SweepGradient(0f, 0f, intArrayOf(0xFFE5E9F0.toInt(), mix(0xFFE5E9F0.toInt(), accent, 0.5f), 0xFF9AA4B2.toInt(), 0xFFE5E9F0.toInt(), mix(0xFFE5E9F0.toInt(), accent, 0.5f), 0xFF9AA4B2.toInt(), 0xFFE5E9F0.toInt()), null)
        c.save()
        c.rotate(spin)
        c.drawCircle(0f, 0f, r, fill)
        c.restore()
        fill.shader = null
        fill.color = 0xFF0B0E16.toInt()
        c.drawCircle(0f, 0f, r * 0.22f, fill)
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.5f)
        stroke.strokeWidth = 1f * d
        c.drawCircle(0f, 0f, r, stroke)
        c.drawCircle(0f, 0f, r * 0.34f, stroke)
        c.restore()
    }

    // ---- Console: a slim console over flowing ribbons, a many-core chip pulsing, a disc spinning in ----

    private fun console(c: Canvas, w: Float, h: Float, t: Float, accent: Int, second: Int) {
        backdrop(c, w, h, accent)
        val period = 6f
        val p = (t % period) / period
        // Flowing wave ribbons across the whole picture.
        for (k in 0 until 4) {
            path.reset()
            for (i in 0..30) {
                val x = w * i / 30f
                val y = h * (0.3f + 0.17f * k) + sin(i * 0.38f + t * (0.7f + 0.15f * k) + k * 1.7f) * h * 0.06f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            stroke.color = withAlpha(if (k % 2 == 0) accent else second, 0.2f)
            stroke.strokeWidth = (2f + k) * d
            c.drawPath(path, stroke)
        }
        // The console: long, slim and slightly curved on top.
        val cx = w * 0.3f
        val cy = h * 0.62f
        val cw = w * 0.4f
        val ch = cw * 0.2f
        val land = ease(((p - 0.04f) / 0.14f).coerceIn(0f, 1f))
        val off = (1f - land) * h * 0.15f
        glow(c, cx, cy + ch * 1.1f, cw * 0.7f, accent, 0.16f + 0.2f * land)
        c.save()
        c.translate(0f, off)
        path.reset()
        path.moveTo(cx - cw / 2, cy + ch / 2)
        path.lineTo(cx - cw / 2, cy - ch * 0.1f)
        path.quadTo(cx - cw / 2, cy - ch / 2, cx - cw * 0.4f, cy - ch / 2)
        path.lineTo(cx + cw * 0.4f, cy - ch / 2)
        path.quadTo(cx + cw / 2, cy - ch / 2, cx + cw / 2, cy - ch * 0.1f)
        path.lineTo(cx + cw / 2, cy + ch / 2)
        path.close()
        // The disc spins in above the slot before the console is drawn over its lower half.
        val dp = ((p - 0.2f) / 0.34f).coerceIn(0f, 1f)
        val slotY = cy - ch * 0.5f
        if (dp < 1f) {
            val dy = lerp(cy - ch * 3.1f, slotY + ch * 0.05f, ease(dp))
            c.save()
            rect.set(0f, 0f, w, slotY + ch * 0.3f)
            c.clipRect(rect)
            disc(c, cx + cw * 0.05f, dy, ch * 1.15f, t * 380f, 0.38f, accent)
            c.restore()
        }
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(0f, cy - ch / 2, 0f, cy + ch / 2, 0xFF353B4B.toInt(), 0xFF141821.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, fill)
        fill.shader = null
        stroke.color = withAlpha(accent, 0.45f)
        stroke.strokeWidth = 1.4f * d
        c.drawPath(path, stroke)
        // Gloss and the disc slot.
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(cx - cw / 2, 0f, cx + cw * 0.1f, 0f, 0x22FFFFFF, 0, Shader.TileMode.CLAMP)
        rect.set(cx - cw * 0.47f, cy - ch * 0.46f, cx + cw * 0.3f, cy - ch * 0.2f)
        c.drawRoundRect(rect, 3 * d, 3 * d, fill)
        fill.shader = null
        fill.color = 0xFF05070B.toInt()
        rect.set(cx - cw * 0.34f, cy - ch * 0.08f, cx + cw * 0.34f, cy + ch * 0.04f)
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        val ledOn = dp >= 1f
        fill.color = if (ledOn) 0xFF4ADE80.toInt() else 0xFFEF4444.toInt()
        c.drawCircle(cx + cw * 0.4f, cy + ch * 0.28f, 2.2f * d, fill)
        fill.color = 0x55FFFFFF
        for (k in 0 until 3) c.drawCircle(cx - cw * 0.42f + k * cw * 0.04f, cy + ch * 0.28f, 1.3f * d, fill)
        c.restore()
        // Link from the console to the chip.
        val chipX = w * 0.74f
        val chipY = h * 0.5f
        val link = pointLink(cx + cw / 2, cy - ch * 0.1f + off, chipX - w * 0.16f, chipY)
        stroke.color = withAlpha(accent, 0.3f)
        stroke.strokeWidth = 1.6f * d
        c.drawPath(link, stroke)
        for (k in 0 until 3) {
            val q = (t * 0.45f + k / 3f) % 1f
            val pm = android.graphics.PathMeasure(link, false)
            val pos = FloatArray(2)
            pm.getPosTan(pm.length * q, pos, null)
            fill.color = ink(1f)
            c.drawCircle(pos[0], pos[1], 2.1f * d, fill)
        }
        // The many-core chip: one big main core and seven lanes.
        val chipW = w * 0.36f
        val chipH = h * 0.72f
        rect.set(chipX - chipW / 2, chipY - chipH / 2, chipX + chipW / 2, chipY + chipH / 2)
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, 0xFF2A2F3A.toInt(), 0xFF12151C.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, 8 * d, 8 * d, fill)
        fill.shader = null
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.2f)
        stroke.strokeWidth = 1f * d
        c.drawRoundRect(rect, 8 * d, 8 * d, stroke)
        fill.color = 0xFFB8C2CC.toInt()
        for (k in 0 until 8) {
            val yy = rect.top + chipH * (k + 0.5f) / 8f
            c.drawRect(rect.left - 4 * d, yy - 1.2f * d, rect.left, yy + 1.2f * d, fill)
            c.drawRect(rect.right, yy - 1.2f * d, rect.right + 4 * d, yy + 1.2f * d, fill)
        }
        // Main core.
        val mcx = chipX - chipW * 0.27f
        val mr = chipW * 0.17f
        val beat = 0.55f + 0.45f * sin(t * 2.6f)
        glow(c, mcx, chipY, mr * 2.6f, accent, 0.5f * beat)
        rect.set(mcx - mr, chipY - mr, mcx + mr, chipY + mr)
        fill.color = mix(0xFF1C2330.toInt(), accent, 0.4f + 0.3f * beat)
        c.drawRoundRect(rect, 4 * d, 4 * d, fill)
        stroke.color = withAlpha(0xFFFFFFFF.toInt(), 0.4f)
        c.drawRoundRect(rect, 4 * d, 4 * d, stroke)
        // Seven smaller lanes with pulses running along them.
        val laneL = chipX - chipW * 0.02f
        val laneR = chipX + chipW * 0.43f
        val laneH = chipH * 0.075f
        for (k in 0 until 7) {
            val yy = chipY - chipH * 0.38f + chipH * 0.76f * k / 6f
            rect.set(laneL, yy - laneH / 2, laneR, yy + laneH / 2)
            fill.color = 0xFF0E1118.toInt()
            c.drawRoundRect(rect, 2 * d, 2 * d, fill)
            stroke.color = withAlpha(second, 0.25f)
            c.drawRoundRect(rect, 2 * d, 2 * d, stroke)
            val q = (t * 0.6f + k * 0.21f) % 1f
            val px = laneL + (laneR - laneL) * q
            fill.color = 0xFF000000.toInt()
            fill.shader = LinearGradient(px - (laneR - laneL) * 0.25f, 0f, px, 0f, 0, if (k % 2 == 0) accent else second, Shader.TileMode.CLAMP)
            rect.set(max(laneL, px - (laneR - laneL) * 0.25f), yy - laneH / 2, px, yy + laneH / 2)
            c.drawRoundRect(rect, 2 * d, 2 * d, fill)
            fill.shader = null
            // The lane's trace into the main core.
            stroke.color = withAlpha(second, 0.18f)
            c.drawLine(mcx + mr, chipY + (yy - chipY) * 0.25f, laneL, yy, stroke)
        }
    }

    private fun pointLink(x1: Float, y1: Float, x2: Float, y2: Float): Path {
        val l = Path()
        l.moveTo(x1, y1)
        l.cubicTo((x1 + x2) / 2, y1, (x1 + x2) / 2, y2, x2, y2)
        return l
    }

    // ---- Games: icons drop from a disc and a folder into a row; the picked one grows and the row slides ----

    private fun games(c: Canvas, w: Float, h: Float, t: Float, accent: Int, second: Int) {
        backdrop(c, w, h, accent)
        val period = 7f
        val p = (t % period) / period
        val out = 1f - ease(((p - 0.93f) / 0.07f).coerceIn(0f, 1f))
        val rowY = h * 0.68f
        val pitch = h * 0.27f
        val base = h * 0.17f
        // Sources: a disc on the left and a folder on the right.
        val dx = w * 0.16f
        val dy = h * 0.2f
        glow(c, dx, dy, h * 0.28f, accent, 0.2f)
        disc(c, dx, dy, h * 0.15f, t * 120f, 1f, accent)
        val fx = w * 0.84f
        val fy = h * 0.2f
        glow(c, fx, fy, h * 0.28f, second, 0.18f)
        rect.set(fx - h * 0.17f, fy - h * 0.1f, fx + h * 0.17f, fy + h * 0.12f)
        fill.color = mix(0xFF1B2230.toInt(), second, 0.4f)
        c.drawRoundRect(rect, 6 * d, 6 * d, fill)
        rect.set(fx - h * 0.17f, fy - h * 0.14f, fx - h * 0.02f, fy - h * 0.06f)
        c.drawRoundRect(rect, 4 * d, 4 * d, fill)
        rect.set(fx - h * 0.17f, fy - h * 0.05f, fx + h * 0.17f, fy + h * 0.12f)
        fill.color = mix(0xFF2A3446.toInt(), second, 0.55f)
        c.drawRoundRect(rect, 6 * d, 6 * d, fill)
        // The row: nine icons, the picked one moves from 3 to 5 while the row slides.
        val sel = 3f + ease(((p - 0.56f) / 0.12f).coerceIn(0f, 1f)) + ease(((p - 0.76f) / 0.12f).coerceIn(0f, 1f))
        val order = (0 until 9).sortedBy { -abs(it - sel) }
        for (i in order) {
            val start = 0.04f + ((i * 4) % 9) * 0.05f
            val q = ((p - start) / 0.2f).coerceIn(0f, 1f)
            if (q <= 0f) continue
            val e = ease(q)
            val near = max(0f, 1f - abs(i - sel))
            val grow = 1f + 0.5f * near * ease(((p - 0.5f) / 0.08f).coerceIn(0f, 1f))
            val ex = w * 0.5f + (i - sel) * pitch
            val ey = rowY - near * h * 0.04f
            val fromDisc = i % 2 == 0
            val sx = if (fromDisc) dx else fx
            val sy = if (fromDisc) dy else fy
            val x = bez(sx, (sx + ex) / 2, ex, e)
            val y = bez(sy, min(sy, ey) - h * 0.1f, ey, e * e)
            val s = base * lerp(0.5f, 1f, e) * grow * out
            if (x < -s || x > w + s) continue
            if (near > 0.01f) glow(c, x, y, s * 1.9f, accent, 0.55f * near)
            rect.set(x - s / 2, y - s / 2, x + s / 2, y + s / 2)
            coverTile(c, rect.left, rect.top, s, i * 3 + 1, t)
            if (near > 0.01f) {
                stroke.color = withAlpha(accent, near)
                stroke.strokeWidth = 2f * d
                rect.set(x - s / 2 - 2 * d, y - s / 2 - 2 * d, x + s / 2 + 2 * d, y + s / 2 + 2 * d)
                c.drawRoundRect(rect, 9 * d, 9 * d, stroke)
            }
        }
        // Title strip under the picked icon.
        val tw = pitch * 1.2f
        fill.color = ink(0.8f * out)
        rect.set(w * 0.5f - tw / 2, rowY + base * 0.95f, w * 0.5f + tw / 2, rowY + base * 0.95f + 5 * d)
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        fill.color = ink(0.35f * out)
        rect.set(w * 0.5f - tw * 0.3f, rowY + base * 0.95f + 10 * d, w * 0.5f + tw * 0.3f, rowY + base * 0.95f + 14 * d)
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
    }

    /** A square game tile in the row. */
    private fun coverTile(c: Canvas, x: Float, y: Float, s: Float, seed: Int, t: Float) {
        coverArt(c, x, y, s, s, seed, t)
    }

    // ---- Catalog: a trailer plays, screenshots fan out in an arc and a details panel slides in ----

    private fun shot(c: Canvas, x: Float, y: Float, sw: Float, sh: Float, seed: Int, t: Float) {
        val i = ((seed % 8) + 8) % 8
        val light = coverPalettes[i * 2]
        val dark = coverPalettes[i * 2 + 1]
        c.save()
        rect.set(x, y, x + sw, y + sh)
        path.reset()
        path.addRoundRect(rect, 5 * d, 5 * d, Path.Direction.CW)
        c.clipPath(path)
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(x, y, x, y + sh, mix(dark, light, 0.55f), dark, Shader.TileMode.CLAMP)
        c.drawRect(rect, fill)
        fill.shader = null
        fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.85f)
        c.drawCircle(x + sw * 0.7f, y + sh * 0.3f, sh * 0.13f, fill)
        val off = t * sw * 0.3f
        path2.reset()
        path2.moveTo(x, y + sh)
        for (k in 0..16) {
            val px = x + sw * k / 16f
            path2.lineTo(px, y + sh * (0.66f + 0.12f * sin((px + off) / sw * 8f + seed) + 0.05f * sin((px + off) / sw * 21f)))
        }
        path2.lineTo(x + sw, y + sh)
        path2.close()
        fill.color = withAlpha(0xFF05080C.toInt(), 0.85f)
        c.drawPath(path2, fill)
        c.restore()
    }

    private fun catalog(c: Canvas, w: Float, h: Float, t: Float, accent: Int, second: Int) {
        backdrop(c, w, h, accent)
        val period = 6.5f
        val p = (t % period) / period
        val out = 1f - ease(((p - 0.94f) / 0.06f).coerceIn(0f, 1f))
        // Trailer thumbnail, top left.
        val vl = w * 0.05f
        val vt = h * 0.08f
        val vw = w * 0.46f
        val vh = h * 0.42f
        glow(c, vl + vw / 2, vt + vh / 2, vw * 0.7f, accent, 0.18f)
        shot(c, vl, vt, vw, vh, 5, t * 1.7f)
        stroke.color = ink(0.35f)
        stroke.strokeWidth = 1.2f * d
        rect.set(vl, vt, vl + vw, vt + vh)
        c.drawRoundRect(rect, 5 * d, 5 * d, stroke)
        val vcx = vl + vw / 2
        val vcy = vt + vh * 0.46f
        val big = 1f - ease(((p - 0.1f) / 0.08f).coerceIn(0f, 1f))
        val pr = vh * (0.12f + 0.08f * big)
        fill.color = withAlpha(0xFF000000.toInt(), 0.45f)
        c.drawCircle(vcx, vcy, pr * 1.3f, fill)
        path.reset()
        path.moveTo(vcx - pr * 0.4f, vcy - pr * 0.6f)
        path.lineTo(vcx + pr * 0.7f, vcy)
        path.lineTo(vcx - pr * 0.4f, vcy + pr * 0.6f)
        path.close()
        fill.color = withAlpha(0xFFFFFFFF.toInt(), 0.4f + 0.55f * big)
        c.drawPath(path, fill)
        rect.set(vl + vw * 0.05f, vt + vh * 0.88f, vl + vw * 0.95f, vt + vh * 0.92f)
        fill.color = 0x66FFFFFF
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        rect.right = rect.left + vw * 0.9f * p
        fill.color = accent
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        c.drawCircle(rect.right, (rect.top + rect.bottom) / 2, 3.2f * d, fill)
        // Screenshots fanning out of the thumbnail's corner in an arc.
        val pivotX = w * 0.285f
        val pivotY = h * 1.06f
        val cardW = w * 0.14f
        val cardH = h * 0.4f
        val spread = ease(((p - 0.1f) / 0.3f).coerceIn(0f, 1f))
        val angles = floatArrayOf(-34f, -17f, 0f, 17f, 34f)
        for (k in 0 until 5) {
            val a = angles[k] * spread
            c.save()
            c.translate(pivotX, pivotY)
            c.rotate(a)
            c.translate(-cardW / 2, -cardH * 1.18f)
            val bobK = sin(t * 1.5f + k) * 1.5f * d
            c.translate(0f, bobK)
            c.scale(out, out)
            fill.color = withAlpha(0xFF000000.toInt(), 0.5f)
            rect.set(2 * d, 3 * d, cardW + 2 * d, cardH + 3 * d)
            c.drawRoundRect(rect, 6 * d, 6 * d, fill)
            shot(c, 0f, 0f, cardW, cardH, k * 3 + 1, t * 0.8f + k)
            stroke.color = ink(0.3f)
            stroke.strokeWidth = 1f * d
            rect.set(0f, 0f, cardW, cardH)
            c.drawRoundRect(rect, 5 * d, 5 * d, stroke)
            c.restore()
        }
        // Details panel sliding in from the right.
        val slide = ease(((p - 0.3f) / 0.2f).coerceIn(0f, 1f))
        val pl = w * 0.58f + (1f - slide) * w * 0.45f
        val pr2 = w * 0.95f + (1f - slide) * w * 0.45f
        val pt = h * 0.08f
        val pb = h * 0.92f
        c.save()
        c.scale(out, out, w * 0.77f, h * 0.5f)
        rect.set(pl, pt, pr2, pb)
        fill.color = 0xE61A1E29.toInt()
        c.drawRoundRect(rect, 12 * d, 12 * d, fill)
        stroke.color = withAlpha(accent, 0.45f)
        stroke.strokeWidth = 1.2f * d
        c.drawRoundRect(rect, 12 * d, 12 * d, stroke)
        val inL = pl + (pr2 - pl) * 0.08f
        val inW = (pr2 - pl) * 0.84f
        fill.color = 0xD9FFFFFF.toInt()
        rect.set(inL, pt + (pb - pt) * 0.08f, inL + inW * 0.8f, pt + (pb - pt) * 0.15f)
        c.drawRoundRect(rect, 3 * d, 3 * d, fill)
        fill.color = 0x59FFFFFF
        rect.set(inL, pt + (pb - pt) * 0.19f, inL + inW * 0.5f, pt + (pb - pt) * 0.235f)
        c.drawRoundRect(rect, 3 * d, 3 * d, fill)
        for (k in 0 until 5) {
            val lit = ((p - 0.4f) * 8f - k * 0.5f).coerceIn(0f, 1f)
            star(path2, inL + (pb - pt) * 0.05f + k * (pb - pt) * 0.1f, pt + (pb - pt) * 0.33f, (pb - pt) * 0.04f, (pb - pt) * 0.018f, 5, 0f)
            fill.color = mix(0xFF3A4152.toInt(), 0xFFFFC94A.toInt(), lit)
            c.drawPath(path2, fill)
        }
        for (k in 0 until 3) {
            fill.color = 0x40FFFFFF
            rect.set(inL, pt + (pb - pt) * (0.43f + k * 0.07f), inL + inW * (1f - 0.18f * k), pt + (pb - pt) * (0.465f + k * 0.07f))
            c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        }
        for (k in 0 until 2) {
            rect.set(inL + k * inW * 0.34f, pt + (pb - pt) * 0.67f, inL + k * inW * 0.34f + inW * 0.3f, pt + (pb - pt) * 0.75f)
            fill.color = withAlpha(if (k == 0) accent else second, 0.3f)
            c.drawRoundRect(rect, 4 * d, 4 * d, fill)
        }
        // A button that pulses once the panel is in.
        val pulse = if (slide >= 1f) 1f + 0.05f * sin(t * 4f) else 1f
        c.save()
        c.scale(pulse, pulse, inL + inW / 2, pt + (pb - pt) * 0.86f)
        rect.set(inL, pt + (pb - pt) * 0.8f, inL + inW, pt + (pb - pt) * 0.92f)
        fill.color = accent
        c.drawRoundRect(rect, 7 * d, 7 * d, fill)
        fill.color = 0xFFFFFFFF.toInt()
        val bcx = inL + inW / 2
        val bcy = pt + (pb - pt) * 0.86f
        val bs = (pb - pt) * 0.03f
        path.reset()
        path.moveTo(bcx - bs, bcy - bs * 0.2f)
        path.lineTo(bcx + bs, bcy - bs * 0.2f)
        path.lineTo(bcx, bcy + bs * 0.9f)
        path.close()
        c.drawPath(path, fill)
        c.restore()
        c.restore()
    }

    // ---- Cover art shared by the scenes ----

    private val coverPalettes = intArrayOf(
        0xFFF97316.toInt(), 0xFF7C2D12.toInt(),
        0xFF22D3EE.toInt(), 0xFF0E3A5B.toInt(),
        0xFFA3E635.toInt(), 0xFF1A3B1F.toInt(),
        0xFFF43F5E.toInt(), 0xFF3B0A1A.toInt(),
        0xFFFACC15.toInt(), 0xFF3D2A05.toInt(),
        0xFF38BDF8.toInt(), 0xFF101C3A.toInt(),
        0xFF86EFAC.toInt(), 0xFF123524.toInt(),
        0xFF2DD4BF.toInt(), 0xFF0B2E2B.toInt()
    )

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, color: Int) {
        path.reset()
        path.moveTo(x, y + s * 0.9f)
        path.cubicTo(x - s * 1.4f, y - s * 0.1f, x - s * 0.6f, y - s * 1.1f, x, y - s * 0.35f)
        path.cubicTo(x + s * 0.6f, y - s * 1.1f, x + s * 1.4f, y - s * 0.1f, x, y + s * 0.9f)
        path.close()
        fill.color = color
        c.drawPath(path, fill)
        stroke.color = 0xFFFFFFFF.toInt()
        stroke.strokeWidth = 1.4f * d
        c.drawPath(path, stroke)
    }

    private fun coverArt(c: Canvas, x: Float, y: Float, cw: Float, ch: Float, seed: Int, t: Float) {
        val i = ((seed % 8) + 8) % 8
        val light = coverPalettes[i * 2]
        val dark = coverPalettes[i * 2 + 1]
        c.save()
        rect.set(x, y, x + cw, y + ch)
        path.reset()
        path.addRoundRect(rect, 6 * d, 6 * d, Path.Direction.CW)
        c.clipPath(path)
        fill.color = 0xFF000000.toInt()
        fill.shader = LinearGradient(x, y, x, y + ch, dark, mix(dark, light, 0.55f), Shader.TileMode.CLAMP)
        c.drawRect(rect, fill)
        fill.shader = null
        val cx = x + cw / 2
        when (((seed * 5 / 3) % 3 + 3) % 3) {
            0 -> { // sun over hills
                fill.color = light
                c.drawCircle(cx, y + ch * 0.42f, cw * 0.24f, fill)
                fill.color = withAlpha(dark, 0.95f)
                path2.reset()
                path2.moveTo(x, y + ch * 0.72f)
                path2.lineTo(x + cw * 0.35f, y + ch * 0.5f)
                path2.lineTo(x + cw * 0.6f, y + ch * 0.66f)
                path2.lineTo(x + cw * 0.85f, y + ch * 0.52f)
                path2.lineTo(x + cw, y + ch * 0.62f)
                path2.lineTo(x + cw, y + ch)
                path2.lineTo(x, y + ch)
                path2.close()
                c.drawPath(path2, fill)
            }
            1 -> { // speed stripes
                stroke.color = withAlpha(light, 0.9f)
                stroke.strokeWidth = ch * 0.035f
                for (k in 0 until 4) {
                    val yy = y + ch * (0.35f + k * 0.09f)
                    c.drawLine(x - cw * 0.1f + k * cw * 0.08f, yy + cw * 0.2f, x + cw * 1.1f, yy - cw * 0.25f, stroke)
                }
            }
            else -> { // emblem
                fill.color = light
                star(path2, cx, y + ch * 0.5f, cw * 0.28f, cw * 0.12f, 6, t * 0.4f)
                c.drawPath(path2, fill)
                stroke.color = withAlpha(light, 0.5f)
                stroke.strokeWidth = 1.2f * d
                c.drawCircle(cx, y + ch * 0.5f, cw * 0.36f, stroke)
            }
        }
        // Header band and a title strip, like a boxed game.
        fill.color = 0xE6101114.toInt()
        c.drawRect(x, y, x + cw, y + ch * 0.1f, fill)
        fill.color = 0x40FFFFFF
        c.drawRect(x + cw * 0.08f, y + ch * 0.035f, x + cw * 0.36f, y + ch * 0.065f, fill)
        fill.color = 0xD9FFFFFF.toInt()
        rect.set(x + cw * 0.12f, y + ch * 0.8f, x + cw * 0.88f, y + ch * 0.86f)
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        fill.color = 0x80FFFFFF.toInt()
        rect.set(x + cw * 0.25f, y + ch * 0.89f, x + cw * 0.75f, y + ch * 0.92f)
        c.drawRoundRect(rect, 2 * d, 2 * d, fill)
        c.restore()
    }

    private fun ease(x: Float) = x * x * (3f - 2f * x)

    private fun withAlpha(color: Int, alpha: Float): Int =
        (((color ushr 24) * alpha.coerceIn(0f, 1f)).toInt() shl 24) or (color and 0xFFFFFF)

    private fun mix(a: Int, b: Int, f: Float): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) * (1f - f) + ((b shr s) and 0xFF) * f).toInt() shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}
