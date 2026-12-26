// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import android.graphics.Paint
import android.graphics.RectF
import com.sbro.emucorec.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Help previews for the RPCS3 performance overlay details, the shader loading dialog, frame generation,
 * the Cardboard VR picture and the 3D display modes. The overlay options are drawn on the miniature game
 * with a small panel standing in for the real overlay; the rest are diagrams.
 */

private const val GPU = Ck.GOLD
private const val CPU = Ck.TEAL

private fun P3.sceneAt(scene: MiniScene, o: SceneOptions = GfxKit.PLAIN) = scene.draw(c, w, h, t, o)

// ---- The overlay panel ----------------------------------------------------------------------------

/**
 * A stand-in for the performance overlay with its top left corner at ([left], [top]) pixels. [graph] is 0 for
 * none, 1 for the frame rate graph and 2 for the frame time graph; [points] is how many samples the graph
 * shows and [detail] how many annotations it carries (0..3). Returns the panel's width and height.
 */
private fun P3.overlayPanel(
    left: Float, top: Float, opacity: Float = 0.92f, header: Boolean = false, graph: Int = 0,
    points: Int = 40, detail: Int = 0, fps: Int = 60, sizeScale: Float = 1f
): Pair<Float, Float> {
    val rowH = 5.6f * u * sizeScale
    val pad = 2f * u * sizeScale
    val wd = 42f * u * sizeScale
    val rows = 3 + if (header) 2 else 0
    val gh = if (graph > 0) 13f * u * sizeScale else 0f
    val ht = pad * 2f + rows * rowH + gh
    MiscKit.rr(c, left, top, left + wd, top + ht, 2.4f * u, Ck.alpha(0xFF08121C.toInt(), opacity))
    MiscKit.rrStroke(c, left, top, left + wd, top + ht, 2.4f * u, Ck.alpha(Ck.WHITE, 0.14f * opacity), 1.1f * d)
    var y = top + pad + rowH / 2f
    val size = 3.8f * u * sizeScale
    val ink = Ck.alpha(Ck.INK, opacity)
    if (header) {
        Ck.label(c, "EmuCoreC 1.0", left + pad, y, size, Ck.alpha(Ck.GOLD, opacity), Paint.Align.LEFT)
        y += rowH
    }
    Ck.label(c, "FPS: $fps", left + pad, y, size, Ck.alpha(Ck.GREEN, opacity), Paint.Align.LEFT)
    y += rowH
    Ck.label(c, "16.7 ms", left + pad, y, size, ink, Paint.Align.LEFT)
    y += rowH
    Ck.label(c, "CPU 41%  GPU 33%", left + pad, y, size, Ck.alpha(Ck.MUTED, opacity), Paint.Align.LEFT)
    y += rowH
    if (header) {
        Ck.label(c, "Vulkan  Adreno", left + pad, y, size, Ck.alpha(Ck.TEAL, opacity), Paint.Align.LEFT)
        y += rowH
    }
    if (graph > 0) {
        val gl = left + pad
        val gr = left + wd - pad
        val gt = y - rowH * 0.2f
        val gb = top + ht - pad
        MiscKit.rr(c, gl, gt, gr, gb, 1f * u, Ck.alpha(Ck.WHITE, 0.07f * opacity))
        Ck.stroke.color = Ck.alpha(if (graph == 1) Ck.GREEN else Ck.AMBER, opacity)
        Ck.stroke.strokeWidth = max(1f, 0.55f * u)
        val n = points.coerceIn(3, 60)
        var lx = gl
        var ly = gb
        for (i in 0 until n) {
            val k = i / (n - 1f)
            val xx = gl + (gr - gl) * k
            val base = 0.55f + 0.2f * sin(k * 9f + (t * 0.6f))
            val jitter = (GfxKit.hash(i * 5 + 3) - 0.5f) * 0.3f
            val yy = gb - (gb - gt) * (base + jitter).coerceIn(0.1f, 0.95f)
            if (i > 0) c.drawLine(lx, ly, xx, yy, Ck.stroke)
            lx = xx
            ly = yy
        }
        if (detail >= 1) {
            Ck.label(c, "max", gr - 1f * u, gt + 2f * u, 2.8f * u, Ck.alpha(Ck.GOLD, opacity), Paint.Align.RIGHT)
            Ck.label(c, "min", gr - 1f * u, gb - 2f * u, 2.8f * u, Ck.alpha(Ck.GOLD, opacity), Paint.Align.RIGHT)
        }
        if (detail >= 2) {
            Ck.stroke.pathEffect = Ck.dashed()
            Ck.stroke.color = Ck.alpha(Ck.WHITE, 0.5f * opacity)
            c.drawLine(gl, (gt + gb) / 2f, gr, (gt + gb) / 2f, Ck.stroke)
            Ck.stroke.pathEffect = null
            Ck.label(c, "avg", gl + 1f * u, (gt + gb) / 2f - 2f * u, 2.8f * u, Ck.alpha(Ck.WHITE, 0.8f * opacity), Paint.Align.LEFT)
        }
        if (detail >= 3) {
            Ck.label(c, "1%", gl + 1f * u, gb - 2f * u, 2.8f * u, Ck.alpha(Ck.RED, opacity), Paint.Align.LEFT)
        }
    }
    return wd to ht
}

