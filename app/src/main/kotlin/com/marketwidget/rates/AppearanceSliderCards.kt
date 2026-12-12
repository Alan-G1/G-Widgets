package com.marketwidget.rates

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout

/** Full-width Glass controls, always stacked regardless of width or font scale. */
internal class AppearanceSliderCards(
    private val activity: Activity,
    includeTint: Boolean
) : LinearLayout(activity) {
    private fun dp(value: Int) = SettingsUi.dp(activity, value)
    val blurCard = card()
    val tintCard = if (includeTint) card() else null

    init {
        orientation = VERTICAL
        addView(blurCard, LayoutParams(-1, -2))
        tintCard?.let {
            addView(it, LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }
    }

    private fun card() = LinearLayout(activity).apply {
        orientation = VERTICAL
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            setColor(activity.getColor(R.color.settings_card))
        }
        setPadding(dp(12), dp(4), dp(12), dp(4))
    }
}
