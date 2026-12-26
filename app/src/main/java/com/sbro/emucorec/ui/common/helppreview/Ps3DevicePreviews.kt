// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import android.graphics.RectF
import com.sbro.emucorec.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Help previews for the RPCS3 audio, network and input options: audio backend, formats and buffering,
 * microphone and camera, the online services, and the emulated controllers and pad handling.
 */

private const val AUDIO = Ck.BLUE
private const val NET = Ck.TEAL

private fun P3.sceneAt(scene: MiniScene, o: SceneOptions = GfxKit.PLAIN) = scene.draw(c, w, h, t, o)

private val boxRect = RectF()

/** A speaker cone: [level] 0..1 sets how many sound arcs show. */
internal fun P3.speaker(x: Float, y: Float, su: Float, color: Int, level: Float = 1f, a: Float = 1f) {
    val cx = px(x)
    val cy = py(y)
    val s = su * u
    MiscKit.rr(c, cx - s * 0.5f, cy - s * 0.22f, cx - s * 0.18f, cy + s * 0.22f, s * 0.05f, Ck.alpha(color, a))
    Ck.path.reset()
    Ck.path.moveTo(cx - s * 0.18f, cy - s * 0.22f)
    Ck.path.lineTo(cx + s * 0.12f, cy - s * 0.5f)
    Ck.path.lineTo(cx + s * 0.12f, cy + s * 0.5f)
    Ck.path.lineTo(cx - s * 0.18f, cy + s * 0.22f)
    Ck.path.close()
    Ck.fill.color = Ck.alpha(color, a)
    c.drawPath(Ck.path, Ck.fill)
    Ck.stroke.color = Ck.alpha(color, a * 0.9f)
    Ck.stroke.strokeWidth = max(1.2f, s * 0.07f)
    for (i in 0 until 3) {
        if (level * 3f < i + 0.3f) break
        val r = s * (0.3f + 0.22f * i)
        boxRect.set(cx + s * 0.12f - r * 0.5f, cy - r, cx + s * 0.12f + r * 0.9f, cy + r)
        c.drawArc(boxRect, -40f, 80f, false, Ck.stroke)
    }
}

/** A microphone. */
private fun P3.mic(x: Float, y: Float, su: Float, color: Int, a: Float = 1f) {
    val cx = px(x)
    val cy = py(y)
    val s = su * u
    MiscKit.rr(c, cx - s * 0.17f, cy - s * 0.42f, cx + s * 0.17f, cy + s * 0.08f, s * 0.17f, Ck.alpha(color, a))
    Ck.stroke.color = Ck.alpha(color, a)
    Ck.stroke.strokeWidth = max(1.2f, s * 0.07f)
    boxRect.set(cx - s * 0.3f, cy - s * 0.2f, cx + s * 0.3f, cy + s * 0.28f)
    c.drawArc(boxRect, 0f, 180f, false, Ck.stroke)
    c.drawLine(cx, cy + s * 0.28f, cx, cy + s * 0.46f, Ck.stroke)
    c.drawLine(cx - s * 0.16f, cy + s * 0.46f, cx + s * 0.16f, cy + s * 0.46f, Ck.stroke)
}

/** [n] speakers around a listener: the channel count of a sound format. */
private fun P3.speakerRing(n: Int, color: Int) {
    val cx = 50f
    val cy = 38f
    dot(cx, cy, 2.4f, Ck.INK)
    for (i in 0 until n) {
        val a = (-90f + 360f * i / n) * 0.0174533f
        val x = cx + kotlin.math.cos(a) * 30f
        val y = cy + kotlin.math.sin(a) * 25f
        block(x, y, 6f, 6f, color, 0.5f + 0.5f * wave(1.6f, i * 0.2f))
    }
}

// ---- Audio ----------------------------------------------------------------------------------------

private val audioRendererPreview = p3Diagram(labelText = coreChoices("cubeb", "oboe")) {
    // The PS3's audio goes through a host backend on its way to the phone's speaker.
    ps3(15f, 38f, 18f, Ck.GREEN)
    block(50f, 38f, 22f, 13f, tone(), 0.95f, sel("OpenSL", "Oboe"), 4.2f, Ck.BLACK)
    speaker(84f, 38f, 15f, Ck.INK, 1f)
    flow(26f, 38f, 38f, 38f, tone(), 2)
    flow(62f, 38f, 74f, 38f, tone(), 2, offset = 0.4f)
    pill(sel("latency", "low"), 50f, 62f, tone(), 4f)
}

