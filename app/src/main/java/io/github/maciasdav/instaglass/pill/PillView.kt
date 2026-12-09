package io.github.maciasdav.instaglass.pill

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

/**
 * The pill: a rounded fill. It lives in the bar's overlay, so it's drawn
 * over the tabs and inherits any transformation of the bar (press, shrink)
 * without having to copy it. Its view properties move and scale it, and
 * [PillMotion] animates them on the RenderThread.
 */
@SuppressLint("ViewConstructor")
internal class PillView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var color: Int = 0
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || color ushr 24 == 0) return
        val r = minOf(w, h) / 2f
        paint.color = color
        canvas.drawRoundRect(0f, 0f, w, h, r, r, paint)
    }
}