private fun overlayPreview(
    labels: Pair<Int, Int>? = null, labelText: PreviewLabelText? = null,
    body: P3.(MiniScene) -> Unit
) = p3Scene(labels, labelText) { scene ->
    sceneAt(scene)
    body(scene)
}

private val centerHPreview = overlayPreview(P3_OFF_ON) {
    val wd = 42f * u
    overlayPanel(sel(px(4f), (w - wd) / 2f), py(7f))
}

private val centerVPreview = overlayPreview(P3_OFF_ON) {
    val ht = 22.4f * u
    overlayPanel(px(4f), sel(py(7f), (h - ht) / 2f))
}

private val marginHPreview = overlayPreview(labelText = previewTexts("4%", "20%")) {
    val left = px(sel(4f, 20f))
    overlayPanel(left, py(8f))
    Ck.arrow(c, 0f, py(6f), left, py(6f), Ck.alpha(Ck.TEAL, 0.9f), 1.6f * d)
}

private val marginVPreview = overlayPreview(labelText = previewTexts("7%", "30%")) {
    val top = py(sel(7f, 30f))
    overlayPanel(px(4f), top)
    Ck.arrow(c, px(2f), 0f, px(2f), top, Ck.alpha(Ck.TEAL, 0.9f), 1.6f * d)
}

private val overlayOpacityPreview = overlayPreview(labelText = previewTexts("30%", "100%")) {
    overlayPanel(px(4f), py(7f), opacity = sel(0.3f, 1f))
}

private val overlayHeaderPreview = overlayPreview(P3_OFF_ON) {
    overlayPanel(px(4f), py(7f), header = after)
}

private fun graphPreview(kind: Int) = overlayPreview(P3_OFF_ON) {
    overlayPanel(px(4f), py(7f), graph = if (after) kind else 0)
}

private fun datapointsPreview(kind: Int, low: Int, high: Int) = overlayPreview(labelText = previewTexts("$low", "$high")) {
    overlayPanel(px(4f), py(7f), graph = kind, points = sel(low, high).coerceAtMost(60) / (if (high > 60) 4 else 1))
}

private fun graphDetailPreview(kind: Int) = overlayPreview(labelText = coreChoices("minimal", "all")) {
    overlayPanel(px(4f), py(7f), graph = kind, detail = sel(0, 3))
}

private val metricsIntervalPreview = overlayPreview(labelText = previewTexts("50 ms", "1000 ms")) {
    val period = sel(0.12f, 1f)
    val fps = 54 + (GfxKit.hash((t / period).toInt() * 3 + 1) * 9f).toInt()
    overlayPanel(px(4f), py(7f), fps = fps)
}

