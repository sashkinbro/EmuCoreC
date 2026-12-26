// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import com.sbro.emucorec.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Help previews for the RPCS3 CPU options: the PPU and SPU decoders, thread counts, accuracy switches,
 * timing, SPU scheduling and the developer logs. Every drawing is a small diagram on the dark panel; the
 * accuracy switches all trade speed for exactness, so they share the two bars at the bottom.
 */

private const val PPU_COLOR = Ck.TEAL
private const val SPU_COLOR = Ck.BLUE

// ---- Decoders -------------------------------------------------------------------------------------

/**
 * Interpreter vs recompiler: the interpreter decodes one instruction at a time (a cursor hops from cell to
 * cell with a gear turning), the recompiler turns the whole run into one native block that streams through.
 */
private fun decoderPreview(tag: String, color: Int, before: String, afterSlug: String) =
    p3Diagram(labelText = coreChoices(before, afterSlug)) {
        chip(15f, 36f, 17f, color, tag)
        val n = 6
        val step = 9.4f
        val x0 = 52f - (n - 1) * step / 2f
        if (after) {
            block(52f, 36f, step * n * 1.77f * 0.96f, 15f, Ck.GREEN, 0.32f)
            for (i in 0 until n) block(x0 + i * step, 36f, 11f, 11f, Ck.GREEN, 0.9f)
            flow(x0 - 4f, 36f, x0 + (n - 1) * step + 4f, 36f, Ck.WHITE, n = 4, speed = 1.4f, a = 0.9f, size = 2f)
            block(52f, 56f, 36f, 7f, Ck.GREEN, 0.85f, "ARM64", 4.4f, Ck.BLACK)
        } else {
            val cur = (t * 1.6f).toInt() % n
            for (i in 0 until n) {
                val on = i == cur
                block(x0 + i * step, 36f, 11f, 11f, if (on) Ck.AMBER else 0xFF2D3646.toInt(), if (on) 1f else 0.8f)
            }
            EmuKit.gear(c, px(x0 + cur * step), py(54f), 4.6f * u, Ck.AMBER, t * 0.6f)
            txt("1 / ${n}", x0 + cur * step, 66f, 4.4f, Ck.AMBER)
        }
        gauge(52f, 90f, 10f, sel(0.2f, 0.96f), tone())
    }

// ---- Thread counts --------------------------------------------------------------------------------

/**
 * A row of processor cores with work blocks on the busy ones: more threads means more cores busy at once.
 * [mark] draws a small badge beside the row (a limit, an auto marker).
 */
private fun coresPreview(
    total: Int, litBefore: Int, litAfter: Int, tag: String, color: Int,
    labelText: PreviewLabelText, clash: Boolean = false
) = p3Diagram(labelText = labelText) {
    val lit = sel(litBefore, litAfter)
    val step = 100f / (total + 1)
    for (i in 0 until total) {
        val x = step * (i + 1)
        val on = i < lit
        chip(x, 38f, min(15f, step * 1.5f), color, tag, if (on) 1f else 0.15f)
        if (on) {
            val k = Ck.frac(t * 0.8f + i * 0.23f)
            block(x, 58f + 3f * sin(k * 6.28f), 7f, 3.2f, Ck.mixColor(color, Ck.WHITE, 0.25f), 0.9f)
        }
    }
    if (clash && lit > 3) {
        val x = step * (lit)
        pill("!", x, 72f, Ck.RED)
    }
    tradeoff(0.2f + 0.8f * lit / total, if (clash && lit > 3) 0.55f else 0.9f)
}

internal fun ps3CompileThreads(threads: Int) = p3Diagram(labelText = previewTexts("1", threads.toString())) {
    // A queue of modules to compile; each worker takes one at a time.
    val cols = 8
    val done = Ck.frac(t / 4.2f)
    val rate = threads.toFloat()
    val finished = if (after) min(cols.toFloat(), done * cols * 2.2f) else done * cols * 0.7f
    cells(52f, 24f, cols, 7.2f, 1.8f, Ck.GREEN) { i -> if (i < finished.toInt()) 1f else 0f }
    val shown = if (after) 4 else 1
    for (i in 0 until shown) {
        val wx = 52f + (i - (shown - 1) / 2f) * 14f
        chip(wx, 52f, 11f, Ck.AMBER, null)
        EmuKit.gear(c, px(wx), py(52f), 3.2f * u, Ck.WHITE, t * 0.7f + i * 0.2f)
    }
    meter(52f, 80f, 62f, min(1f, finished / cols), Ck.GREEN)
    txt("$threads", 14f, 52f, 6f, Ck.AMBER)
    if (rate > 1f && finished >= cols) ok(88f, 80f)
}