private val audioProviderPreview = p3Diagram(labelText = coreChoices("cellaudio", "rsxaudio")) {
    // Games use the CellAudio interface; the system menu (VSH) needs RSXAudio.
    block(18f, 38f, 18f, 14f, if (after) Ck.AMBER else Ck.GREEN, 0.95f, sel("game", "VSH"), 4.2f, Ck.BLACK)
    block(52f, 38f, 24f, 13f, tone(), 0.9f, sel("CellAudio", "RSXAudio"), 3.8f, Ck.BLACK)
    speaker(86f, 38f, 15f, Ck.INK)
    flow(28f, 38f, 38f, 38f, tone(), 2)
    flow(66f, 38f, 76f, 38f, tone(), 2, offset = 0.4f)
}

private val avportPreview = p3Diagram(labelText = coreChoices("hdmi_0", "spdif_0")) {
    // Which output port the RSX audio is sampled from.
    block(22f, 38f, 24f, 22f, 0xFF2D3646.toInt(), 0.9f)
    pill("HDMI", 22f, 30f, if (after) Ck.MUTED else Ck.GREEN, 3.8f)
    pill("SPDIF", 22f, 46f, if (after) Ck.GREEN else Ck.MUTED, 3.8f)
    flow(34f, sel(30f, 46f), 70f, 38f, Ck.GREEN, 3)
    speaker(84f, 38f, 15f, Ck.INK)
}

private val channelLayoutPreview = p3Diagram(labelText = coreChoices("stereo", "surround_7_1")) {
    speakerRing(sel(2, 8), AUDIO)
    pill(sel("2.0", "7.1"), 50f, 82f, tone())
}

private val audioFormatPreview = p3Diagram(labelText = coreChoices("stereo", "surround_5_1")) {
    speakerRing(sel(2, 6), AUDIO)
    pill(sel("2.0", "5.1"), 50f, 82f, tone())
}

private val audioFormatsPreview = p3Diagram(labels = P3_LESS_MORE) {
    // The set of formats the PS3 says it can play: more entries, more choice for the game.
    val names = arrayOf("2.0", "5.1", "7.1", "DTS")
    for (i in names.indices) {
        val on = i < sel(1, 4)
        block(18f + i * 21f, 36f, 16f, 12f, if (on) Ck.GREEN else 0xFF2D3646.toInt(), if (on) 0.95f else 0.6f, names[i], 4.4f, if (on) Ck.BLACK else Ck.MUTED)
    }
}

private val audioDevicePreview = p3Diagram(labelText = coreChoices("automatic", "manual")) {
    // The default output, or one picked by hand: speaker, headphones or a Bluetooth device.
    val picked = sel(0, 1)
    val names = arrayOf("", "HP", "BT")
    for (i in 0 until 3) {
        val x = 24f + i * 26f
        val on = i == picked
        block(x, 36f, 18f, 18f, if (on) Ck.GREEN else 0xFF2D3646.toInt(), if (on) 0.95f else 0.7f)
        if (i == 0) speaker(x, 36f, 11f, if (on) Ck.BLACK else Ck.MUTED)
        else Ck.label(c, names[i], px(x), py(36f), 5.2f * u, if (on) Ck.BLACK else Ck.MUTED)
    }
    pill(sel("*", "HP"), 50f, 66f, tone())
}

private val to16BitPreview = p3Diagram(labelText = previewTexts("32-bit", "16-bit")) {
    // The same wave stored with fine steps (32-bit float) or coarse steps (16-bit).
    val l = px(10f)
    val r = px(90f)
    val cy = py(38f)
    Ck.stroke.color = Ck.alpha(tone(), 1f)
    Ck.stroke.strokeWidth = max(1.2f, 0.8f * u)
    var lx = l
    var ly = cy
    val n = 40
    for (i in 0..n) {
        val k = i / n.toFloat()
        var v = sin(k * 12.5f - t * 3f)
        if (after) v = (v * 5f).toInt() / 5f
        val x = l + (r - l) * k
        val y = cy - v * 16f * u
        if (i > 0) {
            c.drawLine(lx, ly, x, ly, Ck.stroke)
            c.drawLine(x, ly, x, y, Ck.stroke)
        }
        lx = x
        ly = y
    }
    pill(sel("32", "16"), 50f, 82f, tone())
}