private val windowSpacePreview = p3Scene(P3_OFF_ON) { scene ->
    // The picture sits inside black bars; the overlay is placed against the game area, or the whole window.
    c.drawColor(Ck.BLACK)
    val gl = w * 0.14f
    c.save()
    c.translate(gl, 0f)
    scene.draw(c, w * 0.72f, h, t, GfxKit.PLAIN)
    c.restore()
    overlayPanel(if (after) px(1.5f) else gl + px(3f), py(7f), sizeScale = 0.8f)
    pill(sel("game", "window"), 50f, 90f, tone())
}

// ---- Shader loading dialog ------------------------------------------------------------------------

private fun P3.loadingCard() {
    MiscKit.rr(c, px(30f), py(36f), px(70f), py(66f), 3f * u, Ck.alpha(0xFF0E151F.toInt(), 0.92f))
    Ck.label(c, "…", px(50f), py(46f), 6f * u, Ck.INK)
    meter(50f, 58f, 28f, loop(2.5f), Ck.TEAL)
}

private val dialogBlurPreview = p3Scene(labelText = previewTexts("0", "100")) { scene ->
    if (after) GfxShots.micro.draw(c, scene, w, h, t) else sceneAt(scene)
    loadingCard()
}

private val dialogDarkenPreview = p3Scene(labelText = previewTexts("0", "100")) { scene ->
    sceneAt(scene)
    MiscKit.rr(c, 0f, 0f, w, h, 0f, Ck.alpha(Ck.BLACK, sel(0f, 0.78f)))
    loadingCard()
}

private val dialogBackgroundPreview = p3Scene(P3_OFF_ON) { scene ->
    if (after) sceneAt(scene) else {
        val r = RectF(0f, 0f, w, h)
        MiscKit.rr(c, r.left, r.top, r.right, r.bottom, 0f, 0xFF10161F.toInt())
    }
    MiscKit.rr(c, 0f, 0f, w, h, 0f, Ck.alpha(Ck.BLACK, if (after) 0.35f else 0f))
    loadingCard()
}

// ---- Frame generation -----------------------------------------------------------------------------

private val frameGenPreview = p3Diagram(labelText = coreChoices("off", "x2")) {
    // Generated frames are slotted between the game's own, doubling what the screen shows.
    val n = 5
    for (i in 0 until n) {
        val x = 18f + i * 16f
        block(x, 34f, 10f, 14f, Ck.TEAL, 0.95f)
        if (after && i < n - 1) {
            MiscKit.rr(c, px(x + 8f) - 4.5f * u, py(34f) - 6.5f * u, px(x + 8f) + 4.5f * u, py(34f) + 6.5f * u, 1.6f * u, Ck.alpha(Ck.GREEN, 0.35f))
            MiscKit.rrStroke(c, px(x + 8f) - 4.5f * u, py(34f) - 6.5f * u, px(x + 8f) + 4.5f * u, py(34f) + 6.5f * u, 1.6f * u, Ck.GREEN, 1.4f * d)
        }
    }
    pill(sel("30", "60"), 50f, 64f, tone())
    icon(Ck.ICON_FF, 16f, 64f, 5f, tone())
}

private val frameGenPerformancePreview = p3Diagram(P3_OFF_ON) {
    // Lighter shaders cost less time per generated frame and look slightly rougher.
    tradeoff(sel(0.55f, 0.9f), sel(1f, 0.72f), y = 30f)
    block(52f, 66f, 26f, 11f, tone(), 0.9f, sel("full", "light"), 4.2f, Ck.BLACK)
}

