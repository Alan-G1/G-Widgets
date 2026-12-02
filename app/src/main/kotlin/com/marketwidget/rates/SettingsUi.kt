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

    /** Compact settings row, with the current value below its title. */
    fun preference(activity: Activity, root: LinearLayout, title: Int, value: String,
                   action: (() -> Unit)? = null): TextView {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(activity, 76)
            setPaddingRelative(0, dp(activity, 12), 0, dp(activity, 12))
        }
        val labels = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(label(activity, activity.getString(title), 17f, true).apply {
            setPadding(0, 0, 0, dp(activity, 4))
        })
        val summary = label(activity, value, 15f).apply { setPadding(0, 0, 0, 0) }
        labels.addView(summary)
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        if (action != null) {
            row.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_city_arrow)
                setColorFilter(activity.getColor(R.color.widget_text_secondary))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(activity, 24), dp(activity, 24)).apply {
                marginStart = dp(activity, 12)
            })
            val selectable = TypedValue()
            if (activity.theme.resolveAttribute(android.R.attr.selectableItemBackground, selectable, true))
                row.foreground = activity.getDrawable(selectable.resourceId)
            row.isFocusable = true
            row.setOnClickListener { action() }
        }
        root.addView(row, LinearLayout.LayoutParams(-1, -2))
        return summary
    }

    fun back(activity: Activity): View = android.widget.ImageButton(activity).apply {
        setImageResource(R.drawable.ic_settings_back)
        setColorFilter(activity.getColor(R.color.widget_text_primary))
        contentDescription = activity.getString(R.string.weather_back)
        val selectable = TypedValue()
        if (activity.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, selectable, true))
            background = activity.getDrawable(selectable.resourceId)
        layoutParams = LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48))
        setOnClickListener { activity.finish() }
    }

    fun divider(activity: Activity, root: LinearLayout) {
        root.addView(View(activity).apply { setBackgroundColor(activity.getColor(R.color.widget_divider)) },
            LinearLayout.LayoutParams(-1, dp(activity, 1)).apply {
                topMargin = dp(activity, 8)
                bottomMargin = dp(activity, 8)
            })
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