// ---- Accuracy -------------------------------------------------------------------------------------

private enum class Glyph { CacheLine, Reservation, Fma, Bits, Dma, Rsx, Float }

/** One of the little illustrations the accuracy switches are drawn with. */
private fun accuracyPreview(
    glyph: Glyph, tag: String, speedAfter: Float, accuracyBefore: Float = 0.6f, mask: Int = 0b10110010,
    labels: Pair<Int, Int> = P3_OFF_ON
) = p3Diagram(labels) {
    when (glyph) {
        Glyph.CacheLine -> {
            // One 128-byte line as four rows; DCBZ zeroes it, accurately only when the switch is on.
            for (row in 0 until 4) {
                val zeroed = after || row == 0
                cells(52f, 17f + row * 9f, 8, 5f, 1.2f, Ck.GREEN) { i -> if (zeroed) 0f else GfxKit.hash(row * 9 + i).coerceAtLeast(0.2f) }
            }
            pill(tag, 16f, 34f, Ck.TEAL)
            mark(after, 88f, 34f)
        }
        Glyph.Reservation -> {
            // 16 cells of a 128-byte line; the atomic operation locks 8 of them, or the whole line.
            val locked = if (after) 16 else 8
            cells(52f, 30f, 16, 4.2f, 1f, Ck.AMBER) { i -> if (i < locked) 1f else 0f }
            pill(if (after) "128 B" else "64 bit", 52f, 52f, Ck.AMBER)
        }
        Glyph.Fma -> {
            // a x b + c: rounded twice as separate operations, once when fused.
            block(22f, 32f, 18f, 11f, Ck.BLUE, 0.9f, "a×b", 5.2f)
            block(54f, 32f, 14f, 11f, Ck.BLUE, 0.9f, "+c", 5.2f)
            if (after) {
                frame(38f, 32f, 54f, 17f, Ck.GREEN, 1f, 2f)
                pill("1×", 38f, 52f, Ck.GREEN)
            } else {
                dot(31f, 32f, 1.4f, Ck.RED)
                dot(62f, 32f, 1.4f, Ck.RED)
                pill("2×", 46f, 52f, Ck.AMBER)
            }
            txt("=", 74f, 32f, 6f, Ck.MUTED)
            block(86f, 32f, 16f, 11f, if (after) Ck.GREEN else Ck.AMBER, 0.9f, if (after) "0.3000" else "0.3001", 3.6f, Ck.BLACK)
        }
        Glyph.Bits -> {
            // A status register: the tagged bits are only set when the option is on.
            cells(52f, 30f, 8, 8f, 2f, Ck.TEAL) { i -> if (after && (mask shr (7 - i)) and 1 == 1) 1f else 0f }
            pill(tag, 52f, 50f, Ck.TEAL)
        }
        Glyph.Dma -> {
            // Chunks travelling from the SPU's local store to memory: in order and complete, or loose.
            val rows = 3
            for (r in 0 until rows) {
                val y = 22f + r * 11f
                link(24f, y, 80f, y, true, if (after) Ck.GREEN else Ck.AMBER, 0.6f)
                val k = Ck.frac(t * 0.5f + r * 0.3f)
                val arrive = if (after) k else min(1f, k * (0.55f + 0.45f * GfxKit.hash(r + 3)))
                packet(24f, y, 80f, y, arrive, if (after) Ck.GREEN else Ck.AMBER)
            }
            chip(14f, 33f, 12f, SPU_COLOR, "SPU")
            block(90f, 33f, 9f, 24f, Ck.MUTED, 0.5f, "RAM", 3.6f)
        }
        Glyph.Rsx -> {
            // The RSX stops while the SPU reservation (GETLLAR / PUTLLUC) runs, so the two never race.
            val cyc = loop(2.4f)
            block(52f, 22f, 82f, 7f, 0xFF2D3646.toInt(), 0.7f)
            val spuL = 20f + cyc * 60f
            block(spuL, 22f, 6f, 5f, SPU_COLOR, 1f)
            val rsxLit = !after || cyc < 0.45f || cyc > 0.75f
            block(52f, 36f, 82f, 7f, 0xFF2D3646.toInt(), 0.7f)
            if (rsxLit) block(25f + cyc * 50f, 36f, 8f, 5f, Ck.GOLD, 1f) else pill("||", 52f, 36f, Ck.RED)
            txt("SPU", 10f, 22f, 4f, SPU_COLOR)
            txt("RSX", 10f, 36f, 4f, Ck.GOLD)
        }
        Glyph.Float -> {
            // 0.1 + 0.2: the exact SPU float result differs from the quick approximation in the last digits.
            block(30f, 30f, 28f, 12f, Ck.BLUE, 0.85f, "0.1+0.2", 4.4f)
            txt("=", 50f, 30f, 6f, Ck.MUTED)
            block(72f, 30f, 32f, 12f, if (after) Ck.GREEN else Ck.AMBER, 0.9f, if (after) "0.30000001" else "0.3", 4.2f, Ck.BLACK)
        }
    }
    tradeoff(sel(1f, speedAfter), sel(accuracyBefore, 1f))
}