private val dumpToFilePreview = p3Diagram(P3_OFF_ON) {
    // All audio is also written to a raw wave file.
    speaker(18f, 36f, 16f, Ck.INK)
    scope(30f, 56f, 36f, 6f, AUDIO, cycles = 3f)
    if (after) {
        flow(56f, 36f, 70f, 36f, Ck.GREEN, 2)
        block(84f, 36f, 16f, 20f, Ck.AMBER, 0.9f, ".wav", 3.8f, Ck.BLACK)
    } else {
        empty(84f, 36f, 16f, 20f)
    }
}

private val bufferingPreview = p3Diagram(P3_OFF_ON) {
    // Without a buffer the sound crackles whenever a frame is late; with one it stays smooth, a little later.
    scope(12f, 88f, 34f, 8f, tone(), cycles = 4f, jag = 0f)
    if (!after) {
        for (i in 0 until 3) block(26f + i * 24f, 34f, 5f, 22f, Ck.BLACK, 0.85f)
    }
    pill(sel("crackle", "+34 ms"), 50f, 72f, tone())
}

private val timeStretchPreview = p3Diagram(P3_OFF_ON) {
    // When the buffer runs low the sound is slowed a little instead of cutting out.
    val stretch = if (after) 1.6f else 1f
    scope(12f, 88f, 34f, 8f, tone(), cycles = 6f / stretch, speed = 1.2f / stretch)
    if (!after) block(52f, 34f, 14f, 24f, Ck.BLACK, 0.85f)
    meter(52f, 72f, 56f, sel(0.15f, 0.2f), tone())
}

private val stretchThresholdPreview = p3Diagram(labelText = previewTexts("25%", "90%")) {
    // The buffer fill below which time stretching kicks in.
    val level = 0.35f + 0.3f * wave(3f)
    val thr = sel(0.25f, 0.9f)
    meter(52f, 38f, 64f, level, if (level < thr) Ck.AMBER else Ck.GREEN, hu = 6f)
    val xx = px(52f) - 32f * u + 64f * u * thr
    MiscKit.line(c, xx, py(28f), xx, py(48f), Ck.RED, 1.6f * d)
    pill(sel("25%", "90%"), 52f, 66f, tone())
    if (level < thr) icon(Ck.ICON_GAUGE, 86f, 38f, 5f, Ck.AMBER)
}

private val micTypePreview = p3Diagram(labelText = coreChoices("standard", "singstar")) {
    mic(20f, 38f, 20f, Ck.INK)
    pill(sel("USB", "SingStar"), 20f, 68f, tone(), 4f)
    arrow(32f, 38f, 52f, 38f, tone())
    ps3(76f, 38f, 24f, Ck.GREEN)
    if (after) {
        dot(24f, 24f, 1.6f, Ck.RED)
        dot(30f, 24f, 1.6f, Ck.BLUE)
    }
}

private val micDevicesPreview = p3Diagram(P3_OFF_ON) {
    // The phone's microphone is assigned to the emulated microphone slot.
    phone(22f, 38f, 52f)
    mic(22f, 38f, 12f, if (after) Ck.GREEN else Ck.MUTED)
    link(34f, 38f, 62f, 38f, after, Ck.GREEN)
    if (after) flow(34f, 38f, 62f, 38f, Ck.GREEN, 3)
    block(76f, 38f, 18f, 14f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), 0.9f, "MIC 1", 3.8f, if (after) Ck.BLACK else Ck.MUTED)
    if (!after) empty(76f, 38f, 20f, 16f)
}

private val musicHandlerPreview = p3Diagram(labelText = coreChoices("null", "qt")) {
    // Music a game plays through the system (cellMusic) reaches the default output, or nowhere.
    block(18f, 38f, 18f, 14f, Ck.AMBER, 0.9f, "♫", 7f, Ck.BLACK)
    link(28f, 38f, 70f, 38f, after, Ck.GREEN)
    if (after) flow(28f, 38f, 70f, 38f, Ck.GREEN, 3)
    speaker(82f, 38f, 15f, if (after) Ck.INK else Ck.MUTED, if (after) 1f else 0f)
    if (!after) no(56f, 38f, 6f)
}

private val cubebBackendPreview = p3Diagram(labelText = previewTexts("OpenSL ES", "AAudio")) {
    // The Android audio path Cubeb uses; AAudio is the newer, lower-latency one.
    block(26f, 38f, 24f, 16f, Ck.MUTED, 0.7f, "Cubeb", 4.2f)
    block(62f, 38f, 24f, 16f, tone(), 0.95f, sel("OpenSL ES", "AAudio"), 3.6f, Ck.BLACK)
    flow(40f, 38f, 52f, 38f, tone(), 2)
    speaker(88f, 38f, 12f, Ck.INK)
    pill(sel("30 ms", "10 ms"), 62f, 62f, tone(), 4f)
}

