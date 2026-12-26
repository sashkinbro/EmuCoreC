// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import android.graphics.RectF
import com.sbro.emucorec.R
import kotlin.math.min
import kotlin.math.sin

/*
 * Help previews for the RPCS3 renderer options: the graphics API, resolution, RSX hacks and accuracy,
 * buffer read/write, shader building, Vulkan scheduling and the diagnostic switches. Pictures that change
 * the game image are drawn on the miniature game; the rest are diagrams of what moves where.
 */

private const val GPU = Ck.GOLD
private const val CPU = Ck.TEAL

private fun P3.sceneAt(scene: MiniScene, o: SceneOptions = GfxKit.PLAIN) = scene.draw(c, w, h, t, o)

/** A lane on a timeline: blocks of work wherever [busy] (given 0..1 along the lane) says so. */
private fun P3.lane(y: Float, color: Int, name: String, busy: (Float) -> Boolean) {
    txt(name, 9f, y, 3.6f, color)
    line(17f, y + 4f, 93f, y + 4f, Ck.MUTED, 0.3f, 0.5f)
    val n = 14
    for (i in 0 until n) {
        val k = (i + 0.5f) / n
        if (busy(k)) block(17f + 76f * k, y, 76f / n * 1.77f * 0.86f, 5.4f, color, 0.92f)
    }
}

/** A cursor running along the timeline lanes. */
private fun P3.cursor(y0: Float, y1: Float, period: Float = 3f) {
    val x = 17f + 76f * loop(period)
    line(x, y0, x, y1, Ck.WHITE, 0.4f, 0.55f)
}

// ---- Renderer, resolution and image ---------------------------------------------------------------

private val rendererPreview = p3Diagram(labelText = coreChoices("opengl", "vulkan")) {
    chip(15f, 34f, 16f, CPU, "CPU")
    chip(86f, 34f, 16f, GPU, "GPU")
    block(52f, 34f, 28f, 13f, tone(), 0.95f, sel("OpenGL ES", "Vulkan"), 4.4f, Ck.BLACK)
    flow(24f, 34f, 36f, 34f, tone(), n = sel(1, 3), speed = 0.7f)
    flow(68f, 34f, 78f, 34f, tone(), n = sel(1, 3), speed = 0.7f, offset = 0.3f)
    gauge(52f, 86f, 10f, sel(0.5f, 0.92f), tone())
}

private val resolutionPreview = p3Scene(labelText = coreChoices("1280x720", "1920x1080")) { scene ->
    if (after) sceneAt(scene) else GfxShots.small.draw(c, scene, w, h, t)
    pill(sel("1280×720", "1920×1080"), 50f, 90f, Ck.TEAL)
}

private val hostGpuLabelsPreview = p3Diagram(P3_OFF_ON) {
    // The host GPU talks to the emulated Cell directly: exact timing, at a price.
    chip(16f, 34f, 16f, CPU, "CELL")
    chip(84f, 34f, 16f, GPU, "GPU")
    link(26f, 34f, 74f, 34f, after, Ck.GREEN)
    if (after) {
        flow(26f, 33f, 74f, 33f, Ck.GREEN, 2)
        flow(74f, 36f, 26f, 36f, Ck.GREEN, 2, offset = 0.5f)
    }
    tradeoff(sel(1f, 0.72f), sel(0.7f, 1f))
}

private val asyncMemoryPreview = p3Diagram(P3_OFF_ON) {
    // Host memory management runs inline with the draw calls, or on a helper thread beside them.
    lane(22f, GPU, "RSX") { true }
    if (after) lane(40f, CPU, "MEM") { k -> (k * 14f).toInt() % 3 != 0 } else lane(40f, CPU, "MEM") { false }
    if (!after) for (i in 0 until 5) block(17f + 76f * (i * 0.2f + 0.08f), 22f, 5f, 5.4f, Ck.RED, 0.95f)
    cursor(14f, 48f)
    gauge(52f, 90f, 8f, sel(0.5f, 0.85f), tone())
}

