package com.example.launcherios

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator

/** Efek sentuhan ala iOS. */
object IosStyle {

    /** Mengecil saat ditekan, lalu kembali dengan lembut. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressEffect(view: View, pressedScale: Float = 0.9f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().scaleX(pressedScale).scaleY(pressedScale)
                        .setDuration(100).setInterpolator(DecelerateInterpolator()).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(200).setInterpolator(DecelerateInterpolator()).start()
            }
            false
        }
    }
}
