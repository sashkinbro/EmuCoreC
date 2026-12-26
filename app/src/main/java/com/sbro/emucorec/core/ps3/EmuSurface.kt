// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

package com.sbro.emucorec.core.ps3

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.sbro.emucorec.core.DisplayResolution
import com.sbro.emucorec.core.Ps3Runtime

/** Native rendering target used by the ECC core. */
class EmuSurface(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private val emulator = context as? Emulator
    private val doubleTapDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(event: MotionEvent): Boolean {
                return performClick()
            }
        },
    ).apply { setIsLongpressEnabled(false) }

    private var displayResolution = DisplayResolution.SCREEN
    private var fixedSurfaceSize: Pair<Int, Int>? = null

    init {
        holder.addCallback(this)
        // The picture must not get Android's light overlay while it has the focus.
        defaultFocusHighlightEnabled = false
        isFocusable = true
        isFocusableInTouchMode = true
    }

    /** Gives the game surface fewer pixels than the view covers; the display stretches it to the view. */
    fun applyDisplayResolution(value: Int) {
        if (displayResolution == value) return
        displayResolution = value
        resizeSurface()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        resizeSurface()
    }

    private fun resizeSurface() {
        // Not laid out yet: onSizeChanged comes back here.
        if (width <= 0 || height <= 0) return
        val size = DisplayResolution.surfaceSize(displayResolution, width, height)
        if (size == fixedSurfaceSize) return
        fixedSurfaceSize = size
        if (size == null) holder.setSizeFromLayout() else holder.setFixedSize(size.first, size.second)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        doubleTapDetector.onTouchEvent(event)
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        emulator?.requestOverlayMenuButtonReveal()
        return true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        // The surface's own size, not the view's: the display resolution can make it smaller.
        val frame = holder.surfaceFrame
        if (frame.width() > 1 && frame.height() > 1) {
            Ps3Runtime.attachSurface(holder.surface, frame.width(), frame.height(), currentRefreshRate())
            emulator?.onEmulationSurfaceReady()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (width > 1 && height > 1) {
            Ps3Runtime.attachSurface(holder.surface, width, height, currentRefreshRate())
            emulator?.onEmulationSurfaceReady()
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Ps3Runtime.detachSurface()
    }

    private fun currentRefreshRate(): Double =
        display?.refreshRate?.toDouble()?.takeIf { it.isFinite() && it >= 20.0 } ?: 60.0
}