private val fifoReorderPreview = p3Diagram(P3_OFF_ON) {
    // The command FIFO regroups similar draws; disabled, draws run in the order they arrive.
    val colors = intArrayOf(Ck.GLYPH[0], Ck.GLYPH[2], Ck.GLYPH[0], Ck.GLYPH[2], Ck.GLYPH[0], Ck.GLYPH[2], Ck.GLYPH[0], Ck.GLYPH[2])
    for (i in 0 until 8) {
        val src = if (after) i else (i % 2) * 4 + i / 2
        block(52f + (i - 3.5f) * 9.6f, 36f, 7.6f, 12f, colors[src], 0.9f)
    }
    pill(sel("4", "8"), 52f, 58f, tone())
    mark(!after, 88f, 58f)
}

private val colorspacePreview = p3Diagram(P3_OFF_ON) {
    // Hardware sRGB conversion gives smooth gradients for free; in software it costs a little time.
    val n = 18
    for (i in 0 until n) {
        val k = i / (n - 1f)
        val v = if (after) (k * k * 0.9f + 0.05f) else (k * 0.9f + 0.05f)
        val g = (v * 255).toInt()
        val col = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        block(10f + 80f * (i + 0.5f) / n, 34f, 80f / n * 1.77f - 0.6f, 22f, col, 1f)
    }
    pill(sel("sRGB", "linear"), 52f, 56f, tone())
    gauge(52f, 90f, 8f, sel(0.9f, 0.65f), tone())
}

private val msaaResolvePreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene, SceneOptions(antiAlias = after))
    chip(86f, 14f, 9f, GPU, "GPU", if (after) 1f else 0.25f)
}

private val gpuTextureScalingPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    val r = RectF(px(34f), py(18f), px(66f), py(62f))
    c.save()
    c.clipRect(r)
    scene.drawTextureCloseup(c, w, h, t, filtered = after)
    c.restore()
    chip(14f, 14f, 9f, if (after) GPU else CPU, if (after) "GPU" else "CPU")
}

private val tilingPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (!after) {
        val r = RectF(0f, 0f, w, h)
        GfxGlitch.garbage(c, r, t, 14, 8, 11)
    } else {
        ok(88f, 14f, 5f)
    }
    pill("tiles", 14f, 90f, if (after) Ck.GREEN else Ck.RED)
}

private val specialDepthPreview = p3Diagram(P3_OFF_ON) {
    // Two surfaces at the same depth flicker against each other unless the comparison is emulated.
    block(40f, 36f, 40f, 24f, Ck.BLUE, 0.9f)
    block(58f, 40f, 40f, 24f, Ck.AMBER, 0.9f)
    if (!after) {
        for (i in 0 until 7) block(40f + i * 4.4f, 38f, 1.4f, 26f, if ((i + (t * 10f).toInt()) % 2 == 0) Ck.BLUE else Ck.AMBER, 1f)
    } else {
        pill("=", 50f, 62f, Ck.GREEN)
    }
    mark(after, 88f, 62f)
}

private val cpuBlitPreview = p3Diagram(P3_OFF_ON) {
    // Image copies run on the CPU instead of the GPU: slower, but sometimes the only correct way.
    val who = if (after) CPU else GPU
    chip(18f, 34f, 14f, who, if (after) "CPU" else "GPU")
    block(52f, 34f, 14f, 10f, Ck.BLUE, 0.9f)
    block(84f, 34f, 14f, 10f, Ck.BLUE, 0.9f)
    flow(26f, 34f, 44f, 34f, who, 2)
    flow(60f, 34f, 76f, 34f, who, 2, offset = 0.4f)
    gauge(52f, 88f, 9f, sel(0.92f, 0.45f), tone())
}

