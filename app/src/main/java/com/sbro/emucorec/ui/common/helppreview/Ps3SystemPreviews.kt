// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.ui.common.helppreview

import android.graphics.Paint
import android.graphics.RectF
import com.sbro.emucorec.R
import kotlin.math.max
import kotlin.math.sin

/*
 * Help previews for the RPCS3 system settings (language, region, date, time, buttons), the virtual file
 * system and disk cache, and the miscellaneous options: window behaviour, pausing, music, scanning, the
 * native overlay hints and the popups.
 */

private fun P3.sceneAt(scene: MiniScene, o: SceneOptions = GfxKit.PLAIN) = scene.draw(c, w, h, t, o)

// ---- System ---------------------------------------------------------------------------------------

private val dateFormatPreview = p3Diagram(labelText = coreChoices("ddmmyyyy", "mmddyyyy")) {
    // The same day written in the PS3's menus the way the chosen format orders it.
    block(50f, 32f, 62f, 16f, 0xFF1B212C.toInt(), 1f, sel("31.12.2026", "12.31.2026"), 6f, tone())
    pill(sel("D M Y", "M D Y"), 50f, 58f, Ck.MUTED, 4.2f)
}

private val timeFormatPreview = p3Diagram(labelText = coreChoices("clock24", "clock12")) {
    clock(24f, 38f, 15f, tone())
    block(66f, 38f, 38f, 16f, 0xFF1B212C.toInt(), 1f, sel("18:30", "6:30 PM"), 6f, tone())
}

private val enterButtonPreview = p3Diagram(labelText = coreChoices("enter_with_cross", "enter_with_circle")) {
    // The button that confirms in system dialogs; the other one cancels.
    block(50f, 36f, 56f, 36f, 0xFF1B212C.toInt(), 1f)
    lines(50f, 24f, 34f, 2, Ck.MUTED, 0.8f, 6f)
    val okKind = sel(Ck.CROSS, Ck.CIR)
    val noKind = sel(Ck.CIR, Ck.CROSS)
    block(36f, 48f, 18f, 8f, Ck.GREEN, 0.95f)
    block(64f, 48f, 18f, 8f, Ck.MUTED, 0.6f)
    Ck.glyph(c, okKind, px(31f), py(48f), 3f * u, Ck.BLACK, 1f)
    Ck.glyph(c, noKind, px(59f), py(48f), 3f * u, Ck.INK, 0.8f)
}

private val keyboardTypePreview = p3Diagram(labelText = coreChoices("english_keyboard_us_standard", "german_keyboard")) {
    // One key swaps place between layouts: Y and Z.
    val keys = if (after) "QWERTZ" else "QWERTY"
    for (i in keys.indices) {
        val special = i == 5
        block(22f + i * 11.2f, 36f, 9f, 11f, if (special) tone() else 0xFF2D3646.toInt(), 1f, keys[i].toString(), 5f, if (special) Ck.BLACK else Ck.INK)
    }
    pill(sel("US", "DE"), 50f, 62f, tone())
}

private val languagePreview = p3Diagram(labelText = coreChoices("english_us", "japanese")) {
    // The language the PS3 reports; games pick their own text from it.
    block(50f, 32f, 58f, 20f, 0xFF1B212C.toInt(), 1f, sel("Start", "スタート"), 7f, tone())
    pill(sel("EN", "JA"), 50f, 58f, Ck.MUTED, 4.2f)
}

private val licenseAreaPreview = p3Diagram(labelText = coreChoices("scea", "scej")) {
    // The console's region: games and discs of another region may refuse to start.
    disc(30f, 38f, 15f, tone())
    block(66f, 38f, 22f, 22f, tone(), 0.95f, sel("A", "J"), 9f, Ck.BLACK)
    pill(sel("SCEA", "SCEJ"), 66f, 62f, tone(), 4f)
}

// ---- Virtual file system --------------------------------------------------------------------------

private val emptyTmpPreview = p3Diagram(P3_OFF_ON) {
    // Temporary files in the PS3's tmp folder are removed at every start.
    folder(30f, 36f, 22f, Ck.AMBER)
    val files = sel(5, 0)
    for (i in 0 until files) block(56f + i * 7f, 36f, 5.4f, 9f, Ck.MUTED, 0.9f)
    if (after) pill("0", 60f, 36f, Ck.GREEN)
    mark(after, 88f, 36f)
}

