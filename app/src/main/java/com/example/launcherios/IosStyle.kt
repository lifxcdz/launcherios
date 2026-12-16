package com.example.launcherios

import android.annotation.SuppressLint
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider

/** Helper tampilan ala iOS: sudut membulat (squircle sederhana) dan efek tekan. */
object IosStyle {

    /** Ikon iOS memakai radius sekitar 22,5% dari sisi. */
    private const val CORNER_RATIO = 0.225f

    fun roundIcon(view: View) {
        view.clipToOutline = true
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                val size = minOf(v.width, v.height)
                outline.setRoundRect(0, 0, v.width, v.height, size * CORNER_RATIO)
            }
        }
    }

    /** Mengecilkan view saat ditekan, lalu kembali seperti animasi iOS. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressEffect(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }
}