private val zbufferPreview = p3Diagram(P3_OFF_ON) {
    // A depth buffer with fewer bits has coarse steps; the high precision one is finely graded.
    val steps = if (after) 24 else 6
    for (i in 0 until steps) {
        val k = i / (steps - 1f)
        val xx = 12f + 76f * (i + 0.5f) / steps
        block(xx, 54f - k * 24f / 2f, 76f / steps * 1.77f - 0.6f, 6f + k * 24f, Ck.mixColor(Ck.BLUE, Ck.TEAL, k), 0.95f)
    }
    pill(sel("24", "32"), 52f, 82f, tone())
}

private val aliasingBiasPreview = p3Diagram(labelText = coreChoices("prefer_color", "prefer_depth")) {
    // When colour and depth share the same memory, which one the renderer treats the data as.
    block(52f, 34f, 70f, 14f, 0xFF2D3646.toInt(), 0.8f)
    val f = sel(0.78f, 0.22f)
    block(17f + 70f * f / 2f, 34f, 70f * f * 1.77f - 1f, 12f, Ck.GLYPH[1], 0.95f, "C", 5f, Ck.BLACK)
    block(17f + 70f * f + 70f * (1f - f) / 2f, 34f, 70f * (1f - f) * 1.77f - 1f, 12f, Ck.GLYPH[2], 0.95f, "Z", 5f, Ck.BLACK)
    pill("↔", 52f, 58f, Ck.MUTED)
}

private val minScalablePreview = p3Diagram(labelText = previewTexts("16", "512")) {
    // Only buffers larger than the threshold are upscaled; the small ones keep their size.
    val sizes = floatArrayOf(5f, 9f, 14f, 22f)
    val limit = if (after) 3 else 0
    for (i in sizes.indices) {
        val x = 18f + i * 21f
        val big = i >= limit
        block(x, 38f, sizes[i] * 1.2f, sizes[i], if (big) Ck.GREEN else Ck.MUTED, 0.95f)
        if (big) arrow(x, 58f, x, 66f, Ck.GREEN) else pill("1×", x, 64f, Ck.MUTED, 3.6f)
    }
    pill(sel("16", "512"), 52f, 84f, tone())
}

private val multithreadedRsxPreview = p3Diagram(P3_OFF_ON) {
    // Some RSX work moves to a second thread, so two lanes run side by side.
    lane(22f, GPU, "T1") { k -> if (after) (k * 14f).toInt() % 3 != 2 else true }
    lane(44f, CPU, "T2") { k -> after && (k * 14f).toInt() % 3 == 2 }
    cursor(14f, 52f)
    gauge(52f, 90f, 8f, sel(0.5f, 0.85f), tone())
}

private val zcullStatsPreview = p3Diagram(P3_OFF_ON) {
    // The sample counts a game reads back from occlusion queries: exact numbers or fast estimates.
    for (i in 0 until 4) {
        val v = 0.25f + 0.2f * i
        meter(52f, 18f + i * 9f, 60f, if (after) v else (v * 0.9f + 0.05f * sin(t + i)), tone())
    }
    pill(sel("≈", "="), 88f, 36f, tone())
    tradeoff(sel(1f, 0.8f), sel(0.55f, 1f), y = 78f)
}

private val zcullRelaxedPreview = p3Diagram(P3_OFF_ON) {
    // Relaxed synchronisation lets the GPU run ahead instead of waiting for each ZCULL report.
    lane(22f, GPU, "GPU") { k -> if (after) true else (k * 14f).toInt() % 4 != 3 }
    lane(44f, CPU, "RSX") { k -> if (after) false else (k * 14f).toInt() % 4 == 3 }
    cursor(14f, 52f)
    mark(after, 88f, 66f)
}

