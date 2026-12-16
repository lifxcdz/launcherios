package com.example.launcherios

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/** Empat batang sinyal ala iOS. */
class SignalView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : View(ctx, attrs) {

    var bars: Int = 4
        set(value) {
            field = value.coerceIn(0, 4)
            invalidate()
        }

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((18 * d).toInt(), (12 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val barW = 3f * d
        val gap = 1.5f * d
        for (i in 0 until 4) {
            val barH = (4f + i * 2.67f) * d
            val left = i * (barW + gap)
            paint.alpha = if (i < bars) 255 else 90
            canvas.drawRoundRect(
                left, height - barH, left + barW, height.toFloat(),
                1f * d, 1f * d, paint
            )
        }
    }
}