private val flowScalePreview = p3Diagram(labelText = previewTexts("100%", "50%")) {
    // Motion analysis on a fine or a coarse grid of cells, each with an arrow for where things move.
    val cols = sel(8, 4)
    val rows = sel(4, 2)
    val gl = w * 0.15f
    val gt = py(14f)
    val cell = w * 0.7f / cols
    for (j in 0 until rows) for (i in 0 until cols) {
        val x0 = gl + i * cell
        val y0 = gt + j * cell
        MiscKit.rrStroke(c, x0 + 1f, y0 + 1f, x0 + cell - 1f, y0 + cell - 1f, cell * 0.12f, Ck.alpha(Ck.MUTED, 0.5f), 1f * d)
        Ck.arrow(c, x0 + cell * 0.25f, y0 + cell * 0.5f, x0 + cell * 0.75f, y0 + cell * 0.5f, Ck.alpha(Ck.TEAL, 0.9f), max(1f, cell * 0.07f))
    }
    gauge(52f, 92f, 6f, sel(0.55f, 0.9f), tone())
}

private val targetRatePreview = p3Diagram(labelText = previewTexts("0", "120")) {
    // A fixed multiplier (30 → 60), or a target in Hz that the generated frames are timed to reach.
    readout(sel("60", "120"), "Hz", 50f, 34f, tone(), 10f)
    pill(sel("30 × 2", "target"), 50f, 62f, Ck.MUTED)
    mark(after, 88f, 34f)
}

private val losslessPathPreview = p3Diagram(P3_OFF_ON) {
    // The path to the user's own Lossless Scaling file, which the shaders are built from.
    block(26f, 34f, 30f, 16f, if (after) Ck.AMBER else 0xFF2D3646.toInt(), 0.9f, "Lossless.dll", 3.6f, Ck.BLACK)
    if (after) {
        flow(42f, 34f, 70f, 34f, Ck.GREEN, 2)
        ok(86f, 34f)
        pill(".dll", 26f, 56f, Ck.AMBER)
    } else {
        empty(26f, 34f, 34f, 20f)
        no(86f, 34f)
    }
}

// ---- Cardboard VR ---------------------------------------------------------------------------------

/** A phone held sideways, showing one picture or one per eye; sizes are 0..1 of each half. */
private fun P3.vrScreen(twin: Boolean, size: Float, spacing: Float, lift: Float) {
    val hw = 44f * u
    val hh = 24f * u
    val cx = px(50f)
    val cy = py(40f)
    MiscKit.rr(c, cx - hw - 2f * u, cy - hh - 2f * u, cx + hw + 2f * u, cy + hh + 2f * u, 4f * u, Ck.BODY)
    MiscKit.rr(c, cx - hw, cy - hh, cx + hw, cy + hh, 2.4f * u, Ck.SCREEN)
    if (!twin) {
        tmpRect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        MiscKit.game(c, tmpRect, t, 1f, 2f * u)
        return
    }
    Ck.stroke.color = Ck.alpha(Ck.WHITE, 0.2f)
    Ck.stroke.strokeWidth = 1f * d
    c.drawLine(cx, cy - hh, cx, cy + hh, Ck.stroke)
    for (eye in 0..1) {
        val hx = cx + (if (eye == 0) -hw / 2f else hw / 2f)
        val gap = spacing * hw * 0.26f * (if (eye == 0) 1f else -1f)
        val pw = hw / 2f * size
        val ph = hh * size
        val ex = hx + gap
        val ey = cy - lift * hh * 0.5f
        tmpRect.set(ex - pw, ey - ph, ex + pw, ey + ph)
        MiscKit.game(c, tmpRect, t, 1f, 1.4f * u)
    }
}

private val tmpRect = RectF()

private fun tenths(v: Float): String {
    val k = (v * 10f + 0.5f).toInt()
    return "${k / 10}.${k % 10}"
}

private val cardboardPreview = p3Diagram(P3_OFF_ON) {
    vrScreen(twin = after, size = 0.85f, spacing = 0.2f, lift = 0f)
    if (after) pill("L · R", 50f, 82f, Ck.TEAL)
}