private val recordingCompatPreview = p3Diagram(P3_OFF_ON) {
    // Screen recorders capture the game's sound only when it goes through the system mixer.
    speaker(18f, 38f, 16f, Ck.INK)
    link(28f, 38f, 62f, 38f, true, AUDIO)
    block(76f, 38f, 20f, 18f, 0xFF1B212C.toInt(), 0.95f)
    dot(70f, 30f, 2f, Ck.RED, 0.5f + 0.5f * wave(1.1f))
    scope(70f, 86f, 40f, sel(0f, 4f), tone(), cycles = 2f)
    mark(after, 76f, 62f)
}

// ---- Network --------------------------------------------------------------------------------------

private val internetPreview = p3Diagram(labelText = coreChoices("disconnected", "connected")) {
    ps3(16f, 38f, 20f, if (after) Ck.GREEN else Ck.RED)
    globe(84f, 38f, 12f, NET, if (after) 1f else 0.4f)
    link(30f, 38f, 70f, 38f, after, NET)
    if (after) {
        flow(30f, 36f, 70f, 36f, NET, 3)
        flow(70f, 40f, 30f, 40f, Ck.AMBER, 3, offset = 0.5f)
    } else {
        no(50f, 38f, 6f)
    }
}

private val psnStatusPreview = p3Diagram(labelText = coreChoices("disconnected", "rpcn")) {
    ps3(16f, 38f, 20f, if (after) Ck.GREEN else Ck.RED)
    server(84f, 38f, 18f, NET, after)
    link(30f, 38f, 70f, 38f, after, NET)
    if (after) flow(30f, 38f, 70f, 38f, NET, 3) else no(50f, 38f, 6f)
    pill("RPCN", 84f, 62f, if (after) NET else Ck.MUTED, 4f)
}

private val psnCountryPreview = p3Diagram(labelText = previewTexts("us", "jp")) {
    globe(30f, 38f, 16f, NET)
    pill(sel("us", "jp"), 30f, 66f, tone())
    arrow(46f, 38f, 62f, 38f, Ck.MUTED)
    server(78f, 38f, 18f, tone(), true)
}

private val clansPreview = p3Diagram(P3_OFF_ON) {
    // Clan members and the Clans server: only reachable with the option on.
    server(80f, 38f, 18f, NET, after)
    for (i in 0 until 3) {
        val y = 22f + i * 16f
        dot(20f, y, 3f, Ck.GLYPH[i], if (after) 1f else 0.4f)
        link(26f, y, 70f, 38f, after, NET)
    }
    if (after) flow(26f, 38f, 70f, 38f, NET, 3)
}

private val upnpPreview = p3Diagram(P3_OFF_ON) {
    // The router opens the ports for the game by itself when UPnP is on.
    ps3(14f, 38f, 18f, Ck.GREEN)
    block(50f, 38f, 18f, 22f, 0xFF2D3646.toInt(), 0.95f)
    for (i in 0 until 3) dot(44f + i * 6f, 48f, 1.1f, if (after) Ck.GREEN else Ck.MUTED)
    globe(86f, 38f, 11f, NET)
    link(24f, 38f, 40f, 38f, true, NET)
    link(60f, 38f, 76f, 38f, after, NET)
    if (after) flow(60f, 38f, 76f, 38f, NET, 3) else no(68f, 38f, 5f)
}

private val bindAddressPreview = p3Diagram(labelText = previewTexts("0.0.0.0", "192.168.1.5")) {
    // Traffic leaves from every interface, or only from the one with this address.
    ps3(16f, 38f, 20f, Ck.GREEN)
    val lanes = 3
    for (i in 0 until lanes) {
        val y = 20f + i * 18f
        val on = !after || i == 1
        link(28f, 38f, 62f, y, on, NET, if (on) 1f else 0.5f)
        if (on) flow(28f, 38f, 62f, y, NET, 2)
        block(72f, y, 18f, 8f, if (on) NET else 0xFF2D3646.toInt(), 0.9f, sel("*", if (i == 1) ".5" else "×"), 3.8f, Ck.BLACK)
    }
}

