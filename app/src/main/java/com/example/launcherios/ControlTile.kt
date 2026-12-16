package com.example.launcherios

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import androidx.core.content.ContextCompat

/** Tombol Control Center: lingkaran atau kotak membulat dengan ikon dan label opsional. */
class ControlTile(ctx: Context) : View(ctx) {

    enum class Shape { CIRCLE, ROUND }

    var shape: Shape = Shape.ROUND
    var icon: Drawable? = null
    var label: String? = null
    var activeColor: Int = Color.WHITE
    var activeIconColor: Int = Color.parseColor("#1C1C1E")
    var onClick: (() -> Unit)? = null

    var active: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val d = resources.displayMetrics.density
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = 15f * d
    }

    init {
        isClickable = true
        setOnClickListener { onClick?.invoke() }
        IosStyle.pressEffect(this, 0.94f)
    }

    fun setIconRes(res: Int) {
        icon = ContextCompat.getDrawable(context, res)?.mutate()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        bgPaint.color = if (active) activeColor else INACTIVE

        if (shape == Shape.CIRCLE) {
            canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) / 2f, bgPaint)
        } else {
            val r = 28f * d
            canvas.drawRoundRect(0f, 0f, w, h, r, r, bgPaint)
        }

        val fg = if (active) activeIconColor else Color.WHITE
        val ic = icon
        val lb = label
        val s = ((if (shape == Shape.CIRCLE) 22 else 28) * d)

        if (ic != null) {
            val left = if (lb == null) (w - s) / 2f else 20f * d
            val top = (h - s) / 2f
            ic.setTint(fg)
            ic.setBounds(left.toInt(), top.toInt(), (left + s).toInt(), (top + s).toInt())
            ic.draw(canvas)
        }

        if (lb != null) {
            textPaint.color = fg
            val fm = textPaint.fontMetrics
            val y = h / 2f - (fm.ascent + fm.descent) / 2f
            if (ic == null) {
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(lb, w / 2f, y, textPaint)
            } else {
                textPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(lb, 20f * d + s + 10f * d, y, textPaint)
            }
        }
    }

    companion object {
        const val INACTIVE = 0x66505056
    }
}
