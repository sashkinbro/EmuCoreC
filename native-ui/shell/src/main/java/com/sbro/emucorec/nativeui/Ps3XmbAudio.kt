// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.nativeui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File

/**
 * Low-latency SoundPool UI SFX (extracted from system_plugin.rco) plus
 * MediaPlayer playback for coldboot_stereo.ac3 (when supported by device).
 */
class Ps3XmbAudio(private val context: Context) {
    private var soundPool: SoundPool? = null
    private val soundIds = IntArray(10)
    private var coldbootPlayer: MediaPlayer? = null
    private var bgmPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var fadeRunnable: Runnable? = null
    @Volatile var keyToneEnabled: Boolean = true
    @Volatile var coldbootEnabled: Boolean = true
    @Volatile var bgmEnabled: Boolean = true
    @Volatile private var pendingChimeOnLoad: Boolean = false
    private val loadedIds = BooleanArray(10)

    fun init(resourceRoot: String) {
        release()
        val pool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        soundPool = pool
        loadedIds.fill(false)
        pendingChimeOnLoad = false
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                val idx = soundIds.indexOf(sampleId)
                if (idx >= 0) {
                    loadedIds[idx] = true
                    if (idx == 6 && pendingChimeOnLoad) {
                        pendingChimeOnLoad = false
                        if (coldbootEnabled) {
                            pool.play(sampleId, 0.72f, 0.72f, 1, 0, 1.0f)
                        }
                    }
                }
            }
        }

        val names = arrayOf(
            "snd_cursor.wav",          // 0
            "snd_decide.wav",          // 1
            "snd_cancel.wav",          // 2
            "snd_category_decide.wav", // 3
            "snd_option.wav",          // 4
            "snd_error.wav",           // 5
            "snd_system_ok.wav",       // 6
            "snd_system_ng.wav",       // 7
            "snd_trophy.wav",          // 8
            "snd_system_ok.wav",       // 9 (gameboot chime)
        )
        val audioDir = File(resourceRoot, "audio")
        names.forEachIndexed { idx, fileName ->
            val f = File(audioDir, fileName)
            if (f.isFile) {
                soundIds[idx] = pool.load(f.absolutePath, 1)
            }
        }
    }

    fun play(soundIndex: Int) {
        if (!keyToneEnabled || soundIndex !in soundIds.indices) return
        val sid = soundIds[soundIndex]
        if (sid != 0) {
            soundPool?.play(sid, 0.72f, 0.72f, 1, 0, 1.0f)
        }
    }

    fun playColdboot(resourceRoot: String) {
        if (!coldbootEnabled) return
        stopColdboot()
        val ac3 = File(resourceRoot, "audio/coldboot_stereo.ac3")
        if (!ac3.isFile) return
        runCatching {
            coldbootPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(ac3.absolutePath)
                setVolume(0.75f, 0.75f)
                setOnCompletionListener { stopColdboot() }
                setOnErrorListener { _, _, _ ->
                    stopColdboot()
                    playColdbootFallbackChime()
                    true
                }
                prepareAsync()
                setOnPreparedListener { start() }
            }
        }.onFailure {
            Log.d("Ps3XmbAudio", "coldboot_stereo.ac3 unsupported on this device codec; playing chime")
            playColdbootFallbackChime()
        }
    }

    private fun playColdbootFallbackChime() {
        if (!coldbootEnabled) return
        if (loadedIds[6] && soundIds[6] != 0) {
            soundPool?.play(soundIds[6], 0.72f, 0.72f, 1, 0, 1.0f)
        } else {
            pendingChimeOnLoad = true
        }
    }

    fun stopColdboot() {
        runCatching {
            coldbootPlayer?.release()
        }
        coldbootPlayer = null
    }

    fun playBgm(path: String) {
        if (!bgmEnabled || path.isEmpty()) {
            stopBgm()
            return
        }
        stopBgm()
        val f = File(path)
        if (!f.isFile) return
        runCatching {
            bgmPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(f.absolutePath)
                isLooping = true
                setVolume(0.55f, 0.55f)
                setOnErrorListener { _, _, _ -> stopBgm(); true }
                prepareAsync()
                setOnPreparedListener { start() }
            }
        }
    }

    fun fadeOutBgm(durationMs: Long = 220L) {
        val player = bgmPlayer ?: return
        cancelBgmFade()
        val steps = 6
        val stepDelay = (durationMs / steps).coerceAtLeast(16L)
        var step = 0
        val r = object : Runnable {
            override fun run() {
                if (bgmPlayer !== player) return
                step++
                val vol = 0.55f * (1f - step.toFloat() / steps.toFloat()).coerceAtLeast(0f)
                runCatching { player.setVolume(vol, vol) }
                if (step >= steps) {
                    stopBgm()
                } else {
                    mainHandler.postDelayed(this, stepDelay)
                }
            }
        }
        fadeRunnable = r
        mainHandler.post(r)
    }

    private fun cancelBgmFade() {
        fadeRunnable?.let(mainHandler::removeCallbacks)
        fadeRunnable = null
    }

    fun stopBgm() {
        cancelBgmFade()
        runCatching { bgmPlayer?.release() }
        bgmPlayer = null
    }

    fun release() {
        stopColdboot()
        stopBgm()
        soundPool?.release()
        soundPool = null
        soundIds.fill(0)
        loadedIds.fill(false)
        pendingChimeOnLoad = false
    }
}