// ---- Scheduling, caches and loops -----------------------------------------------------------------

private val spuBlockSizePreview = p3Diagram(labelText = coreChoices("safe", "giga")) {
    // The SPU analyser cuts the program into units: many small ones, or a few large compiled blocks.
    val pieces = if (after) intArrayOf(5, 3, 4) else intArrayOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1)
    val total = pieces.sum()
    var x = 8f
    val span = 84f
    for ((i, p) in pieces.withIndex()) {
        val wP = span * p / total
        block(x + wP / 2f, 34f, wP * 1.77f - 1.6f, 16f, Ck.mixColor(SPU_COLOR, if (i % 2 == 0) Ck.TEAL else Ck.GREEN, 0.5f), 0.9f)
        x += wP
    }
    pill(sel("12", "3"), 52f, 56f, Ck.AMBER)
    gauge(52f, 90f, 10f, sel(0.45f, 0.95f), tone())
    if (after) pill("!", 88f, 56f, Ck.AMBER)
}

private val spuCachePreview = p3Diagram(P3_OFF_ON) {
    // Discovered SPU programs are saved to disk: compiled again on every start, or loaded straight from the cache.
    chip(14f, 36f, 14f, SPU_COLOR, "SPU")
    if (after) {
        folder(52f, 36f, 20f, Ck.AMBER)
        flow(22f, 36f, 40f, 36f, Ck.GREEN, 2)
        flow(64f, 36f, 84f, 36f, Ck.GREEN, 2, offset = 0.4f)
        ok(88f, 36f)
        meter(52f, 70f, 56f, 0.12f, Ck.GREEN)
    } else {
        EmuKit.gear(c, px(52f), py(36f), 7f * u, Ck.AMBER, t * 0.5f)
        hourglass(88f, 36f, 14f, Ck.AMBER)
        meter(52f, 70f, 56f, 0.12f + 0.8f * loop(3f), Ck.AMBER)
    }
    txt("0:00", 14f, 70f, 4.4f, Ck.MUTED)
}

private val loopDetectionPreview = p3Diagram(P3_OFF_ON) {
    // A wait loop spins and burns the CPU; once detected, the thread yields and the CPU rests.
    val spin = if (after) loop(4f).let { if (it < 0.3f) 1f else 0f } else 1f
    EmuKit.loopArrow(c, px(30f), py(36f), 11f * u, if (spin > 0.5f) Ck.AMBER else Ck.MUTED, if (spin > 0.5f) t * 0.8f else 0.1f, u)
    chip(70f, 36f, 14f, SPU_COLOR, "SPU", if (after) 0.35f else 1f)
    if (after && spin < 0.5f) pill("zz", 70f, 56f, Ck.GREEN)
    meter(52f, 80f, 62f, if (after) 0.25f else 0.97f, if (after) Ck.GREEN else Ck.RED)
    icon(Ck.ICON_GAUGE, 12f, 80f, 4f, Ck.GOLD)
}

