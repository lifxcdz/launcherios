package com.example.launcherios

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.View

/** Slider vertikal membulat seperti kecerahan/volume di Control Center iOS. */
class RoundSlider(ctx: Context) : View(ctx) {

    var progress: Float = 0.5f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    var icon: Drawable? = null
    var onChange: ((Float) -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66505056 }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()
    private val clip = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 28f * d
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, r, r, bgPaint)

        canvas.save()
        clip.reset()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.drawRect(0f, h * (1f - progress), w, h, fillPaint)
        canvas.restore()

        icon?.let {
            val s = (26 * d).toInt()
            val left = ((w - s) / 2f).toInt()
            val top = (h - s - 18 * d).toInt()
            it.setTint(Color.parseColor("#6C6C70"))
            it.setBounds(left, top, left + s, top + s)
            it.draw(canvas)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                update(e.y)
            }
            MotionEvent.ACTION_MOVE -> update(e.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                parent?.requestDisallowInterceptTouchEvent(false)
        }
        return true
    }

    private fun update(y: Float) {
        if (height == 0) return
        progress = 1f - y / height
        onChange?.invoke(progress)
    }
}