private val hostRootPreview = p3Diagram(P3_OFF_ON) {
    // /host_root/ shows the phone's own storage to homebrew; leave it off for normal games.
    folder(24f, 30f, 20f, Ck.AMBER)
    txt("dev_hdd0", 24f, 44f, 3.6f, Ck.MUTED)
    if (after) {
        folder(24f, 62f, 20f, Ck.RED)
        txt("host_root", 24f, 76f, 3.6f, Ck.RED)
        arrow(40f, 62f, 66f, 50f, Ck.RED)
        block(80f, 50f, 20f, 26f, Ck.MUTED, 0.9f, "SD", 5f)
    } else {
        empty(24f, 62f, 22f, 16f)
    }
}

private val limitCachePreview = p3Diagram(P3_OFF_ON) {
    // Old cache files are removed at launch when the cache grows past the limit.
    val grow = 0.35f + 0.55f * loop(5f)
    meter(52f, 36f, 64f, if (after) min2(grow, 0.6f) else grow, if (after) Ck.GREEN else Ck.AMBER, hu = 6f)
    if (after) {
        val xx = px(52f) - 32f * u + 64f * u * 0.6f
        MiscKit.line(c, xx, py(26f), xx, py(46f), Ck.RED, 1.6f * d)
    }
    pill(sel("∞", "5 GB"), 52f, 64f, tone())
}

private fun min2(a: Float, b: Float) = if (a < b) a else b

private val cacheSizePreview = p3Diagram(labelText = previewTexts("1024", "10240")) {
    val limit = sel(0.2f, 0.9f)
    meter(52f, 36f, 64f, 0.6f, Ck.mixColor(Ck.AMBER, Ck.GREEN, limit), hu = 6f)
    val xx = px(52f) - 32f * u + 64f * u * limit
    MiscKit.line(c, xx, py(26f), xx, py(46f), Ck.RED, 1.6f * d)
    pill(sel("1 GB", "10 GB"), 52f, 64f, tone())
}

// ---- Window and behaviour -------------------------------------------------------------------------

private val gameModePreview = p3Diagram(P3_OFF_ON) {
    // Android's game mode raises CPU and GPU clocks while the game runs.
    chip(24f, 36f, 14f, Ck.TEAL, "CPU")
    chip(60f, 36f, 14f, Ck.GOLD, "GPU")
    icon(Ck.ICON_FF, 86f, 36f, 8f, if (after) Ck.GREEN else Ck.MUTED)
    gauge(42f, 84f, 8f, sel(0.55f, 0.9f), tone())
}

private val exitWhenFinishedPreview = p3Diagram(P3_OFF_ON) {
    // After the game closes the app either returns to the library or closes too.
    block(26f, 36f, 26f, 18f, Ck.MUTED, 0.6f, "×", 8f)
    arrow(42f, 36f, 56f, 36f, Ck.MUTED)
    if (after) {
        phone(76f, 38f, 50f)
        pill("home", 76f, 62f, Ck.MUTED, 3.8f)
    } else {
        for (i in 0 until 4) block(66f + (i % 2) * 14f, 28f + (i / 2) * 14f, 11f, 11f, Ck.GLYPH[i], 0.9f)
        pill("library", 76f, 62f, Ck.GREEN, 3.8f)
    }
}

private val pauseHomeMenuPreview = p3Diagram(P3_OFF_ON) {
    // Opening the home menu pauses the game behind it as well.
    game(36f, 38f, 52f, 30f, frozen = after)
    block(76f, 38f, 18f, 32f, 0xFF1B212C.toInt(), 0.95f)
    lines(76f, 28f, 12f, 4, Ck.MUTED, 0.8f, 6f)
    if (after) {
        block(30f, 38f, 3f, 12f, Ck.INK, 0.95f)
        block(37f, 38f, 3f, 12f, Ck.INK, 0.95f)
    }
}

private val pauseFocusPreview = p3Diagram(P3_OFF_ON) {
    // Switching to another app pauses the game until you come back.
    phone(30f, 38f, 62f)
    val s = Ck.screen
    tmpRect.set(s.left, s.top, s.right, s.bottom)
    MiscKit.game(c, tmpRect, if (after) -1f else t, 0.55f, 2f * u)
    block(66f, 38f, 16f, 22f, Ck.MUTED, 0.5f)
    arrow(46f, 38f, 56f, 38f, Ck.MUTED)
    if (after) {
        block(27f, 38f, 3f, 12f, Ck.INK, 0.95f)
        block(33f, 38f, 3f, 12f, Ck.INK, 0.95f)
    }
}

private val bootMusicPreview = p3Diagram(P3_OFF_ON) {
    // The PS3 start-up jingle plays while the game boots.
    block(30f, 38f, 34f, 22f, 0xFF1B212C.toInt(), 1f, "PS3", 8f, Ck.INK)
    speaker(70f, 38f, 15f, if (after) Ck.INK else Ck.MUTED, if (after) 1f else 0f)
    if (after) Ck.label(c, "♪", px(84f), py(26f - 3f * sin(t * 3f)), 7f * u, Ck.GOLD) else no(84f, 38f, 5f)
}