private val dnsPreview = p3Diagram(labelText = previewTexts("8.8.8.8", "1.1.1.1")) {
    // A name is looked up on the chosen DNS server.
    ps3(14f, 38f, 18f, Ck.GREEN)
    server(80f, 38f, 18f, tone(), true)
    packet(24f, 38f, 70f, 38f, loop(2f), Ck.AMBER)
    pill(sel("8.8.8.8", "1.1.1.1"), 80f, 62f, tone(), 4f)
    pill("DNS", 50f, 24f, Ck.MUTED, 4f)
}

private val ipSwapPreview = p3Diagram(P3_OFF_ON) {
    // A DNS swap list sends chosen host names to other addresses.
    pill("host.net", 18f, 30f, Ck.AMBER, 4f)
    arrow(30f, 30f, 56f, 30f, Ck.MUTED)
    block(76f, 30f, 22f, 10f, if (after) Ck.GREEN else Ck.MUTED, 0.9f, sel("1.2.3.4", "5.6.7.8"), 3.6f, Ck.BLACK)
    if (after) arrow(76f, 40f, 76f, 54f, Ck.GREEN)
    mark(after, 88f, 60f)
}

private val derivedMacPreview = p3Diagram(P3_OFF_ON) {
    // The MAC address follows the console ID, so it stays the same from one launch to the next.
    block(20f, 34f, 20f, 12f, Ck.AMBER, 0.9f, "PSID", 4f, Ck.BLACK)
    arrow(32f, 34f, 52f, 34f, if (after) Ck.GREEN else Ck.MUTED)
    block(72f, 34f, 34f, 12f, if (after) Ck.GREEN else Ck.MUTED, 0.9f, sel("??:??:??", "00:1D:0D"), 4f, Ck.BLACK)
    pill(sel("random", "fixed"), 50f, 60f, tone())
}

// ---- Input ----------------------------------------------------------------------------------------

private val backgroundInputPreview = p3Diagram(P3_OFF_ON) {
    // Input still reaches the game while its window is not focused.
    gamepad(18f, 40f, 22f)
    block(70f, 38f, 40f, 26f, 0xFF1B212C.toInt(), if (after) 1f else 0.5f)
    game(70f, 38f, 36f, 22f, 0.55f, frozen = !after)
    link(32f, 40f, 50f, 38f, after, Ck.GREEN)
    if (after) flow(32f, 40f, 50f, 38f, Ck.GREEN, 3) else no(42f, 39f, 4f)
}

private fun peripheralPreview(kind: Int) = p3Diagram(labelText = coreChoices("disabled", "2_controllers")) {
    val n = sel(0, 2)
    for (i in 0 until 2) {
        val x = 32f + i * 36f
        val on = i < n
        val a = if (on) 1f else 0.25f
        when (kind) {
            0 -> { // Buzz! buzzer: a handset with a big red button.
                block(x, 40f, 14f, 22f, Ck.mixColor(0xFF2D3646.toInt(), Ck.BLUE, 0.4f), a)
                dot(x, 33f, 4f, Ck.RED, a)
                for (k in 0 until 4) block(x, 44f + k * 3.4f, 8f, 2f, Ck.GLYPH[k], a)
            }
            1 -> { // Guitar neck with fret buttons.
                block(x, 44f, 8f, 34f, 0xFF3A2C20.toInt(), a)
                for (k in 0 until 3) dot(x, 30f + k * 8f, 2f, Ck.GLYPH[k], a)
                block(x, 62f, 16f, 6f, Ck.AMBER, a)
            }
            else -> { // Turntable: a platter with a tonearm.
                dot(x, 42f, 11f, 0xFF1E2733.toInt(), a)
                ring(x, 42f, 11f, Ck.INK, a * 0.8f)
                dot(x, 42f, 3f, Ck.GOLD, a)
                line(x + 9f, 30f, x + 3f, 40f, Ck.INK, 0.8f, a)
            }
        }
    }
    pill(sel("0", "2"), 50f, 82f, tone())
}

private val cameraPreview = p3Diagram(labelText = coreChoices("disabled", "fake")) {
    // The game sees a camera: a test picture instead of a real image.
    block(26f, 38f, 22f, 16f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), 0.9f)
    dot(26f, 38f, 5f, 0xFF0A0E14.toInt())
    ring(26f, 38f, 5f, Ck.INK, 0.9f)
    if (after) {
        arrow(40f, 38f, 56f, 38f, Ck.GREEN)
        for (i in 0 until 6) block(66f + (i % 3) * 7f, 30f + (i / 3) * 10f, 6.4f, 8.6f, Ck.GLYPH[i % 4], 0.9f)
    } else {
        empty(72f, 38f, 28f, 22f)
        no(72f, 38f, 6f)
    }
}

