package com.marketwidget.rates

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ScrollView
import android.app.Activity
import android.os.Bundle
import android.view.Window
import android.widget.LinearLayout
import android.widget.Toast

class SearchChoiceActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setFinishOnTouchOutside(true)
        setTitle(R.string.search_where)
        fun dp(value: Int) = SettingsUi.dp(this, value)
        fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(getColor(color))
        }
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val options = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        options.addView(SettingsUi.label(this, getString(R.string.search_where), 21f, true).apply {
            setTextColor(getColor(R.color.widget_button_bg))
        })
        fun choice(label: String, icon: Int, launch: (Activity) -> Boolean) {
            val row = SettingsUi.label(this, label, 15f).apply {
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(getColor(R.color.widget_button_text))
                background = rounded(R.color.widget_button_bg, 16)
                val mark = requireNotNull(getDrawable(icon)).mutate()
                mark.setTint(getColor(R.color.widget_button_text))
                mark.setBounds(0, 0, dp(21), dp(21))
                setCompoundDrawablesRelative(mark, null, null, null)
                compoundDrawablePadding = dp(12)
                setPaddingRelative(dp(18), 0, dp(16), 0)
                isFocusable = true
                setOnClickListener {
                    if (!launch(this@SearchChoiceActivity)) Toast.makeText(this@SearchChoiceActivity,
                        R.string.widget_action_unavailable, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            options.addView(row, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(4) })
        }
        choice(getString(R.string.search_google), R.drawable.ic_search_google, SearchActions::search)
        choice(getString(R.string.search_browser), R.drawable.ic_choice_browser, SearchActions::browser)
        choice("YouTube", R.drawable.ic_choice_youtube, SearchActions::youtube)
        setContentView(ScrollView(this).apply {
            background = rounded(R.color.widget_bg, 28)
            clipToOutline = true
            addView(options)
        })
        window.setLayout((resources.displayMetrics.widthPixels - dp(56)).coerceIn(1, dp(304)), -2)
    }
}