private val busyWaitPreview = p3Diagram(P3_OFF_ON) {
    // RdEventStat: the SPU thread either sleeps until woken (slow to react), or spins and reacts at once.
    val k = loop(2.6f)
    chip(16f, 34f, 14f, SPU_COLOR, "SPU")
    block(84f, 34f, 14f, 10f, Ck.GOLD, 0.9f, "!", 5f, Ck.BLACK)
    link(26f, 34f, 74f, 34f, true, Ck.MUTED)
    val react = if (after) 0.1f else 0.55f
    packet(26f, 34f, 74f, 34f, span(k, react, react + 0.25f), if (after) Ck.GREEN else Ck.AMBER)
    if (after) EmuKit.loopArrow(c, px(16f), py(56f), 4.2f * u, Ck.TEAL, t * 0.8f, u) else pill("zz", 16f, 56f, Ck.MUTED)
    meter(52f, 80f, 62f, sel(0.3f, 0.85f), sel(Ck.GREEN, Ck.AMBER))
    icon(Ck.ICON_GAUGE, 12f, 80f, 4f, Ck.GOLD)
}

private val getllarSpinPreview = p3Diagram(P3_OFF_ON) {
    // Turning the optimisation off makes the frame time graph jagged: stutter.
    scope(10f, 90f, 40f, sel(2f, 8f), sel(Ck.GREEN, Ck.RED), cycles = 2.2f, speed = 0.8f, jag = sel(0.2f, 1.8f))
    pill(sel("60", "38"), 86f, 18f, sel(Ck.GREEN, Ck.RED))
    meter(52f, 80f, 62f, sel(0.95f, 0.45f), sel(Ck.GREEN, Ck.RED))
}

private val mfcShufflePreview = p3Diagram(labelText = previewTexts("0", "16")) {
    // MFC commands queue up; with shuffling they are delayed and run in a random order.
    val order = if (after) intArrayOf(3, 0, 5, 2, 7, 1, 6, 4) else intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)
    val cols = Ck.GLYPH
    for (i in 0 until 8) {
        val x = 52f + (i - 3.5f) * 9.4f
        val slot = order[i]
        val col = cols[slot % cols.size]
        block(x, 30f, 7.6f, 12f, col, 0.9f, "${slot + 1}", 4.6f, Ck.BLACK)
    }
    arrow(14f, 52f, 90f, 52f, Ck.MUTED)
    pill(if (after) "?" else "1→8", 52f, 64f, tone())
    mark(!after, 88f, 64f)
}

private val ppuPriorityPreview = p3Diagram(P3_OFF_ON) {
    // PPU and SPUs reach for the same reservation; with the option on the PPU wins the race.
    chip(18f, 26f, 13f, PPU_COLOR, "PPU")
    chip(18f, 58f, 13f, SPU_COLOR, "SPU")
    block(74f, 42f, 16f, 14f, Ck.GOLD, 0.9f, "LL", 5f, Ck.BLACK)
    val win = after
    link(26f, 26f, 64f, 42f, win, Ck.TEAL)
    link(26f, 58f, 64f, 42f, !win, Ck.BLUE)
    flow(26f, if (win) 26f else 58f, 64f, 42f, if (win) Ck.TEAL else Ck.BLUE, 2)
    ok(88f, 42f)
}

private val cpuPreemptPreview = p3Diagram(labelText = previewTexts("0", "40")) {
    // Fewer forced pre-emptions per frame: less CPU use and a longer battery.
    battery(30f, 40f, 30f, sel(0.38f, 0.82f), sel(Ck.AMBER, Ck.GREEN))
    scope(58f, 92f, 40f, sel(7f, 3f), sel(Ck.AMBER, Ck.GREEN), cycles = 5f, speed = 1.4f)
    meter(52f, 80f, 62f, sel(0.9f, 0.4f), sel(Ck.RED, Ck.GREEN))
    icon(Ck.ICON_GAUGE, 12f, 80f, 4f, Ck.GOLD)
}

private val schedulerPreview = p3Diagram(labelText = coreChoices("rpcs3_scheduler", "operating_system")) {
    // Four threads placed on cores: the emulator's scheduler packs them, the operating system spreads them.
    val perCore = if (after) intArrayOf(1, 1, 1, 1) else intArrayOf(2, 2, 0, 0)
    for (i in 0 until 4) {
        val x = 20f + i * 20f
        chip(x, 30f, 15f, PPU_COLOR, "${i + 1}", if (perCore[i] > 0) 1f else 0.2f)
        for (j in 0 until perCore[i]) block(x, 52f + j * 7f, 12f, 5f, Ck.GLYPH[(i * 2 + j) % 4], 0.9f)
    }
    gauge(52f, 92f, 8f, sel(0.55f, 0.9f), tone())
}