private val zcullQueriesPreview = p3Diagram(P3_OFF_ON) {
    // An object hidden behind a wall is skipped by occlusion queries; turned off, everything is drawn.
    block(30f, 36f, 6f, 28f, Ck.MUTED, 0.9f)
    block(50f, 36f, 16f, 16f, Ck.GLYPH[0], if (after) 0.9f else 0.25f)
    block(76f, 36f, 16f, 16f, Ck.GLYPH[2], 0.9f)
    icon(Ck.ICON_SHOT, 12f, 36f, 8f, Ck.INK)
    pill(sel("2", "3"), 52f, 62f, tone())
    gauge(52f, 90f, 8f, sel(0.8f, 0.55f), tone())
}

private val vertexCachePreview = p3Diagram(P3_OFF_ON) {
    // Cached vertices are reused; without the cache each is fetched and computed again.
    for (i in 0 until 8) {
        val hit = !after && i % 2 == 1
        block(17f + i * 9.4f, 34f, 7.4f, 11f, if (hit) Ck.GREEN else if (after) Ck.AMBER else Ck.BLUE, 0.9f)
    }
    pill(sel("4 hit", "0 hit"), 52f, 56f, tone())
    gauge(52f, 90f, 8f, sel(0.9f, 0.6f), tone())
}

private val shaderCachePreview = p3Diagram(P3_OFF_ON) {
    // The on-disk shader cache: saved and loaded, or built again every time.
    folder(26f, 34f, 22f, Ck.AMBER, if (after) 0.35f else 1f)
    if (!after) {
        flow(38f, 34f, 62f, 34f, Ck.GREEN, 2)
        ok(86f, 34f)
    } else {
        EmuKit.gear(c, px(62f), py(34f), 8f * u, Ck.AMBER, t * 0.5f)
        hourglass(86f, 34f, 14f, Ck.AMBER)
        no(26f, 34f, 7f)
    }
    meter(52f, 76f, 62f, sel(0.1f, 0.3f + 0.6f * loop(3f)), tone())
}

private val vulkanAllocatorPreview = p3Diagram(P3_OFF_ON) {
    // The custom allocator hands out pieces of a few big blocks; without it every resource is its own allocation.
    if (after) {
        for (i in 0 until 10) block(17f + i * 7.4f, 34f, 6f, 8f, Ck.GLYPH[i % 4], 0.9f)
        pill("10×", 52f, 56f, Ck.AMBER)
    } else {
        block(52f, 34f, 70f, 12f, 0xFF2D3646.toInt(), 0.85f)
        for (i in 0 until 10) block(20f + i * 6.4f, 34f, 5f, 8f, Ck.GLYPH[i % 4], 0.9f)
        pill("1×", 52f, 56f, Ck.GREEN)
    }
    gauge(52f, 90f, 8f, sel(0.88f, 0.6f), tone())
}

private val driverWakeUpPreview = p3Diagram(labelText = previewTexts("0", "1000")) {
    // After the Cell wakes the RSX there is a short pause before it starts working; here it grows.
    val gap = sel(0f, 16f)
    chip(14f, 30f, 12f, CPU, "CELL")
    chip(14f, 58f, 12f, GPU, "RSX")
    block(30f + 6f, 30f, 8f, 5f, CPU, 0.9f, "!", 4f, Ck.BLACK)
    block(46f + gap + 8f, 58f, 28f, 6f, GPU, 0.9f)
    if (gap > 0f) block(41f + gap / 2f, 58f, gap * 1.77f - 1f, 4f, Ck.RED, 0.6f)
    arrow(36f, 33f, 40f + gap, 55f, Ck.MUTED)
    pill(sel("0 µs", "1 ms"), 74f, 30f, tone())
}

// ---- Buffer read / write --------------------------------------------------------------------------

