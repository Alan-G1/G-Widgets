package com.marketwidget.rates

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

internal object SettingsUi {
    fun dp(activity: Activity, n: Int): Int = (n * activity.resources.displayMetrics.density + .5f).toInt()

    fun screen(activity: Activity): LinearLayout {
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(activity.getColor(R.color.widget_bg))
            setOnApplyWindowInsetsListener { v, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left + dp(activity, 22), bars.top + dp(activity, 24),
                    bars.right + dp(activity, 22), bars.bottom + dp(activity, 24))
                insets
            }
        }
        val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(root, FrameLayout.LayoutParams(-1, -2))
        activity.setContentView(scroll)
        scroll.requestApplyInsets()
        return root
    }

    fun label(activity: Activity, value: String, sp: Float, bold: Boolean = false): TextView =
        TextView(activity).apply {
            text = value
            textSize = sp
            typeface = Typeface.create(activity.resources.getFont(R.font.google_sans), if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(activity.getColor(if (bold) R.color.widget_text_primary else R.color.widget_text_secondary))
            setPadding(0, dp(activity, 8), 0, dp(activity, 8))
        }

    fun button(activity: Activity, title: Int, action: () -> Unit): Button =
        Button(activity).apply {
            setText(title)
            isAllCaps = false
            typeface = activity.resources.getFont(R.font.google_sans)
            textSize = 16f
            minHeight = dp(activity, 52)
            setOnClickListener { action() }
        }

    fun category(activity: Activity, title: Int, description: Int, action: () -> Unit): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = activity.getDrawable(R.drawable.bg_instrument_card)
            val pad = dp(activity, 16)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(activity, 12) }
            addView(label(activity, activity.getString(title) + "  ›", 20f, true))
            addView(label(activity, activity.getString(description), 14f))
            isFocusable = true
            setOnClickListener { action() }
        }
}
