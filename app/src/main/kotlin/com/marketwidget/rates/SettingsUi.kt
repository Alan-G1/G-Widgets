package com.marketwidget.rates

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.widget.ImageView
import android.util.TypedValue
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

    fun category(activity: Activity, title: Int, description: Int, icon: Int, accent: Int, action: () -> Unit): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = activity.getDrawable(R.drawable.bg_instrument_card)
            val pad = dp(activity, 14)
            setPaddingRelative(pad, pad, pad, pad)
            minimumHeight = dp(activity, 84)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(activity, 12) }
            val iconView = ImageView(activity).apply {
                setImageResource(icon)
                setColorFilter(activity.getColor(R.color.widget_icon_on))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 15).toFloat()
                    setColor(activity.getColor(accent))
                }
                val inset = dp(activity, 11)
                setPadding(inset, inset, inset, inset)
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(iconView, LinearLayout.LayoutParams(dp(activity, 52), dp(activity, 52)).apply {
                marginEnd = dp(activity, 14)
            })
            val labels = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(activity, activity.getString(title), 20f, true).apply {
                    setPadding(0, 0, 0, dp(activity, 4))
                })
                addView(label(activity, activity.getString(description), 14f).apply {
                    setPadding(0, 0, 0, 0)
                })
            }
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_city_arrow)
                setColorFilter(activity.getColor(R.color.widget_text_secondary))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)).apply {
                marginStart = dp(activity, 8)
            })
            val selectable = TypedValue()
            if (activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, selectable, true))
                foreground = activity.getDrawable(selectable.resourceId)
            isFocusable = true
            contentDescription = activity.getString(title) + ". " + activity.getString(description)
            setOnClickListener { action() }
        }
}