private val cameraTypePreview = p3Diagram(labelText = coreChoices("eyetoy", "ps_eye")) {
    // Games ask for a specific camera model, which changes how they set up the picture.
    block(26f, 38f, if (after) 26f else 22f, if (after) 12f else 18f, Ck.MUTED, 0.8f)
    dot(26f, 38f, if (after) 4f else 5f, 0xFF0A0E14.toInt())
    ring(26f, 38f, if (after) 4f else 5f, Ck.INK, 0.9f)
    pill(sel("USB 1.1", "USB 2.0"), 66f, 38f, tone(), 4f)
    pill(sel("320×240", "640×480"), 66f, 56f, Ck.MUTED, 3.8f)
}

private val cameraFlipPreview = p3Diagram(labelText = coreChoices("none", "both")) {
    // The camera image mirrored horizontally, vertically or both.
    c.save()
    val cx = px(50f)
    val cy = py(38f)
    if (after) c.scale(-1f, -1f, cx, cy)
    boxRect.set(cx - 22f * u, cy - 14f * u, cx + 22f * u, cy + 14f * u)
    MiscKit.game(c, boxRect, t, 1f, 1.6f * u)
    Ck.label(c, "F", cx - 14f * u, cy - 6f * u, 8f * u, Ck.GOLD)
    c.restore()
}

private val cameraIdPreview = p3Diagram(labelText = previewTexts("0", "1")) {
    // Which of the phone's cameras the game gets.
    phone(30f, 38f, 52f)
    dot(24f, 22f, 2f, if (after) Ck.MUTED else Ck.GREEN)
    dot(36f, 56f, 2.6f, if (after) Ck.GREEN else Ck.MUTED)
    pill(sel("front", "back"), 68f, 38f, tone(), 4.2f)
    arrow(50f, 38f, 60f, 38f, Ck.MUTED)
}

private fun debugOverlayPreview(mouse: Boolean) = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (after) {
        MiscKit.rr(c, px(3f), py(6f), px(40f), py(52f), 2.4f * u, Ck.alpha(0xFF08121C.toInt(), 0.86f))
        if (mouse) {
            dot(16f, 28f, 9f, 0xFF1B212C.toInt())
            dot(16f + 4f * sin(t * 2f), 28f + 3f * sin(t * 2.6f), 1.6f, Ck.GREEN)
            Ck.label(c, "dx -4  dy 3", px(10f), py(46f), 3.4f * u, Ck.MUTED, android.graphics.Paint.Align.LEFT)
        } else {
            for (i in 0 until 2) {
                dot(12f + i * 15f, 22f, 6f, 0xFF1B212C.toInt())
                dot(12f + i * 15f + 3f * sin(t * 2f + i), 22f + 3f * sin(t * 1.6f + i), 1.5f, Ck.GREEN)
            }
            for (i in 0 until 4) block(12f + i * 8f, 40f, 5f, 5f, if ((t * 2f).toInt() % 4 == i) Ck.GREEN else 0xFF2D3646.toInt(), 1f)
        }
    }
}

private fun devicePreview(label: PreviewLabelText, body: P3.() -> Unit) = p3Diagram(labelText = label, body = body)

private val keyboardPreview = devicePreview(coreChoices("null", "basic")) {
    // A keyboard the game can read (text entry, shortcuts).
    for (r in 0 until 3) for (k in 0 until 7) {
        val on = after && r == 1 && k == (t * 3f).toInt() % 7
        block(28f + k * 7.6f, 26f + r * 9f, 6f, 7f, if (on) Ck.GREEN else 0xFF2D3646.toInt(), if (after) 1f else 0.45f)
    }
    if (!after) no(50f, 38f, 8f)
    pill(sel("×", "ABC"), 50f, 68f, tone())
}