private val preferredSpuPreview = p3Diagram(labelText = coreThenValue("auto", "2")) {
    // Heavy SPU stages are sensitive to races: limiting how many run together keeps them apart.
    val n = 6
    val running = if (after) 2 else 6
    for (i in 0 until n) {
        val x = 12f + i * 15.2f
        val on = i < running
        chip(x, 34f, 11f, SPU_COLOR, "${i}", if (on) 1f else 0.15f)
    }
    if (!after) pill("!", 52f, 56f, Ck.RED) else ok(52f, 56f)
    meter(52f, 82f, 62f, sel(0.5f, 0.92f), sel(Ck.AMBER, Ck.GREEN))
    Ck.check(c, px(12f), py(82f), 3f * u, Ck.TEAL, 1f)
}

private val spursThreadsPreview = p3Diagram(labelText = previewTexts("6", "3")) {
    // SPURS thread group: the number of running threads is capped.
    frame(52f, 34f, 80f, 30f, Ck.MUTED, 0.7f)
    val running = if (after) 3 else 6
    for (i in 0 until 6) {
        val on = i < running
        block(20f + i * 12.4f, 34f, 9f, 16f, if (on) SPU_COLOR else 0xFF2D3646.toInt(), if (on) 0.95f else 0.5f)
    }
    meter(52f, 70f, 62f, sel(0.95f, 0.5f), sel(Ck.AMBER, Ck.GREEN))
    icon(Ck.ICON_GAUGE, 12f, 70f, 4f, Ck.GOLD)
}

// ---- Timing ---------------------------------------------------------------------------------------

private val clocksScalePreview = p3Diagram(labelText = previewTexts("100%", "200%")) {
    // The emulated system clock runs faster, and so does everything that counts on it.
    val speed = sel(1f, 2f)
    clock(24f, 40f, 15f, tone())
    game(70f, 40f, 62f, 38f, speed = speed)
    pill("×" + sel("1", "2"), 24f, 76f, tone())
}

private val sleepTimersPreview = p3Diagram(labelText = coreChoices("as_host", "all_timers")) {
    // Wake-up ticks: even when every timer is accurate, jittery when left to the host's sleep.
    val n = 10
    for (i in 0 until n) {
        val jitter = if (after) 0f else (GfxKit.hash(i + 5) - 0.5f) * 4.4f
        val x = 10f + i * 8.8f + jitter
        block(x, 34f, 1.6f, 16f, if (after) Ck.GREEN else Ck.AMBER, 0.9f)
    }
    line(6f, 46f, 94f, 46f, Ck.MUTED, 0.4f, 0.6f)
    val k = loop(3f)
    dot(6f + 88f * k, 56f, 2f, tone())
    gauge(52f, 92f, 8f, sel(0.8f, 0.65f), tone())
}

private val vblankRatePreview = p3Diagram(labelText = previewTexts("60", "30")) {
    // The vertical blank rate: how often the emulated display refreshes and events fire.
    val per = if (after) 2f else 1f
    val k = loop(2f)
    for (i in 0 until (6 / per).toInt()) {
        val x = 12f + i * 13f * per
        block(x, 34f, 2f, 14f, Ck.TEAL, 0.9f)
    }
    line(6f, 50f, 94f, 50f, Ck.MUTED, 0.4f, 0.6f)
    packet(6f, 50f, 94f, 50f, k, tone())
    pill(sel("60 Hz", "30 Hz"), 52f, 68f, tone())
}

private val vblankNtscPreview = p3Diagram(P3_OFF_ON) {
    // 59.94 Hz: the rate is multiplied by 1000/1001 so rhythm games keep their beat.
    pill(if (after) "59.94 Hz" else "60 Hz", 24f, 32f, tone())
    // Beats of a song against the video frames: they drift apart at 60 Hz, stay in step at 59.94 Hz.
    val drift = if (after) 0f else 4f * sin(t * 0.8f)
    for (i in 0 until 8) {
        val x = 12f + i * 11f
        block(x, 52f, 2f, 14f, Ck.TEAL, 0.9f)
        block(x + drift, 70f, 2f, 14f, Ck.GOLD, 0.9f)
    }
    mark(after, 88f, 32f)
}