private val vrSizePreview = p3Diagram(labelText = previewTexts("60%", "100%")) {
    vrScreen(twin = true, size = sel(0.6f, 1f), spacing = 0f, lift = 0f)
}

private val vrSpacingPreview = p3Diagram(labels = P3_LESS_MORE) {
    vrScreen(twin = true, size = 0.7f, spacing = sel(0.1f, 1f), lift = 0f)
    arrow(40f, 80f, 60f, 80f, Ck.TEAL)
}

private val vrHeightPreview = p3Diagram(labels = P3_LESS_MORE) {
    vrScreen(twin = true, size = 0.7f, spacing = 0.2f, lift = sel(-0.9f, 0.9f))
    arrow(50f, 82f, 50f, 72f, Ck.TEAL)
}

// ---- 3D display -----------------------------------------------------------------------------------

/** Two views of the miniature game: [mode] 0 plain, 1 side by side, 2 over under, 3 anaglyph, 4 interlaced. */
private fun P3.stereo(mode: Int) {
    val cx = px(50f)
    val cy = py(38f)
    val gw = 52f * u
    val gh = 29f * u
    when (mode) {
        0 -> {
            tmpRect.set(cx - gw / 2f, cy - gh / 2f, cx + gw / 2f, cy + gh / 2f)
            MiscKit.game(c, tmpRect, t, 1f, 1.6f * u)
        }
        1 -> for (e in 0..1) {
            val x = cx + (e - 0.5f) * gw * 0.54f
            tmpRect.set(x - gw * 0.26f, cy - gh * 0.5f, x + gw * 0.26f, cy + gh * 0.5f)
            MiscKit.game(c, tmpRect, t, 1f, 1.4f * u)
        }
        2 -> for (e in 0..1) {
            val y = cy + (e - 0.5f) * gh * 0.5f
            tmpRect.set(cx - gw / 2f, y - gh * 0.24f, cx + gw / 2f, y + gh * 0.24f)
            MiscKit.game(c, tmpRect, t, 1f, 1.4f * u)
        }
        3 -> for (e in 0..1) {
            val x = cx + (e - 0.5f) * 3.6f * u
            tmpRect.set(x - gw / 2f, cy - gh / 2f, x + gw / 2f, cy + gh / 2f)
            MiscKit.game(c, tmpRect, t, if (e == 0) 1f else 0.7f, 1.6f * u)
            MiscKit.rr(c, tmpRect.left, tmpRect.top, tmpRect.right, tmpRect.bottom, 1.6f * u, Ck.alpha(if (e == 0) Ck.RED else Ck.TEAL, 0.38f))
        }
        else -> {
            tmpRect.set(cx - gw / 2f, cy - gh / 2f, cx + gw / 2f, cy + gh / 2f)
            MiscKit.game(c, tmpRect, t, 1f, 1.6f * u)
            var y = tmpRect.top
            while (y < tmpRect.bottom) {
                Ck.fill.color = Ck.alpha(Ck.BLACK, 0.45f)
                c.drawRect(tmpRect.left, y, tmpRect.right, y + 1.1f * u, Ck.fill)
                y += 2.2f * u
            }
        }
    }
}

private val stereoEnabledPreview = p3Diagram(P3_OFF_ON) {
    stereo(if (after) 3 else 0)
    if (after) {
        MiscKit.rr(c, px(36f), py(66f), px(64f), py(80f), 2f * u, Ck.alpha(0xFF0E151F.toInt(), 0.8f))
        dot(43f, 73f, 3f, Ck.RED)
        dot(57f, 73f, 3f, Ck.TEAL)
    }
}

private val stereoModePreview = p3Diagram(labelText = coreChoices("side_by_side", "anaglyph_red_cyan")) {
    stereo(sel(1, 3))
}