/** GPU render targets and PS3 memory: the colour or depth buffer is copied across in one direction. */
private fun bufferSync(read: Boolean, depth: Boolean) = p3Diagram(P3_OFF_ON) {
    val tint = if (depth) Ck.BLUE else Ck.GLYPH[1]
    chip(18f, 34f, 15f, GPU, "GPU")
    block(18f, 56f, 14f, 8f, tint, 0.95f, if (depth) "Z" else "RGB", 3.8f, Ck.BLACK)
    block(82f, 34f, 20f, 16f, 0xFF2D3646.toInt(), 0.9f, "RAM", 4.4f)
    val x0 = if (read) 74f else 28f
    val x1 = if (read) 28f else 74f
    link(28f, 34f, 74f, 34f, after, Ck.GREEN)
    if (after) {
        flow(x0, 34f, x1, 34f, tint, 3)
        cells(82f, 50f, 4, 4f, 1.2f, tint) { 1f }
    } else {
        cells(82f, 50f, 4, 4f, 1.2f, tint) { 0f }
    }
    tradeoff(sel(1f, 0.7f), sel(0.55f, 1f), y = 80f)
}

private val recordOverlaysPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    // The recording frame: with the option on, the overlay is part of the clip.
    GfxFps.compact(c, w - 12f * d, GfxKit.badgeTop(d), right = true, bottom = false, scale = 1f, t, h, d)
    val rec = if (after) Ck.RED else Ck.MUTED
    dot(10f, 12f, 2.2f, rec, 0.6f + 0.4f * wave(1.2f))
    pill(sel("REC", "REC + HUD"), 24f, 12f, rec, 3.8f)
}

private val renderdocPreview = p3Diagram(P3_OFF_ON) {
    // Classic GL buffers let capture tools such as RenderDoc see the frame.
    game(30f, 40f, 40f, 24f)
    frame(30f, 40f, 46f, 30f, if (after) Ck.GREEN else Ck.MUTED, 1f, 2f)
    icon(Ck.ICON_SHOT, 72f, 40f, 11f, if (after) Ck.GREEN else Ck.MUTED)
    mark(after, 88f, 66f)
}

private val strictRenderingPreview = p3Diagram(P3_OFF_ON) {
    // Strict compliance with the graphics API: fewer surprises on some drivers, a little slower.
    pill("API", 30f, 34f, Ck.TEAL)
    block(54f, 34f, 22f, 13f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), 0.9f, if (after) "strict" else "lax", 4f, Ck.BLACK)
    mark(after, 82f, 34f)
    tradeoff(sel(1f, 0.85f), sel(0.7f, 1f), y = 62f)
}

private val textureFlushPreview = p3Diagram(P3_OFF_ON) {
    // Forced flushing re-reads textures even when not needed: more time spent, occasional flicker.
    scope(12f, 88f, 34f, sel(2f, 6f), sel(Ck.GREEN, Ck.AMBER), cycles = 3f, jag = sel(0f, 1.2f))
    tradeoff(sel(1f, 0.6f), sel(0.8f, 0.8f), y = 66f)
}

private val textureLodPreview = p3Scene(labelText = previewTexts("+1", "-1")) { scene ->
    sceneAt(scene, SceneOptions(floor = if (after) FloorBlur.None else FloorBlur.Trilinear))
    pill(sel("LOD +1", "LOD −1"), 50f, 90f, tone())
}

private val vulkanAdapterPreview = p3Diagram(labelText = previewTexts("GPU 0", "GPU 1")) {
    // With more than one GPU, the picked adapter does all the rendering.
    chip(26f, 34f, 18f, GPU, "GPU 0", if (after) 0.25f else 1f)
    chip(74f, 34f, 18f, GPU, "GPU 1", if (after) 1f else 0.25f)
    glow(sel(26f, 74f), 34f, 12f, Ck.GREEN, 0.6f)
    ok(sel(26f, 74f), 58f)
}

private val exclusiveFullscreenPreview = p3Diagram(labelText = coreChoices("disable", "enable")) {
    // The game takes over the whole display, or shares it in a window.
    block(52f, 34f, 80f, 44f, 0xFF1B212C.toInt(), 1f)
    val s = sel(0.6f, 1f)
    game(52f, 34f, 76f * s, 40f * s)
    pill(sel("window", "full"), 52f, 66f, tone())
}