private val consoleTimeOffsetPreview = p3Diagram(labelText = previewTexts("0 s", "+1 d")) {
    // The console's clock is the real time plus a fixed offset.
    clock(26f, 40f, 15f, Ck.MUTED)
    clock(74f, 40f, 15f, tone())
    arrow(40f, 40f, 60f, 40f, Ck.MUTED)
    pill(sel("+0", "+24 h"), 50f, 62f, tone())
}

// ---- Decoder-related system switches --------------------------------------------------------------

private val rsxFifoPreview = p3Diagram(labelText = coreChoices("fast", "ordered_atomic")) {
    // The RSX command FIFO: reading a command in pieces can tear it; the atomic modes read it whole.
    val atomic = after
    for (i in 0 until 5) {
        val x = 18f + i * 16f
        block(x, 32f, 12f, 10f, Ck.GLYPH[i % 4], 0.85f)
    }
    val k = loop(2.5f)
    val x = 12f + k * 76f
    block(x, 48f, 10f, 5f, if (atomic) Ck.GREEN else Ck.AMBER, 1f)
    if (!atomic && k > 0.45f && k < 0.55f) pill("!", x, 60f, Ck.RED)
    gauge(52f, 92f, 8f, sel(0.95f, 0.6f), tone())
    mark(atomic, 88f, 62f)
}

private val hookFunctionsPreview = p3Diagram(P3_OFF_ON) {
    // memcpy and friends: the guest's slow copy loop is replaced by one fast host call.
    val steps = if (after) 1 else 8
    for (i in 0 until steps) {
        val lit = if (after) 1f else if ((t * 6f).toInt() % 8 == i) 1f else 0.25f
        block(22f + (i + 0.5f) * (60f / steps), 34f, (60f / steps) * 1.77f - 1f, 14f, if (after) Ck.GREEN else Ck.AMBER, 0.35f + 0.65f * lit, if (after) "memcpy" else null, 4.4f, Ck.BLACK)
    }
    gauge(52f, 90f, 9f, sel(0.5f, 0.9f), tone())
}

private val llvmPrecompilePreview = p3Diagram(P3_OFF_ON) {
    // Modules compiled while booting (a progress bar) so the game never stalls to compile one later.
    if (after) {
        meter(52f, 30f, 56f, loop(3f), Ck.TEAL)
        pill("boot", 12f, 30f, Ck.TEAL)
        scope(14f, 90f, 60f, 2f, Ck.GREEN, cycles = 3f)
    } else {
        pill("boot", 12f, 30f, Ck.MUTED)
        scope(14f, 90f, 60f, 2f, Ck.GREEN, cycles = 3f)
        val k = loop(2.6f)
        if (k in 0.5f..0.7f) hourglass(60f, 38f, 12f, Ck.AMBER)
    }
}

private val dazFtzPreview = p3Diagram(P3_OFF_ON) {
    // Values too small to be normal numbers (denormals) are flushed to zero, which is faster.
    line(10f, 40f, 90f, 40f, Ck.MUTED, 0.5f)
    txt("0", 10f, 50f, 4.2f, Ck.MUTED)
    for (i in 0 until 5) {
        val x = 18f + i * 4f
        if (after) dot(10f, 40f, 1.6f, Ck.GREEN, 0.9f) else dot(x, 40f, 1.5f, Ck.AMBER)
    }
    if (after) arrow(30f, 30f, 12f, 38f, Ck.GREEN)
    gauge(52f, 90f, 9f, sel(0.5f, 0.9f), tone())
}

private val debugConsolePreview = p3Diagram(labelText = previewTexts("256 MB", "512 MB")) {
    // A DECR debug console has twice the main memory: more room, but some games misbehave.
    val half = after
    block(52f, 34f, 80f, 14f, 0xFF2D3646.toInt(), 0.7f)
    block(if (half) 52f else 32f, 34f, if (half) 80f else 40f, 14f, Ck.TEAL, 0.9f)
    pill(sel("256 MB", "512 MB"), 52f, 56f, Ck.TEAL)
    if (after) pill("!", 88f, 56f, Ck.AMBER)
}

private val savestateCompatPreview = p3Diagram(P3_OFF_ON) {
    // SPU emulation tuned for savestate compatibility is a little slower.
    icon(Ck.ICON_SAVE, 24f, 36f, 11f, Ck.TEAL)
    chip(60f, 36f, 14f, SPU_COLOR, "SPU")
    pill(sel("", "OK"), 84f, 36f, Ck.GREEN)
    mark(after, 88f, 56f)
    tradeoff(sel(1f, 0.78f), sel(0.55f, 1f))
}