private val mousePreview = devicePreview(coreChoices("null", "basic")) {
    // A mouse pointer the game can read.
    block(26f, 38f, 14f, 22f, 0xFF2D3646.toInt(), if (after) 1f else 0.45f)
    block(26f, 31f, 2f, 9f, Ck.MUTED, 1f)
    if (after) {
        val px0 = 56f + 16f * sin(t * 1.4f)
        val py0 = 38f + 10f * sin(t * 1.9f)
        Ck.path.reset()
        Ck.path.moveTo(px(px0), py(py0))
        Ck.path.lineTo(px(px0) + 3.4f * u, py(py0) + 9f * u)
        Ck.path.lineTo(px(px0) + 6.2f * u, py(py0) + 5.4f * u)
        Ck.path.close()
        Ck.fill.color = Ck.INK
        c.drawPath(Ck.path, Ck.fill)
    } else no(60f, 38f, 8f)
}

private val sdlMappingsPreview = p3Diagram(P3_OFF_ON) {
    // The SDL controller database tells the emulator which button is which on many gamepads.
    gamepad(30f, 38f, 24f, if (after) 1f else 0.6f)
    pill(sel("?", "✓"), 62f, 38f, tone())
    block(82f, 38f, 18f, 24f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), 0.9f, "DB", 5f, if (after) Ck.BLACK else Ck.MUTED)
}

private val lockOverlayPreview = p3Diagram(P3_OFF_ON) {
    // Only player one's controller can move around the native overlay menus.
    gamepad(18f, 22f, 15f)
    gamepad(18f, 56f, 15f, if (after) 0.4f else 1f)
    pill("P1", 34f, 22f, Ck.GREEN, 3.8f)
    pill("P2", 34f, 56f, if (after) Ck.MUTED else Ck.GREEN, 3.8f)
    block(74f, 38f, 34f, 34f, 0xFF1B212C.toInt(), 0.95f)
    lines(74f, 28f, 24f, 4, Ck.MUTED, 0.8f, 6f)
    flow(36f, 22f, 56f, 36f, Ck.GREEN, 2)
    if (after) no(46f, 52f, 4f) else flow(36f, 56f, 56f, 42f, Ck.GREEN, 2, offset = 0.4f)
}

private val midiPreview = p3Diagram(labelText = coreChoices("disabled", "keyboard")) {
    // Up to three emulated MIDI instruments the game can play or listen to.
    for (i in 0 until 3) {
        val y = 20f + i * 17f
        val on = after && i == 0
        block(26f, y, 30f, 11f, if (on) Ck.GREEN else 0xFF2D3646.toInt(), if (on) 0.95f else 0.55f)
        for (k in 0 until 6) block(14f + k * 4.6f, y, 2.8f, 8f, if (on) Ck.BLACK else Ck.MUTED, 0.7f)
        if (on) flow(44f, y, 74f, 38f, Ck.GREEN, 2)
    }
    block(82f, 38f, 14f, 14f, if (after) Ck.AMBER else 0xFF2D3646.toInt(), 0.9f, "♫", 6f, Ck.BLACK)
}

private val mouseGyroPreview = p3Diagram(P3_OFF_ON) {
    // Moving the mouse tilts the emulated motion sensor, like turning the controller.
    block(24f, 40f, 12f, 18f, 0xFF2D3646.toInt(), 1f)
    val tilt = sin(t * 1.6f)
    if (after) arrow(24f, 56f, 24f + 8f * tilt, 56f, Ck.GREEN)
    gamepad(66f, 38f, 22f)
    arrow(66f, 24f, 66f + 14f * (if (after) tilt else 0f), 24f, tone())
}

private val moveHandlerPreview = p3Diagram(labelText = coreChoices("fake", "real")) {
    // PS Move: a controller with a glowing sphere; "fake" drives it from the pad or mouse.
    block(40f, 48f, 8f, 26f, 0xFF2D3646.toInt(), 1f)
    dot(40f, 28f, 7f, if (after) Ck.GLYPH[2] else Ck.MUTED)
    glow(40f, 28f, 7f, if (after) Ck.GLYPH[2] else Ck.MUTED, 0.8f)
    if (after) {
        icon(Ck.ICON_USB, 70f, 38f, 8f, Ck.GREEN)
    } else {
        gamepad(72f, 38f, 18f)
    }
}

private val keepPadsPreview = p3Diagram(P3_OFF_ON) {
    // The game keeps showing a controller as connected even when it is unplugged.
    for (i in 0 until 3) {
        val on = i == 0
        gamepad(22f + i * 28f, 38f, 14f, if (on) 1f else if (after) 0.9f else 0.25f)
        dot(22f + i * 28f, 56f, 1.8f, if (on || after) Ck.GREEN else Ck.RED)
    }
}

