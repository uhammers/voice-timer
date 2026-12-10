package com.uhammers.voicetimer

import android.os.Build
import android.view.View
import android.view.WindowInsets

/** Keeps content clear of the status bar and navigation bar (Android 15 draws edge to edge). */
object Edge {
    fun applyInsets(v: View) {
        val l = v.paddingLeft
        val t = v.paddingTop
        val r = v.paddingRight
        val b = v.paddingBottom
        v.setOnApplyWindowInsetsListener { view, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(l + bars.left, t + bars.top, r + bars.right, b + bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                view.setPadding(
                    l + insets.systemWindowInsetLeft, t + insets.systemWindowInsetTop,
                    r + insets.systemWindowInsetRight, b + insets.systemWindowInsetBottom
                )
            }
            insets
        }
    }
}
