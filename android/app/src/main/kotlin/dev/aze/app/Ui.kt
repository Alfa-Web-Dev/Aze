package dev.aze.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.View
import android.view.WindowInsets
import android.widget.ImageButton
import android.widget.TextView

/** Small helpers so both screens share one look. */
fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.color(id: Int): Int = resources.getColor(id, theme)

fun Context.rounded(colorId: Int, radius: Int): GradientDrawable =
    GradientDrawable().apply {
        setColor(color(colorId))
        cornerRadius = dp(radius).toFloat()
    }

fun Context.label(content: String, size: Float = 16f, colorId: Int = R.color.text): TextView =
    TextView(this).apply {
        text = content
        textSize = size
        setTextColor(color(colorId))
    }

fun Context.iconButton(icon: Int, description: String, tintId: Int = R.color.text, onClick: () -> Unit): ImageButton =
    ImageButton(this).apply {
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(color(tintId))
        contentDescription = description
        val ripple = TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, ripple, true)
        setBackgroundResource(ripple.resourceId)
        setOnClickListener { onClick() }
    }

/** Keeps content clear of the status bar, navigation bar and keyboard. */
fun View.padForSystemBars() {
    setOnApplyWindowInsetsListener { view, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}
