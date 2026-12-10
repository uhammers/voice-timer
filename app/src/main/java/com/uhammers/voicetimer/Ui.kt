package com.uhammers.voicetimer

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tiny helpers so the screens can be built in code, matching the mockup. */
object Ui {
    val BG = Color.parseColor("#121418")
    val SURFACE = Color.parseColor("#1F232A")
    val LINE = Color.parseColor("#2E333B")
    val TEXT = Color.parseColor("#F3F1EC")
    val MUTED = Color.parseColor("#A9ADB5")
    val ACCENT = Color.parseColor("#FF8A3D")
    val ACCENT_TEXT = Color.parseColor("#FF9A52")

    fun dp(c: Context, v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), c.resources.displayMetrics).toInt()

    fun rounded(color: Int, radius: Float, stroke: Int = 0, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke > 0) setStroke(stroke, strokeColor)
        }

    fun oval(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun text(c: Context, s: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(c).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            textDirection = View.TEXT_DIRECTION_RTL
        }

    fun button(c: Context, label: String, bg: Int, fg: Int, heightDp: Int, sizeSp: Float, stroke: Int = 0, strokeColor: Int = 0): Button =
        Button(c).apply {
            text = label
            isAllCaps = false
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(bg, dp(c, 18).toFloat(), stroke, strokeColor)
            stateListAnimator = null
            minHeight = dp(c, heightDp)
            gravity = Gravity.CENTER
        }

    fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight)
}
