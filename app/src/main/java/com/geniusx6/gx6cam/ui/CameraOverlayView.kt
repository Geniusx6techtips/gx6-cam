// Lens GX6 — preview overlay: rule-of-thirds grid, tap-focus ring and the
// Portrait centre-crop guide. Drawn, not faked: Portrait shows exactly the
// 4:5 centre region that will be kept, with no synthetic blur promised.
// Copyright (c) 2026 GeniusX6 (Adhip Pandey) — free, unlimited.
package com.geniusx6.gx6cam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

class CameraOverlayView(context: Context) : View(context) {

    var showGrid: Boolean = false
        set(value) { field = value; invalidate() }

    /** Portrait guide: dim everything outside the centre 4:5 crop. */
    var showPortraitGuide: Boolean = false
        set(value) { field = value; invalidate() }

    private var focusX = -1f
    private var focusY = -1f
    private var focusShownAt = 0L
    private var focusLocked = false

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF
        strokeWidth = context.dpF(1f)
        style = Paint.Style.STROKE
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Gx.Color.brandGreenBright
        strokeWidth = context.dpF(2f)
        style = Paint.Style.STROKE
    }
    private val dimPaint = Paint().apply { color = 0x73000000 }
    private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = context.dpF(2f)
        style = Paint.Style.STROKE
    }

    /** The centre 4:5 crop rectangle (portrait) / 5:4 (landscape), in view px. */
    fun portraitCropRect(): RectF {
        val w = width.toFloat(); val h = height.toFloat()
        val targetAspect = if (h >= w) 4f / 5f else 5f / 4f   // width / height
        var cw = w; var ch = cw / targetAspect
        if (ch > h) { ch = h; cw = ch * targetAspect }
        val left = (w - cw) / 2f; val top = (h - ch) / 2f
        return RectF(left, top, left + cw, top + ch)
    }

    fun showFocus(x: Float, y: Float, locked: Boolean = false) {
        focusX = x; focusY = y; focusLocked = locked
        focusShownAt = System.currentTimeMillis()
        invalidate()
        postDelayed({ invalidate() }, 900)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (showPortraitGuide) {
            val r = portraitCropRect()
            // Dim outside the crop so the kept region is obvious.
            canvas.drawRect(0f, 0f, w, r.top, dimPaint)
            canvas.drawRect(0f, r.bottom, w, h, dimPaint)
            canvas.drawRect(0f, r.top, r.left, r.bottom, dimPaint)
            canvas.drawRect(r.right, r.top, w, r.bottom, dimPaint)
            canvas.drawRoundRect(r, context.dpF(16f), context.dpF(16f), guidePaint)
            // Centre oval: put the subject's face here.
            val ow = r.width() * 0.52f; val oh = r.height() * 0.42f
            val cx = r.centerX(); val cy = r.top + r.height() * 0.38f
            canvas.drawOval(cx - ow / 2, cy - oh / 2, cx + ow / 2, cy + oh / 2, guidePaint)
        }

        if (showGrid) {
            for (i in 1..2) {
                canvas.drawLine(w * i / 3f, 0f, w * i / 3f, h, gridPaint)
                canvas.drawLine(0f, h * i / 3f, w, h * i / 3f, gridPaint)
            }
        }

        if (focusX >= 0f && System.currentTimeMillis() - focusShownAt < 900) {
            focusPaint.color = if (focusLocked) Gx.Color.brandGreenBright else Gx.Color.warning
            val s = context.dpF(34f)
            canvas.drawRoundRect(
                focusX - s, focusY - s, focusX + s, focusY + s,
                context.dpF(10f), context.dpF(10f), focusPaint
            )
            // Corner ticks read as "focus" at a glance.
            val t = context.dpF(10f)
            canvas.drawLine(focusX - s, focusY - s + t, focusX - s, focusY - s, focusPaint)
            canvas.drawLine(focusX + s - t, focusY + s, focusX + s, focusY + s, focusPaint)
        }
    }
}
