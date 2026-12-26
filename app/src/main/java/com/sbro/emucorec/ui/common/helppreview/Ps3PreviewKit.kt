// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import com.sbro.emucorec.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Shared pieces for the RPCS3 core option previews (Ps3*Previews.kt). Every drawing is a small diagram on the
 * dark panel built from the controls kit ([Ck]) and the misc kit ([MiscKit]); positions are in percent of the
 * picture (x of the width, y of the height) and sizes in `u`, a hundredth of the picture height, so one drawing
 * fits every panel size. The drawers read the current frame from [P3], which is set once per draw.
 */

internal val P3_OFF_ON = R.string.help_preview_off to R.string.help_preview_on
internal val P3_LESS_MORE = R.string.help_preview_less to R.string.help_preview_more

/** The localized name of one core option choice, found by its label slug (the same words the option list shows). */
internal fun coreLabelText(context: Context, slug: String): String {
    val id = context.resources.getIdentifier("core_label_$slug", "string", context.packageName)
    if (id == 0) return slug
    val raw = context.getString(id)
    return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

/** Side labels for two choices of a core option, by label slug ("recompiler_llvm", "interpreter_static"…). */
internal fun coreChoices(before: String, after: String) = PreviewLabelText { context ->
    coreLabelText(context, before) to coreLabelText(context, after)
}

/** Side labels where the first is a named choice and the second a plain value ("Auto" and "2"). */
internal fun coreThenValue(before: String, after: String) = PreviewLabelText { context ->
    coreLabelText(context, before) to after
}

/** A preview that is a diagram on the dark panel; the two sides sit next to each other. */
internal fun p3Diagram(labels: Pair<Int, Int>? = null, labelText: PreviewLabelText? = null, body: P3.() -> Unit) =
    CustomPreview(
        drawer = PreviewDrawer { c, w, h, t, after, _, d ->
            P3.begin(c, w, h, t, after, d)
            P3.body()
        },
        layout = PreviewLayout.SideBySide, labels = labels, labelText = labelText
    )

/** A preview drawn over the miniature game; [body] runs after the scene and the overlay it draws on. */
internal fun p3Scene(labels: Pair<Int, Int>? = null, labelText: PreviewLabelText? = null, body: P3.(MiniScene) -> Unit) =
    CustomPreview(
        drawer = PreviewDrawer { c, w, h, t, after, scene, d ->
            P3.begin(c, w, h, t, after, d, panel = false)
            P3.body(scene)
        },
        usesScene = true, layout = PreviewLayout.SideBySide, labels = labels, labelText = labelText
    )

internal object P3 {
    lateinit var c: Canvas
    var w = 0f
    var h = 0f
    var t = 0f
    var after = false
    var d = 1f
    var u = 1f

    private val tmp = RectF()

    fun begin(canvas: Canvas, width: Float, height: Float, time: Float, second: Boolean, density: Float, panel: Boolean = true) {
        c = canvas
        w = width
        h = height
        t = time
        after = second
        d = density
        u = height / 100f
        Ck.begin(canvas, width, height, density, panel)
    }

    // --- Coordinates and helpers -------------------------------------------------------------------

    fun px(p: Float) = w * p / 100f
    fun py(p: Float) = h * p / 100f

    fun <T> sel(before: T, second: T): T = if (after) second else before

    /** 0..1, repeating every [period] seconds. */
    fun loop(period: Float, offset: Float = 0f) = Ck.frac((t + offset) / period)

    /** A smooth 0..1..0 wave with the given period. */
    fun wave(period: Float, offset: Float = 0f) = 0.5f + 0.5f * sin((t + offset) * 6.2831855f / period)

    /** Eased progress of [p] between [a] and [b]. */
    fun span(p: Float, a: Float, b: Float) = MiscKit.span(p, a, b)

    fun mix(a: Int, b: Int, k: Float) = Ck.mixColor(a, b, k)
    fun alpha(color: Int, a: Float) = Ck.alpha(color, a)

    /** The "good" colour of a side: green when the option is on, amber when it is off. */
    fun tone() = if (after) Ck.GREEN else Ck.AMBER

    // --- Shapes -------------------------------------------------------------------------------------

    /** A filled rounded block centred on (x%, y%), [wu] x [hu] in u, with optional centred text. */
    fun block(
        x: Float, y: Float, wu: Float, hu: Float, color: Int, a: Float = 1f,
        text: String? = null, size: Float = 5f, ink: Int = Ck.INK
    ) {
        val cx = px(x)
        val cy = py(y)
        val hw = wu * u / 2f
        val hh = hu * u / 2f
        MiscKit.rr(c, cx - hw, cy - hh, cx + hw, cy + hh, min(hw, hh) * 0.5f, Ck.alpha(color, a))
        if (text != null) Ck.label(c, text, cx, cy, size * u, Ck.alpha(ink, a))
    }

    /** The outline of a rounded block. */
    fun frame(x: Float, y: Float, wu: Float, hu: Float, color: Int, a: Float = 1f, width: Float = 1.4f) {
        val cx = px(x)
        val cy = py(y)
        val hw = wu * u / 2f
        val hh = hu * u / 2f
        MiscKit.rrStroke(c, cx - hw, cy - hh, cx + hw, cy + hh, min(hw, hh) * 0.5f, Ck.alpha(color, a), width * d)
    }

    /** A dashed outline: an empty slot. */
    fun empty(x: Float, y: Float, wu: Float, hu: Float, color: Int = Ck.MUTED) {
        val cx = px(x)
        val cy = py(y)
        MiscKit.empty(c, cx - wu * u / 2f, cy - hu * u / 2f, cx + wu * u / 2f, cy + hu * u / 2f, min(wu, hu) * u * 0.25f, Ck.alpha(color, 0.6f))
    }

    fun txt(s: String, x: Float, y: Float, size: Float, color: Int = Ck.INK, a: Float = 1f) =
        Ck.label(c, s, px(x), py(y), size * u, Ck.alpha(color, a))

    /** A value tag in a dark pill. */
    fun pill(s: String, x: Float, y: Float, color: Int = Ck.TEAL, size: Float = 4.6f) =
        Ck.tag(c, s, px(x), py(y), size * u, color)

    fun dot(x: Float, y: Float, ru: Float, color: Int, a: Float = 1f) = MiscKit.dot(c, px(x), py(y), ru * u, Ck.alpha(color, a))

    fun ring(x: Float, y: Float, ru: Float, color: Int, a: Float = 1f, width: Float = 1.4f) =
        MiscKit.ring(c, px(x), py(y), ru * u, Ck.alpha(color, a), width * d)

    fun glow(x: Float, y: Float, ru: Float, color: Int, k: Float = 1f) = Ck.glow(c, px(x), py(y), ru * u, color, k)

    fun line(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, wu: Float = 0.5f, a: Float = 1f) =
        MiscKit.line(c, px(x0), py(y0), px(x1), py(y1), Ck.alpha(color, a), max(1f, wu * u))

    fun arrow(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, wu: Float = 0.6f) =
        Ck.arrow(c, px(x0), py(y0), px(x1), py(y1), color, max(1.2f, wu * u))

    /** A connection: lit and solid when [on], grey and dashed otherwise. */
    fun link(x0: Float, y0: Float, x1: Float, y1: Float, on: Boolean, color: Int = Ck.TEAL, a: Float = 1f) =
        MiscKit.link(c, px(x0), py(y0), px(x1), py(y1), on, color, a)

    /** A steady stream of packets along a line. */
    fun flow(x0: Float, y0: Float, x1: Float, y1: Float, color: Int = Ck.TEAL, n: Int = 3, speed: Float = 0.6f, a: Float = 1f, size: Float = 2.4f, offset: Float = 0f) =
        MiscKit.stream(c, px(x0), py(y0), px(x1), py(y1), t + offset, size * u, color, n, speed, a)

    /** One packet [k] (0..1) of the way along a line. */
    fun packet(x0: Float, y0: Float, x1: Float, y1: Float, k: Float, color: Int = Ck.TEAL, a: Float = 1f, size: Float = 2.4f) =
        MiscKit.packet(c, px(x0), py(y0), px(x1), py(y1), k, size * u, color, a)

    fun ok(x: Float, y: Float, ru: Float = 4.5f, a: Float = 1f) = Ck.check(c, px(x), py(y), ru * u, Ck.GREEN, a)
    fun no(x: Float, y: Float, ru: Float = 4.5f, a: Float = 1f) = Ck.ban(c, px(x), py(y), ru * u, Ck.RED, a)
    fun mark(good: Boolean, x: Float, y: Float, ru: Float = 4.5f, a: Float = 1f) = if (good) ok(x, y, ru, a) else no(x, y, ru, a)

    fun icon(kind: Int, x: Float, y: Float, su: Float, color: Int = Ck.INK, a: Float = 1f) =
        Ck.icon(c, kind, px(x), py(y), su * u, color, a)

    // --- Bigger pieces ------------------------------------------------------------------------------

    /** A processor die with pins and a short tag; [lit] 0..1 brightens it. */
    fun chip(x: Float, y: Float, su: Float, color: Int, tag: String?, lit: Float = 1f) =
        EmuKit.chip(c, px(x), py(y), su * u, color, tag, u, lit)

    /** A horizontal bar centred on (x%, y%) that is [value] full. */
    fun meter(x: Float, y: Float, wu: Float, value: Float, color: Int, a: Float = 1f, hu: Float = 3.4f) {
        val cx = px(x)
        val cy = py(y)
        val hw = wu * u / 2f
        val hh = hu * u / 2f
        MiscKit.rr(c, cx - hw, cy - hh, cx + hw, cy + hh, hh, Ck.alpha(0xFF283140.toInt(), a))
        val v = value.coerceIn(0f, 1f)
        if (v > 0.01f) MiscKit.rr(c, cx - hw, cy - hh, cx - hw + max(hh * 2f, wu * u * v), cy + hh, hh, Ck.alpha(color, a))
    }

    /** A half-circle dial at 0..1. */
    fun gauge(x: Float, y: Float, ru: Float, value: Float, color: Int) = EmuKit.gauge(c, px(x), py(y), ru * u, value, color, u)

    /** A percentage readout in a pill. */
    fun readout(value: String, unit: String?, x: Float, y: Float, color: Int, size: Float = 7f) =
        EmuKit.readout(c, px(x), py(y), value, unit, color, u, size)

    /**
     * The speed and accuracy bars every accuracy option trades: a dial for speed and a check for accuracy,
     * each with its own bar, in the lower part of the picture.
     */
    fun tradeoff(speed: Float, accuracy: Float, y: Float = 88f) {
        icon(Ck.ICON_GAUGE, 12f, y, 4.2f, Ck.GOLD)
        meter(46f, y, 56f, speed, Ck.mixColor(Ck.RED, Ck.GREEN, speed))
        Ck.check(c, px(12f), py(y + 9f), 2.8f * u, Ck.TEAL, 1f)
        meter(46f, y + 9f, 56f, accuracy, Ck.mixColor(Ck.AMBER, Ck.TEAL, accuracy))
    }

    /** A small slab for the PS3: a dark body, a disc slot and a power light. */
    fun ps3(x: Float, y: Float, su: Float, led: Int, a: Float = 1f) {
        val cx = px(x)
        val cy = py(y)
        val hw = su * u / 2f
        val hh = hw * 0.34f
        MiscKit.rr(c, cx - hw, cy - hh + hh * 0.18f, cx + hw, cy + hh + hh * 0.18f, hh * 0.3f, Ck.alpha(Ck.BLACK, 0.35f * a))
        MiscKit.rr(c, cx - hw, cy - hh, cx + hw, cy + hh, hh * 0.3f, Ck.alpha(0xFF1B212C.toInt(), a))
        MiscKit.rrStroke(c, cx - hw, cy - hh, cx + hw, cy + hh, hh * 0.3f, Ck.alpha(Ck.BODY_RIM, a), 1.3f * d)
        MiscKit.rr(c, cx - hw * 0.62f, cy - hh * 0.5f, cx + hw * 0.62f, cy - hh * 0.2f, hh * 0.1f, Ck.alpha(0xFF0A0E14.toInt(), a))
        Ck.label(c, "PS3", cx - hw * 0.5f, cy + hh * 0.42f, hh * 0.5f, Ck.alpha(Ck.INK, 0.8f * a))
        Ck.glow(c, cx + hw * 0.72f, cy + hh * 0.42f, hh * 0.18f, led, a)
        MiscKit.dot(c, cx + hw * 0.72f, cy + hh * 0.42f, hh * 0.12f, Ck.alpha(led, a))
    }

    /** A phone; leaves its display in [Ck.screen]. */
    fun phone(x: Float, y: Float, hu: Float, a: Float = 1f) = MiscKit.phone(c, px(x), py(y), hu * u, a)

    /** The miniature game in a rectangle; (x%, y%) is its centre. */
    fun game(x: Float, y: Float, wu: Float, hu: Float, a: Float = 1f, frozen: Boolean = false, speed: Float = 1f) {
        tmp.set(px(x) - wu * u / 2f, py(y) - hu * u / 2f, px(x) + wu * u / 2f, py(y) + hu * u / 2f)
        MiscKit.game(c, tmp, if (frozen) -1f else t * speed, a, 1.2f * u)
    }

    fun clock(x: Float, y: Float, ru: Float, color: Int, a: Float = 1f) = MiscKit.clock(c, px(x), py(y), ru * u, color, t, a)

    fun globe(x: Float, y: Float, ru: Float, color: Int = Ck.TEAL, a: Float = 1f) = MiscKit.globe(c, px(x), py(y), ru * u, color, a)

    fun wifi(x: Float, y: Float, su: Float, color: Int, a: Float = 1f) = MiscKit.wifi(c, px(x), py(y), su * u, color, a)

    fun server(x: Float, y: Float, su: Float, color: Int, alive: Boolean = true, a: Float = 1f) =
        MiscKit.server(c, px(x), py(y), su * u, color, alive, t, a)

    fun disc(x: Float, y: Float, ru: Float, tint: Int = Ck.TEAL, a: Float = 1f) = MiscKit.disc(c, px(x), py(y), ru * u, t, tint, a)

    fun folder(x: Float, y: Float, su: Float, color: Int, a: Float = 1f) = MiscKit.folder(c, px(x), py(y), su * u, color, a)

    fun hourglass(x: Float, y: Float, su: Float, color: Int, a: Float = 1f) = MiscKit.hourglass(c, px(x), py(y), su * u, color, t, a)

    fun toggle(x: Float, y: Float, su: Float, on: Float, color: Int = Ck.TEAL, a: Float = 1f) =
        MiscKit.switch(c, px(x), py(y), su * u, on, color, a)

    fun gamepad(x: Float, y: Float, su: Float, a: Float = 1f) = Ck.gamepad(c, px(x), py(y), su * u, a)

    fun trophy(x: Float, y: Float, su: Float, color: Int, a: Float = 1f) = MiscKit.trophy(c, px(x), py(y), su * u, color, a)

    /** A row of [n] small cells starting at (x%, y%); cell i is lit by [lit] (0..1). */
    inline fun cells(x: Float, y: Float, n: Int, cellU: Float, gapU: Float, color: Int, lit: (Int) -> Float) {
        val step = (cellU + gapU) * u
        var cx = px(x) - (n - 1) * step / 2f
        val cy = py(y)
        for (i in 0 until n) {
            val k = lit(i)
            val hw = cellU * u / 2f
            MiscKit.rr(c, cx - hw, cy - hw, cx + hw, cy + hw, hw * 0.3f, Ck.alpha(Ck.mixColor(0xFF2A3341.toInt(), color, k), 0.55f + 0.45f * k))
            cx += step
        }
    }

    /** A battery with its charge [level] 0..1. */
    fun battery(x: Float, y: Float, su: Float, level: Float, color: Int) {
        val cx = px(x)
        val cy = py(y)
        val hw = su * u / 2f
        val hh = hw * 0.5f
        MiscKit.rrStroke(c, cx - hw, cy - hh, cx + hw, cy + hh, hh * 0.25f, Ck.alpha(Ck.INK, 0.85f), 1.6f * d)
        MiscKit.rr(c, cx + hw, cy - hh * 0.3f, cx + hw + hw * 0.1f, cy + hh * 0.3f, hh * 0.1f, Ck.alpha(Ck.INK, 0.85f))
        val inner = hh * 0.2f
        MiscKit.rr(c, cx - hw + inner, cy - hh + inner, cx - hw + inner + (hw * 2f - inner * 2f) * level.coerceIn(0.04f, 1f), cy + hh - inner, hh * 0.12f, color)
    }

    /** A waveform strip: a sine whose amplitude and wobble are given, [x0]..[x1] percent wide. */
    fun scope(x0: Float, x1: Float, y: Float, amp: Float, color: Int, cycles: Float = 3f, speed: Float = 1.2f, a: Float = 1f, jag: Float = 0f) {
        val l = px(x0)
        val r = px(x1)
        val cy = py(y)
        val steps = 36
        Ck.stroke.color = Ck.alpha(color, a)
        Ck.stroke.strokeWidth = max(1.2f, 0.8f * u)
        var lx = l
        var ly = cy
        for (i in 0..steps) {
            val k = i / steps.toFloat()
            val x = l + (r - l) * k
            val noise = if (jag > 0f) jag * (GfxKit.hash(i * 17 + (t * 12f).toInt()) - 0.5f) else 0f
            val yy = cy + (sin(k * cycles * 6.2831855f - t * speed * 6f) + noise) * amp * u
            if (i > 0) c.drawLine(lx, ly, x, yy, Ck.stroke)
            lx = x
            ly = yy
        }
    }

    /** A line of pseudo text standing for readable content: [rows] grey bars. */
    fun lines(x: Float, y: Float, wu: Float, rows: Int, color: Int = Ck.MUTED, a: Float = 0.7f, gapU: Float = 3f) {
        // 1u is one percent of the height, so the row spacing can be added to y directly.
        for (i in 0 until rows) {
            val rw = wu * (1f - 0.18f * ((i * 7) % 4))
            block(x, y + i * gapU, rw, 1.6f, color, a)
        }
    }

    /** The absolute difference helper for symmetric animations. */
    fun tri(p: Float): Float = 1f - abs(2f * p - 1f)
}