private val displaySleepPreview = p3Diagram(P3_OFF_ON) {
    // The screen stays awake while a game runs, instead of dimming after a few idle seconds.
    phone(34f, 38f, 62f, 1f)
    val s = Ck.screen
    tmpRect.set(s.left, s.top, s.right, s.bottom)
    MiscKit.game(c, tmpRect, t, if (after) 1f else 0.2f, 2f * u)
    if (!after) pill("zz", 66f, 30f, Ck.MUTED)
    mark(after, 80f, 50f)
}

private val fullscreenStartPreview = p3Diagram(P3_OFF_ON) {
    block(52f, 36f, 80f, 44f, 0xFF1B212C.toInt(), 1f)
    val k = sel(0.6f, 1f)
    game(52f, 36f, 76f * k, 40f * k)
    pill(sel("window", "full"), 52f, 66f, tone())
}

private val autoStartPreview = p3Diagram(P3_OFF_ON) {
    // After booting, the game starts by itself; off, it waits paused at its first frame.
    game(40f, 38f, 52f, 30f, frozen = !after)
    if (!after) icon(Ck.ICON_PLAY, 76f, 38f, 10f, Ck.AMBER) else ok(76f, 38f, 6f)
    meter(40f, 66f, 52f, 1f, tone())
}

private val nativeUiPreview = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (after) {
        MiscKit.rr(c, px(60f), py(12f), px(96f), py(60f), 2.4f * u, Ck.alpha(0xFF0E151F.toInt(), 0.9f))
        for (i in 0 until 3) block(78f, 22f + i * 12f, 28f, 8f, if (i == (t * 1.4f).toInt() % 3) Ck.GREEN else 0xFF2D3646.toInt(), 1f)
    }
}

private val recursiveScanPreview = p3Diagram(P3_OFF_ON) {
    // Games stored in sub-folders are found too, not only the ones directly in the chosen folder.
    folder(20f, 24f, 16f, Ck.AMBER)
    block(38f, 24f, 10f, 9f, Ck.GREEN, 0.95f)
    folder(34f, 48f, 14f, Ck.AMBER, 0.9f)
    arrow(22f, 30f, 28f, 44f, Ck.MUTED)
    block(52f, 48f, 10f, 9f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), if (after) 0.95f else 0.6f)
    folder(34f, 70f, 14f, Ck.AMBER, 0.9f)
    block(52f, 70f, 10f, 9f, if (after) Ck.GREEN else 0xFF2D3646.toInt(), if (after) 0.95f else 0.6f)
    pill(sel("1", "3"), 80f, 46f, tone())
}

private val windowTitlePreview = p3Diagram(P3_OFF_ON) {
    // The text in the window's title bar: just the game, or the game with frame rate and renderer.
    block(50f, 28f, 80f, 12f, 0xFF2D3646.toInt(), 1f, sel("Game", "FPS: 60 | Vulkan | Game"), 4.2f, Ck.INK)
    game(50f, 56f, 64f, 26f)
}

private val mslFastMathPreview = p3Diagram(P3_OFF_ON) {
    // Fast math lets shaders skip strict number rules; turning it off follows the standard exactly.
    block(30f, 34f, 28f, 12f, Ck.BLUE, 0.85f, "x÷0", 4.6f)
    block(72f, 34f, 28f, 12f, if (after) Ck.GREEN else Ck.AMBER, 0.9f, if (after) "inf" else "NaN?", 4.6f, Ck.BLACK)
    arrow(46f, 34f, 56f, 34f, Ck.MUTED)
    tradeoff(sel(1f, 0.85f), sel(0.65f, 1f), y = 66f)
}

// ---- Popups and hints -----------------------------------------------------------------------------

private val tmpRect = RectF()

/** The overlay hint or popup: nothing before, a small card sliding in at the top after, with [glyph] at its left. */
private fun hintPreview(glyph: P3.(Float, Float) -> Unit) = p3Scene(P3_OFF_ON) { scene ->
    sceneAt(scene)
    if (after) {
        val k = span(loop(4f), 0f, 0.12f)
        val y = 6f + (1f - k) * -14f
        MiscKit.rr(c, px(22f), py(y), px(78f), py(y + 20f), 3f * u, Ck.alpha(0xFF0E151F.toInt(), 0.94f))
        MiscKit.rrStroke(c, px(22f), py(y), px(78f), py(y + 20f), 3f * u, Ck.alpha(Ck.WHITE, 0.16f), 1.2f * d)
        glyph(30f, y + 10f)
        lines(58f, y + 7f, 28f, 3, Ck.MUTED, 0.85f, 3.6f)
    }
}