private val reBarPreview = p3Diagram(P3_OFF_ON) {
    // Uploads reach the GPU through a bigger window of memory when Re-BAR is on.
    chip(14f, 34f, 14f, CPU, "CPU")
    chip(86f, 34f, 14f, GPU, "GPU")
    val thick = sel(2f, 8f)
    block(50f, 34f, 36f, thick, tone(), 0.35f)
    flow(24f, 34f, 76f, 34f, tone(), n = sel(2, 4), size = sel(2f, 3.4f))
    gauge(52f, 88f, 8f, sel(0.55f, 0.9f), tone())
}

private fun asyncQueue(streaming: Boolean) = p3Diagram(
    labelText = if (streaming) null else coreChoices("safe", "fast"),
    labels = if (streaming) P3_OFF_ON else null
) {
    lane(22f, GPU, "3D") { true }
    val dense = if (streaming) after else after
    lane(44f, CPU, if (streaming) "TEX" else "ASYNC") { k -> if (dense) (k * 14f).toInt() % 2 == 0 else (k * 14f).toInt() % 6 == 0 }
    cursor(14f, 52f)
    gauge(52f, 90f, 8f, sel(0.6f, 0.9f), tone())
}

private val earlySubmitPreview = p3Diagram(labelText = previewTexts("0", "256")) {
    // GPU commands are sent in several small batches while the frame is still being built.
    val batches = sel(1, 4)
    for (i in 0 until batches) {
        val x = 17f + 76f * (i + 1f) / batches - 6f
        block(x, 22f, 8f, 8f, Ck.GREEN, 0.9f)
        arrow(x, 28f, x, 40f, Ck.GREEN)
    }
    lane(48f, GPU, "GPU") { k -> if (after) k > 0.2f else k > 0.78f }
    cursor(14f, 56f)
    gauge(52f, 90f, 8f, sel(0.55f, 0.88f), tone())
}

private val vertexFetchPreview = p3Diagram(P3_OFF_ON) {
    // The shader is specialised for this game's vertex layout, so it skips generic decoding work.
    block(30f, 34f, 22f, 14f, if (after) Ck.GREEN else Ck.AMBER, 0.9f, if (after) "vtx★" else "vtx", 4.4f, Ck.BLACK)
    for (i in 0 until sel(5, 2)) block(58f + i * 7f, 34f, 5.4f, 9f, Ck.GLYPH[i % 4], 0.9f)
    gauge(52f, 88f, 8f, sel(0.6f, 0.9f), tone())
}

private val preRotationPreview = p3Diagram(labelText = previewTexts("GPU", "OS")) {
    // Who turns the picture for a sideways-mounted display: the app's GPU work, or the system.
    phone(30f, 40f, 62f)
    pill(sel("GPU", "OS"), 70f, 34f, tone())
    arrow(56f, 40f, 64f, 40f, tone())
}

// ---- Diagnostics ----------------------------------------------------------------------------------

private val debugOutputPreview = p3Diagram(P3_OFF_ON) {
    // The graphics API's own validation layer: checks every call and slows the game down a lot.
    if (after) for (i in 0 until 4) block(30f, 18f + i * 8f, 36f * (0.55f + 0.45f * GfxKit.hash(i + (t * 2f).toInt())), 2f, Ck.GREEN, 0.9f)
    else empty(30f, 34f, 38f, 30f)
    gauge(74f, 38f, 12f, sel(0.92f, 0.18f), sel(Ck.GREEN, Ck.RED))
    mark(!after, 88f, 70f)
}

private val debugOverlayPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (after) {
        MiscKit.rr(c, 8f * d, 8f * d, px(46f), py(44f), 3f * u, Ck.alpha(0xFF0A0F16.toInt(), 0.82f))
        for (i in 0 until 5) block(25f, 14f + i * 6.5f, 32f * (0.5f + 0.5f * GfxKit.hash(i + 21)), 2f, Ck.GREEN, 0.9f)
    }
}