private fun anaglyphMatrix(right: Boolean) = p3Diagram(labelText = coreChoices("anaglyph_red_cyan", "anaglyph_custom")) {
    // A 3x3 colour matrix for one eye: each row says how much of red, green and blue goes into that colour.
    val base = if (right) arrayOf(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, 0f, 1f))
    else arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f))
    val custom = if (right) arrayOf(floatArrayOf(0.1f, 0f, 0f), floatArrayOf(0f, 0.9f, 0.1f), floatArrayOf(0f, 0.2f, 0.8f))
    else arrayOf(floatArrayOf(0.7f, 0.3f, 0f), floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0.1f))
    val m = if (after) custom else base
    val rowColors = intArrayOf(Ck.RED, Ck.GREEN, Ck.BLUE)
    for (r in 0..2) for (cI in 0..2) {
        val v = m[r][cI]
        val x = 34f + cI * 16f
        val y = 20f + r * 15f
        block(x, y, 13f, 11f, Ck.mixColor(0xFF1E2733.toInt(), rowColors[cI], v), 1f, tenths(v), 3.8f, if (v > 0.5f) Ck.BLACK else Ck.INK)
    }
    block(14f, 20f + 15f, 7f, 11f, if (right) Ck.TEAL else Ck.RED, 0.9f, if (right) "R" else "L", 4.6f, Ck.BLACK)
}

internal val ps3OverlayEntries: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        R.string.core_help_video_performance_overlay_center_horizontally to centerHPreview,
        R.string.core_help_video_performance_overlay_center_vertically to centerVPreview,
        R.string.core_help_video_performance_overlay_horizontal_margin to marginHPreview,
        R.string.core_help_video_performance_overlay_vertical_margin to marginVPreview,
        R.string.core_help_video_performance_overlay_opacity to overlayOpacityPreview,
        R.string.core_help_video_performance_overlay_show_header to overlayHeaderPreview,
        R.string.core_help_video_performance_overlay_enable_framerate_graph to graphPreview(1),
        R.string.core_help_video_performance_overlay_enable_frametime_graph to graphPreview(2),
        R.string.core_help_video_performance_overlay_framerate_datapoints to datapointsPreview(1, 10, 100),
        R.string.core_help_video_performance_overlay_frametime_datapoints to datapointsPreview(2, 10, 200),
        R.string.core_help_video_performance_overlay_framerate_graph_detail_level to graphDetailPreview(1),
        R.string.core_help_video_performance_overlay_frametime_graph_detail_level to graphDetailPreview(2),
        R.string.core_help_video_performance_overlay_metrics_update_interval_ms to metricsIntervalPreview,
        R.string.core_help_video_performance_overlay_use_window_space to windowSpacePreview,

        R.string.core_help_video_shader_loading_dialog_blur_effect_strength to dialogBlurPreview,
        R.string.core_help_video_shader_loading_dialog_darkening_effect_strength to dialogDarkenPreview,
        R.string.core_help_video_shader_loading_dialog_allow_custom_background to dialogBackgroundPreview,

        R.string.core_help_video_frame_generation to frameGenPreview,
        R.string.core_help_video_frame_generation_performance_mode to frameGenPerformancePreview,
        R.string.core_help_video_frame_generation_flow_scale to flowScalePreview,
        R.string.core_help_video_frame_generation_target_rate to targetRatePreview,
        R.string.core_help_video_frame_generation_lossless_path to losslessPathPreview,

        R.string.core_help_video_cardboard_vr to cardboardPreview,
        R.string.core_help_video_vr_picture_size to vrSizePreview,
        R.string.core_help_video_vr_eye_spacing to vrSpacingPreview,
        R.string.core_help_video_vr_height to vrHeightPreview,

        R.string.core_help_video_3d_display_enabled to stereoEnabledPreview,
        R.string.core_help_video_3d_display_mode to stereoModePreview,
        R.string.core_help_video_custom_anaglyph_matrices_matrix_left to anaglyphMatrix(right = false),
        R.string.core_help_video_custom_anaglyph_matrices_matrix_right to anaglyphMatrix(right = true)
    )
}