private fun P3.stickGlyph(x: Float, y: Float) {
    ring(x, y, 4.6f, Ck.TEAL, 1f, 1.6f)
    dot(x + 1.4f, y - 1f, 2.2f, Ck.TEAL)
}

private fun P3.friendGlyph(x: Float, y: Float) {
    dot(x, y - 1.6f, 2.2f, Ck.TEAL)
    block(x, y + 3f, 7f, 3.6f, Ck.TEAL, 1f)
}

private fun P3.compileGlyph(x: Float, y: Float, tag: String, color: Int) {
    chip(x, y, 8f, color, tag)
    EmuKit.gear(c, px(x + 6f), py(y + 3.6f), 2.8f * u, Ck.AMBER, t * 0.5f)
}

internal val ps3SystemEntries: List<Pair<Int, CustomPreview>> by lazy {
    listOf(
        R.string.core_help_system_date_format to dateFormatPreview,
        R.string.core_help_system_time_format to timeFormatPreview,
        R.string.core_help_system_enter_button_assignment to enterButtonPreview,
        R.string.core_help_system_keyboard_type to keyboardTypePreview,
        R.string.core_help_system_language to languagePreview,
        R.string.core_help_system_license_area to licenseAreaPreview,

        R.string.core_help_vfs_empty_dev_hdd0_tmp to emptyTmpPreview,
        R.string.core_help_vfs_enable_host_root to hostRootPreview,
        R.string.core_help_vfs_limit_disk_cache_size to limitCachePreview,
        R.string.core_help_vfs_disk_cache_maximum_size_mb to cacheSizePreview,

        R.string.core_help_miscellaneous_enable_gamemode to gameModePreview,
        R.string.core_help_miscellaneous_exit_rpcs3_when_process_finishes to exitWhenFinishedPreview,
        R.string.core_help_miscellaneous_pause_emulation_during_home_menu to pauseHomeMenuPreview,
        R.string.core_help_miscellaneous_pause_emulation_on_rpcs3_focus_loss to pauseFocusPreview,
        R.string.core_help_miscellaneous_play_music_during_boot_sequence to bootMusicPreview,
        R.string.core_help_miscellaneous_prevent_display_sleep_while_running_games to displaySleepPreview,
        R.string.core_help_miscellaneous_start_games_in_fullscreen_mode to fullscreenStartPreview,
        R.string.core_help_miscellaneous_automatically_start_games_after_boot to autoStartPreview,
        R.string.core_help_miscellaneous_use_native_user_interface to nativeUiPreview,
        R.string.core_help_miscellaneous_use_recursive_scan to recursiveScanPreview,
        R.string.core_help_miscellaneous_window_title_format to windowTitlePreview,
        R.string.core_help_video_disable_msl_fast_math to mslFastMathPreview,
        R.string.core_help_video_log_shader_programs to ps3LogPreview(0.6f),

        R.string.core_help_miscellaneous_show_analog_limiter_toggle_hint to hintPreview { x, y -> stickGlyph(x, y) },
        R.string.core_help_miscellaneous_show_autosave_autoload_hint to hintPreview { x, y -> icon(Ck.ICON_SAVE, x, y, 5f, Ck.TEAL) },
        R.string.core_help_miscellaneous_show_capture_hints to hintPreview { x, y -> icon(Ck.ICON_SHOT, x, y, 5f, Ck.TEAL) },
        R.string.core_help_miscellaneous_show_fatal_error_hints to hintPreview { x, y -> no(x, y, 4.6f) },
        R.string.core_help_miscellaneous_show_mouse_and_keyboard_toggle_hint to hintPreview { x, y -> icon(Ck.ICON_KEYS, x, y, 5f, Ck.TEAL) },
        R.string.core_help_miscellaneous_show_ppu_compilation_hint to hintPreview { x, y -> compileGlyph(x, y, "PPU", Ck.TEAL) },
        R.string.core_help_miscellaneous_show_spu_compilation_hint to hintPreview { x, y -> compileGlyph(x, y, "SPU", Ck.BLUE) },
        R.string.core_help_miscellaneous_show_shader_compilation_hint to hintPreview { x, y -> compileGlyph(x, y, "GPU", Ck.GOLD) },
        R.string.core_help_miscellaneous_show_pressure_intensity_toggle_hint to hintPreview { x, y -> icon(Ck.ICON_GAUGE, x, y, 5f, Ck.TEAL) },
        R.string.core_help_miscellaneous_show_rpcn_popups to hintPreview { x, y -> friendGlyph(x, y) },
        R.string.core_help_miscellaneous_show_trophy_popups to hintPreview { x, y -> trophy(x, y, 8f, Ck.GOLD) }
    )
}