private val disableVideoOutputPreview = p3Scene(P3_OFF_ON) { scene ->
    if (after) {
        c.drawColor(Ck.BLACK)
        pill("no video", 50f, 44f, Ck.MUTED)
        gauge(50f, 82f, 10f, 0.95f, Ck.GREEN)
    } else {
        sceneAt(scene)
    }
}

private val shaderModePreview = p3Diagram(labelText = coreChoices("legacy_recompiler_single_threaded", "async_recompiler_multi_threaded")) {
    // Building a missing shader on the render thread freezes the game; on helper threads it only delays an effect.
    scope(12f, 88f, 36f, 4f, tone(), cycles = 3f)
    if (!after) {
        for (i in 0 until 3) block(24f + i * 24f, 36f, 4f, 20f, Ck.RED, 0.8f)
    } else {
        for (i in 0 until 3) block(24f + i * 24f, 62f, 8f, 5f, Ck.GREEN, 0.8f)
        txt("bg", 8f, 62f, 3.6f, Ck.GREEN)
    }
    pill(sel("stutter", "smooth"), 52f, 82f, tone())
}

private val shaderPrecisionPreview = p3Diagram(labelText = coreChoices("low", "high")) {
    // Lower precision compiles faster code but quantises colours into bands.
    val bands = if (after) 24 else 5
    for (i in 0 until bands) {
        val k = i / (bands - 1f)
        val g = (40 + k * 190).toInt()
        block(10f + 80f * (i + 0.5f) / bands, 34f, 80f / bands * 1.77f - 0.4f, 24f, (0xFF shl 24) or (g shl 16) or ((g * 0.8f).toInt() shl 8) or (g / 2 + 60), 1f)
    }
    gauge(52f, 86f, 9f, sel(0.92f, 0.62f), tone())
}

private val screenSizePreview = p3Diagram(labelText = previewTexts("24\"", "65\"")) {
    // The diagonal the console reports; games that adapt to the screen size use it.
    val s = sel(0.55f, 1f)
    block(52f, 38f, 70f * s, 38f * s, 0xFF1B212C.toInt(), 1f)
    frame(52f, 38f, 70f * s, 38f * s, Ck.BODY_RIM, 1f, 1.6f)
    line(52f - 35f * s * 0.56f, 38f + 19f * s, 52f + 35f * s * 0.56f, 38f - 19f * s, Ck.TEAL, 0.5f)
    pill(sel("24\"", "65\""), 52f, 38f, Ck.TEAL)
}

private val shaderPresetResolutionPreview = p3Scene(labelText = previewTexts("100%", "67%")) { scene ->
    if (after) GfxShots.third.draw(c, scene, w, h, t) else sceneAt(scene)
    pill(sel("100%", "67%"), 50f, 90f, tone())
    gauge(88f, 86f, 6f, sel(0.5f, 0.88f), tone())
}

private val shaderPresetPathPreview = p3Diagram(P3_OFF_ON) {
    // A RetroArch .slangp preset file picked by path; the picture then goes through its passes.
    block(22f, 34f, 22f, 15f, if (after) Ck.AMBER else 0xFF2D3646.toInt(), 0.9f, ".slangp", 3.6f, Ck.BLACK)
    if (after) {
        flow(34f, 34f, 56f, 34f, Ck.GREEN, 2)
        game(76f, 34f, 34f, 20f)
        c.save()
        GfxPost.scanlines(c, w, h * 0.5f, 3f * d, 0.18f)
        c.restore()
        ok(88f, 56f)
    } else {
        empty(76f, 34f, 34f, 20f)
    }
}

