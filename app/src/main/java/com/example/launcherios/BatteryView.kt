package com.example.launcherios

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/** Ikon baterai ala iOS: isi putih, angka persen di dalam, hijau saat mengisi, merah saat rendah. */
class BatteryView @JvmOverloads constructor(
    ctx: Context,
    attrs: AttributeSet? = null
) : View(ctx, attrs) {

    var level: Int = 100
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }

    var charging: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textSize = 9.5f * d
    }
    private val clip = Path()
    private val bodyRect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension((27 * d).toInt(), (13 * d).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val bodyW = width - 3f * d
        val r = 4f * d
        bodyRect.set(0f, 0f, bodyW, h)

        // Latar badan baterai
        paint.color = Color.argb(90, 255, 255, 255)
        canvas.drawRoundRect(bodyRect, r, r, paint)

        // Isi
        val whiteFill = !charging && level > 20
        val fillColor = when {
            charging -> Color.parseColor("#30D158")
            level <= 20 -> Color.parseColor("#FF3B30")
            else -> Color.WHITE
        }
        canvas.save()
        clip.reset()
        clip.addRoundRect(bodyRect, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        paint.color = fillColor
        canvas.drawRect(0f, 0f, bodyW * level / 100f, h, paint)
        canvas.restore()

        // Kepala baterai
        paint.color = Color.argb(110, 255, 255, 255)
        canvas.drawRoundRect(
            bodyW + 1.2f * d, h * 0.32f, width.toFloat(), h * 0.68f,
            1f * d, 1f * d, paint
        )

        // Angka persen
        textPaint.color = if (whiteFill) Color.BLACK else Color.WHITE
        val fm = textPaint.fontMetrics
        val y = h / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(level.toString(), bodyW / 2f, y, textPaint)
    }
}