private val startPausedPreview = p3Diagram(P3_OFF_ON) {
    // A loaded savestate waits on its first frame instead of running at once.
    game(34f, 38f, 52f, 31f, frozen = after)
    if (after) {
        block(70f, 38f, 3.2f, 14f, Ck.INK, 0.95f)
        block(77f, 38f, 3.2f, 14f, Ck.INK, 0.95f)
    } else {
        icon(Ck.ICON_PLAY, 74f, 38f, 8f, Ck.GREEN)
    }
}

private val suspendSavestatePreview = p3Diagram(P3_OFF_ON) {
    // Saving ends the emulation, and the state file disappears once it has been loaded back.
    icon(Ck.ICON_SAVE, 24f, 36f, 11f, Ck.TEAL)
    if (after) {
        arrow(34f, 36f, 56f, 36f, Ck.AMBER)
        block(72f, 36f, 14f, 18f, Ck.MUTED, 0.6f, "×", 8f)
    } else {
        game(72f, 36f, 26f, 16f)
    }
}

// ---- Developer logs -------------------------------------------------------------------------------

/** A scrolling log file: writing it costs CPU time, so the load goes up when it is on. */
internal fun ps3LogPreview(costAfter: Float = 0.7f) = p3Diagram(P3_OFF_ON) {
    frame(30f, 34f, 38f, 38f, Ck.MUTED, 0.7f)
    if (after) {
        for (i in 0 until 5) {
            val k = Ck.frac(t * 0.6f + i / 5f)
            block(30f, 20f + 28f * k, 26f * (0.5f + 0.5f * GfxKit.hash(i + (t * 0.6f).toInt())), 1.8f, Ck.GREEN, 1f - k * 0.6f)
        }
    } else {
        empty(30f, 34f, 30f, 30f)
    }
    gauge(70f, 40f, 11f, sel(0.25f, costAfter), sel(Ck.GREEN, Ck.AMBER))
    meter(52f, 84f, 62f, sel(0.3f, costAfter), sel(Ck.GREEN, Ck.AMBER))
}

private val performanceReportPreview = p3Diagram(P3_OFF_ON) {
    // Timing events are measured and a chart is printed once the emulator stops.
    clock(22f, 36f, 12f, Ck.TEAL)
    if (after) {
        for (i in 0 until 6) block(48f + i * 8.4f, 48f - 5f * (1f + GfxKit.hash(i + 11) * 4f) / 2f, 5.4f, 5f * (1f + GfxKit.hash(i + 11) * 4f), Ck.GLYPH[i % 4], 0.9f)
        line(44f, 58f, 94f, 58f, Ck.MUTED, 0.4f)
    } else {
        empty(70f, 40f, 46f, 30f)
    }
}

private val profilerPreview = p3Diagram(P3_OFF_ON) {
    // The SPU profiler measures every program at runtime, which slows them down a little.
    chip(24f, 36f, 14f, SPU_COLOR, "SPU")
    if (after) {
        for (i in 0 until 5) block(52f + i * 8.5f, 46f - 4f * (i % 3 + 1), 5.8f, 8f * (i % 3 + 1), Ck.GLYPH[i % 4], 0.9f)
        line(48f, 46f, 90f, 46f, Ck.MUTED, 0.4f)
    }
    meter(52f, 80f, 62f, sel(0.92f, 0.78f), sel(Ck.GREEN, Ck.AMBER))
}