internal val ps3GpuEntries: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        R.string.core_help_video_renderer to rendererPreview,
        R.string.core_help_video_resolution to resolutionPreview,
        R.string.core_help_video_allow_host_gpu_labels to hostGpuLabelsPreview,
        R.string.core_help_video_disable_asynchronous_memory_manager to asyncMemoryPreview,
        R.string.core_help_video_disable_fifo_reordering to fifoReorderPreview,
        R.string.core_help_video_disable_hardware_colorspace_remapping to colorspacePreview,
        R.string.core_help_video_force_hardware_msaa_resolve to msaaResolvePreview,
        R.string.core_help_video_use_gpu_texture_scaling to gpuTextureScalingPreview,
        R.string.core_help_video_handle_rsx_memory_tiling to tilingPreview,
        R.string.core_help_video_emulate_special_depth_comparison to specialDepthPreview,
        R.string.core_help_video_force_cpu_blit to cpuBlitPreview,
        R.string.core_help_video_force_high_precision_z_buffer to zbufferPreview,
        R.string.core_help_video_framebuffer_aliasing_heuristic_bias to aliasingBiasPreview,
        R.string.core_help_video_minimum_scalable_dimension to minScalablePreview,
        R.string.core_help_video_multithreaded_rsx to multithreadedRsxPreview,
        R.string.core_help_video_accurate_zcull_stats to zcullStatsPreview,
        R.string.core_help_video_relaxed_zcull_sync to zcullRelaxedPreview,
        R.string.core_help_video_disable_zcull_occlusion_queries to zcullQueriesPreview,
        R.string.core_help_video_disable_vertex_cache to vertexCachePreview,
        R.string.core_help_video_disable_on_disk_shader_cache to shaderCachePreview,
        R.string.core_help_video_disable_vulkan_memory_allocator to vulkanAllocatorPreview,
        R.string.core_help_video_driver_wake_up_delay to driverWakeUpPreview,

        R.string.core_help_video_write_color_buffers to bufferSync(read = false, depth = false),
        R.string.core_help_video_read_color_buffers to bufferSync(read = true, depth = false),
        R.string.core_help_video_write_depth_buffer to bufferSync(read = false, depth = true),
        R.string.core_help_video_read_depth_buffer to bufferSync(read = true, depth = true),

        R.string.core_help_video_record_with_overlays to recordOverlaysPreview,
        R.string.core_help_video_renderdoc_compatibility_mode to renderdocPreview,
        R.string.core_help_video_strict_rendering_mode to strictRenderingPreview,
        R.string.core_help_video_strict_texture_flushing to textureFlushPreview,
        R.string.core_help_video_texture_lod_bias_addend to textureLodPreview,
        R.string.core_help_video_vulkan_adapter to vulkanAdapterPreview,
        R.string.core_help_video_vulkan_exclusive_fullscreen_mode to exclusiveFullscreenPreview,
        R.string.core_help_video_vulkan_use_re_bar_for_gpu_uploads to reBarPreview,
        R.string.core_help_video_vulkan_asynchronous_queue_scheduler to asyncQueue(streaming = false),
        R.string.core_help_video_vulkan_asynchronous_texture_streaming to asyncQueue(streaming = true),
        R.string.core_help_video_vulkan_early_submit_draw_threshold to earlySubmitPreview,
        R.string.core_help_video_vulkan_vertex_fetch_specialization to vertexFetchPreview,
        R.string.core_help_video_disable_swap_chain_pre_rotation to preRotationPreview,

        R.string.core_help_video_debug_output to debugOutputPreview,
        R.string.core_help_video_debug_overlay to debugOverlayPreview,
        R.string.core_help_video_disable_video_output to disableVideoOutputPreview,
        R.string.core_help_video_shader_mode to shaderModePreview,
        R.string.core_help_video_shader_precision to shaderPrecisionPreview,
        R.string.core_help_video_shader_compiler_threads to ps3CompileThreads(4),
        R.string.core_help_video_screen_size_in_inches to screenSizePreview,
        R.string.core_help_video_shader_preset_resolution to shaderPresetResolutionPreview,
        R.string.core_help_video_shader_preset_path to shaderPresetPathPreview
    )
}
