package com.reis.neon

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import java.util.Locale

object Neon {
    const val BG_TOP = 0xFF07070F.toInt()
    const val BG_BOTTOM = 0xFF160424.toInt()
    const val CARD = 0xCC0E0E1A.toInt()
    val TR: Locale = Locale("tr", "TR")
    val ACCENTS = intArrayOf(
        0xFF00E5FF.toInt(), 0xFFFF2BD6.toInt(), 0xFF39FF14.toInt(),
        0xFFFF9100.toInt(), 0xFFB388FF.toInt(), 0xFFFF1744.toInt()
    )

    fun dp(c: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics).toInt()

    fun dp(c: Context, v: Int): Int = dp(c, v.toFloat())

    fun background() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(BG_TOP, BG_BOTTOM))

    fun card(c: Context, accent: Int, radiusDp: Int = 18, strokeAlpha: Int = 160, fill: Int = CARD) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(c, radiusDp).toFloat()
            setColor(fill)
            setStroke(dp(c, 1.5f), withAlpha(accent, strokeAlpha))
        }

    fun withAlpha(color: Int, alpha: Int) = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    fun glow(tv: TextView, accent: Int, radius: Float = 18f) = tv.setShadowLayer(radius, 0f, 0f, accent)

    fun checkedTint(accent: Int) = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
        intArrayOf(accent, 0xFF666677.toInt())
    )
}