internal val ps3CpuEntries: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        // Decoders and threads.
        R.string.core_help_core_ppu_decoder to decoderPreview("PPU", PPU_COLOR, "interpreter_static", "recompiler_llvm"),
        R.string.core_help_core_spu_decoder to decoderPreview("SPU", SPU_COLOR, "interpreter_dynamic", "recompiler_llvm"),
        R.string.core_help_core_ppu_threads to coresPreview(
            4, 1, 4, "PPU", PPU_COLOR, previewTexts("1", "4"), clash = false
        ),
        R.string.core_help_core_preferred_spu_threads to preferredSpuPreview,
        R.string.core_help_core_max_llvm_compile_threads to ps3CompileThreads(4),
        R.string.core_help_core_max_spurs_threads to spursThreadsPreview,
        R.string.core_help_core_max_cpu_preempt_count to cpuPreemptPreview,
        R.string.core_help_core_thread_scheduler_mode to schedulerPreview,
        R.string.core_help_core_spu_block_size to spuBlockSizePreview,
        R.string.core_help_core_spu_cache to spuCachePreview,
        R.string.core_help_core_spu_loop_detection to loopDetectionPreview,
        R.string.core_help_core_spu_reservation_busy_waiting_enabled to busyWaitPreview,
        R.string.core_help_core_disable_spu_getllar_spin_optimization to getllarSpinPreview,
        R.string.core_help_core_mfc_commands_shuffling_limit to mfcShufflePreview,
        R.string.core_help_core_ppu_reservation_priority_over_spus to ppuPriorityPreview,
        R.string.core_help_core_llvm_precompilation to llvmPrecompilePreview,
        R.string.core_help_core_hook_static_functions to hookFunctionsPreview,
        R.string.core_help_core_set_daz_and_ftz to dazFtzPreview,
        R.string.core_help_core_debug_console_mode to debugConsolePreview,

        // Accuracy.
        R.string.core_help_core_accurate_cache_line_stores to accuracyPreview(Glyph.CacheLine, "DCBZ", 0.82f),
        R.string.core_help_core_use_accurate_dfma to accuracyPreview(Glyph.Fma, "FMA", 0.7f),
        R.string.core_help_core_accurate_ppu_128_byte_reservation_op_max_length to accuracyPreview(Glyph.Reservation, "128 B", 0.75f),
        R.string.core_help_core_ppu_set_fpcc_bits to accuracyPreview(Glyph.Bits, "FPCC", 0.8f, mask = 0b00011000),
        R.string.core_help_core_ppu_accurate_non_java_mode to accuracyPreview(Glyph.Bits, "NJ", 0.85f, mask = 0b01000000),
        R.string.core_help_core_ppu_set_saturation_bit to accuracyPreview(Glyph.Bits, "SAT", 0.85f, mask = 0b00000001),
        R.string.core_help_core_ppu_accurate_vector_nan_values to accuracyPreview(Glyph.Bits, "NaN", 0.8f, mask = 0b11100000),
        R.string.core_help_core_ppu_vector_nan_handling to accuracyPreview(Glyph.Bits, "NaN", 0.9f, accuracyBefore = 0.8f, mask = 0b01100110),
        R.string.core_help_core_accurate_spu_dma to accuracyPreview(Glyph.Dma, "DMA", 0.75f),
        R.string.core_help_core_accurate_rsx_reservation_access to accuracyPreview(Glyph.Rsx, "RSX", 0.8f),
        R.string.core_help_core_spu_xfloat_accuracy to accuracyPreview(
            Glyph.Float, "xfloat", 0.6f, labels = P3_LESS_MORE
        ).labeled(labels = null, labelText = coreChoices("relaxed", "accurate")),
        R.string.core_help_core_rsx_fifo_fetch_accuracy to rsxFifoPreview,

        // Timing.
        R.string.core_help_core_clocks_scale to clocksScalePreview,
        R.string.core_help_core_sleep_timers_accuracy to sleepTimersPreview,
        R.string.core_help_video_vblank_rate to vblankRatePreview,
        R.string.core_help_video_vblank_ntsc_fixup to vblankNtscPreview,
        R.string.core_help_system_console_time_offset_s to consoleTimeOffsetPreview,

        // Savestates.
        R.string.core_help_savestate_compatible_savestate_mode to savestateCompatPreview,
        R.string.core_help_savestate_start_paused to startPausedPreview,
        R.string.core_help_savestate_suspend_emulation_savestate_mode to suspendSavestatePreview,

        // Developer logs.
        R.string.core_help_core_ppu_debug to ps3LogPreview(0.55f),
        R.string.core_help_core_spu_debug to ps3LogPreview(0.7f),
        R.string.core_help_core_mfc_debug to ps3LogPreview(0.6f),
        R.string.core_help_miscellaneous_silence_all_logs to ps3LogPreview().labeled(labels = R.string.help_preview_on to R.string.help_preview_off),
        R.string.core_help_core_enable_performance_report to performanceReportPreview,
        R.string.core_help_core_spu_profiler to profilerPreview
    )
}
