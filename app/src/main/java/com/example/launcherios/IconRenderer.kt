package com.example.launcherios

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Menggambar ikon aplikasi menjadi bentuk squircle (superellipse) seperti ikon iOS,
 * apa pun bentuk bawaan ikonnya (bulat, kotak, dll.).
 */
object IconRenderer {

    private val BACKGROUND = Color.parseColor("#F2F2F7")

    /** Superellipse |x|^n + |y|^n = 1; n sekitar 5 mendekati ikon iOS. */
    fun squirclePath(size: Float, n: Double = 5.0): Path {
        val path = Path()
        val r = size / 2f
        val steps = 160
        for (i in 0..steps) {
            val t = 2.0 * PI * i / steps
            val c = cos(t)
            val s = sin(t)
            val x = r + r * (sign(c) * abs(c).pow(2.0 / n)).toFloat()
            val y = r + r * (sign(s) * abs(s).pow(2.0 / n)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return path
    }

    fun render(src: Drawable, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(BACKGROUND)

        if (src is AdaptiveIconDrawable) {
            // Layer adaptive berukuran 108dp, area terlihat 72dp -> skala 1,5x.
            val layer = (sizePx * 1.5f).toInt()
            val off = (sizePx - layer) / 2
            src.background?.let {
                it.setBounds(off, off, off + layer, off + layer)
                it.draw(canvas)
            }
            src.foreground?.let {
                it.setBounds(off, off, off + layer, off + layer)
                it.draw(canvas)
            }
        } else {
            val inset = (sizePx * 0.14f).toInt()
            src.setBounds(inset, inset, sizePx - inset, sizePx - inset)
            src.draw(canvas)
        }

        // Potong di luar squircle dengan tepi halus.
        val outside = squirclePath(sizePx.toFloat()).apply {
            fillType = Path.FillType.INVERSE_WINDING
        }
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawPath(outside, clear)
        return bmp
    }
}