private val padHandlerModePreview = p3Diagram(labelText = coreChoices("single_threaded", "multi_threaded")) {
    // Controllers polled one after the other on one thread, or each on its own.
    for (i in 0 until 3) {
        val y = 20f + i * 16f
        gamepad(16f, y, 8f)
        val k = loop(2.4f)
        val start = if (after) 0f else i / 3f
        block(30f + 56f * k * 0.5f, y, 4f, 6f, Ck.TEAL, if (after || k in start..(start + 0.34f)) 1f else 0.25f)
        line(28f, y, 90f, y, Ck.MUTED, 0.3f, 0.4f)
    }
    gauge(88f, 66f, 6f, sel(0.6f, 0.9f), tone())
}

private val moveCursorPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (after) {
        val x = 50f + 22f * sin(t * 1.1f)
        val y = 40f + 14f * sin(t * 1.5f)
        ring(x, y, 4.4f, Ck.GREEN, 1f, 2f)
        dot(x, y, 1f, Ck.GREEN)
    }
}

internal val ps3DeviceEntries: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        R.string.core_help_audio_renderer to audioRendererPreview,
        R.string.core_help_audio_audio_provider to audioProviderPreview,
        R.string.core_help_audio_rsxaudio_avport to avportPreview,
        R.string.core_help_audio_audio_channel_layout to channelLayoutPreview,
        R.string.core_help_audio_audio_format to audioFormatPreview,
        R.string.core_help_audio_audio_formats to audioFormatsPreview,
        R.string.core_help_audio_audio_device to audioDevicePreview,
        R.string.core_help_audio_convert_to_16_bit to to16BitPreview,
        R.string.core_help_audio_dump_to_file to dumpToFilePreview,
        R.string.core_help_audio_enable_buffering to bufferingPreview,
        R.string.core_help_audio_enable_time_stretching to timeStretchPreview,
        R.string.core_help_audio_time_stretching_threshold to stretchThresholdPreview,
        R.string.core_help_audio_microphone_type to micTypePreview,
        R.string.core_help_audio_microphone_devices to micDevicesPreview,
        R.string.core_help_audio_music_handler to musicHandlerPreview,
        R.string.core_help_audio_cubeb_backend to cubebBackendPreview,
        R.string.core_help_audio_recording_compatible to recordingCompatPreview,

        R.string.core_help_net_internet_enabled to internetPreview,
        R.string.core_help_net_psn_status to psnStatusPreview,
        R.string.core_help_net_psn_country to psnCountryPreview,
        R.string.core_help_net_clans_enabled to clansPreview,
        R.string.core_help_net_upnp_enabled to upnpPreview,
        R.string.core_help_net_bind_address to bindAddressPreview,
        R.string.core_help_net_dns_address to dnsPreview,
        R.string.core_help_net_ip_swap_list to ipSwapPreview,
        R.string.core_help_net_derive_mac_from_psid to derivedMacPreview,

        R.string.core_help_input_output_background_input_enabled to backgroundInputPreview,
        R.string.core_help_input_output_buzz_emulated_controller to peripheralPreview(0),
        R.string.core_help_input_output_ghltar_emulated_controller to peripheralPreview(1),
        R.string.core_help_input_output_turntable_emulated_controller to peripheralPreview(2),
        R.string.core_help_input_output_camera to cameraPreview,
        R.string.core_help_input_output_camera_type to cameraTypePreview,
        R.string.core_help_input_output_camera_flip to cameraFlipPreview,
        R.string.core_help_input_output_camera_id to cameraIdPreview,
        R.string.core_help_input_output_io_debug_overlay to debugOverlayPreview(mouse = false),
        R.string.core_help_input_output_mouse_debug_overlay to debugOverlayPreview(mouse = true),
        R.string.core_help_input_output_keyboard to keyboardPreview,
        R.string.core_help_input_output_mouse to mousePreview,
        R.string.core_help_input_output_load_sdl_gamecontroller_mappings to sdlMappingsPreview,
        R.string.core_help_input_output_lock_overlay_input_to_player_one to lockOverlayPreview,
        R.string.core_help_input_output_emulated_midi_devices to midiPreview,
        R.string.core_help_input_output_mouse_based_gyro_enabled to mouseGyroPreview,
        R.string.core_help_input_output_move to moveHandlerPreview,
        R.string.core_help_input_output_keep_pads_connected to keepPadsPreview,
        R.string.core_help_input_output_pad_handler_mode to padHandlerModePreview,
        R.string.core_help_input_output_show_move_cursor to moveCursorPreview
    )
}
