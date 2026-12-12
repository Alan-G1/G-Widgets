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

    fun screen(activity: Activity, title: String? = null): LinearLayout {
        val scroll = ScrollView(activity).apply {
            isFillViewport = true
            clipToPadding = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(activity.getColor(R.color.settings_surface))

        }
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            // Design spacing belongs to the scrolling content, not the fixed viewport.
            setPadding(dp(activity, 22), dp(activity, if (title == null) 24 else 8), dp(activity, 22), dp(activity, 8))
            isFocusableInTouchMode = true
        }
        scroll.addView(root, FrameLayout.LayoutParams(-1, -2))
        if (title == null) {
            activity.setContentView(scroll)
            applyInsets(scroll)
        } else installScreen(activity, scroll, title)
        return root
    }

    private fun applyInsets(view: View, includeIme: Boolean = false) {
        view.setOnApplyWindowInsetsListener { v, insets ->
            val types = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or
                (if (includeIme) WindowInsets.Type.ime() else 0)
            val bars = insets.getInsets(types)
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        view.requestApplyInsets()
    }

    /** Fixed toolbar outside the scroll viewport; shared by XML and programmatic settings. */
    fun installScreen(activity: Activity, scroll: ScrollView, title: String, includeIme: Boolean = false) {
        val shell = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(activity.getColor(R.color.settings_surface))
        }
        shell.addView(toolbar(activity, title), LinearLayout.LayoutParams(-1, -2))
        shell.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        activity.setContentView(shell)
        applyInsets(shell, includeIme)
    }

    /** Bottom action outside the scrolling content and inside the system insets. */
    fun pinAction(activity: Activity, content: LinearLayout, action: View) {
        val scroll = content.parent as ScrollView
        val shell = scroll.parent as LinearLayout
        val footer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(activity.getColor(R.color.settings_surface))
            setPadding(dp(activity, 22), dp(activity, 4), dp(activity, 22), dp(activity, 8))
            addView(action, LinearLayout.LayoutParams(-1, -2))
        }
        shell.addView(footer, LinearLayout.LayoutParams(-1, -2))
    }

    fun toolbar(activity: Activity, title: String): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(activity, 64)
        setPaddingRelative(dp(activity, 16), dp(activity, 8), dp(activity, 16), dp(activity, 8))
        addView(back(activity), LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)))
        addView(label(activity, title, 23f).apply {
            setTextColor(activity.getColor(R.color.settings_on_surface))
            isAccessibilityHeading = true
            setPadding(0, 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(activity, 12) })
    }

    /** Connected Material cards: rounded outer corners, small inner corners. */
    fun groupedBackground(activity: Activity, index: Int, count: Int): GradientDrawable {
        val top = dp(activity, if (index == 0) 22 else 5).toFloat()
        val bottom = dp(activity, if (index == count - 1) 22 else 5).toFloat()
        return GradientDrawable().apply {
            setColor(activity.getColor(R.color.settings_card))
            cornerRadii = floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom)
        }
    }

    fun groupRows(activity: Activity, group: LinearLayout) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            child.background = groupedBackground(activity, i, group.childCount)
            (child.layoutParams as LinearLayout.LayoutParams).apply {
                bottomMargin = if (i == group.childCount - 1) 0 else dp(activity, 3)
                child.layoutParams = this
            }
        }
    }

    fun label(activity: Activity, value: String, sp: Float, bold: Boolean = false): TextView =
        TextView(activity).apply {
            text = value
            textSize = sp
            includeFontPadding = false
            typeface = Typeface.create(activity.resources.getFont(R.font.google_sans), if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(activity.getColor(if (bold) R.color.settings_on_surface else R.color.settings_on_surface_variant))
            setPadding(0, dp(activity, 8), 0, dp(activity, 8))
        }

    fun button(activity: Activity, title: Int, action: () -> Unit): Button =
        Button(activity, null, 0, R.style.ExpressiveFilledButton).apply {
            setText(title)
            setOnClickListener { action() }
        }

    /** Compact settings row, with the current value below its title. */
    fun preference(activity: Activity, root: LinearLayout, title: Int, value: String,
                   summarySp: Float = 15f, icon: Int? = null, action: (() -> Unit)? = null): TextView {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(activity, 68)
            setPaddingRelative(dp(activity, 16), dp(activity, 10), dp(activity, 16), dp(activity, 10))
            background = activity.getDrawable(R.drawable.bg_settings_card)
            clipToOutline = true
        }
        if (icon != null) {
            row.addView(ImageView(activity).apply {
                setImageResource(icon)
                setColorFilter(activity.getColor(R.color.settings_on_surface))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background = GradientDrawable().apply {
                    cornerRadius = dp(activity, 12).toFloat()
                    setColor(activity.getColor(R.color.settings_selected))
                }
                val pad = dp(activity, 10)
                setPadding(pad, pad, pad, pad)
            }, LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)).apply { marginEnd = dp(activity, 12) })
        }
        val labels = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(label(activity, activity.getString(title), 17f, true).apply {
            setPadding(0, 0, 0, dp(activity, 4))
        })
        val summary = label(activity, value, summarySp).apply { setPadding(0, 0, 0, 0) }
        labels.addView(summary)
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        if (action != null) {
            row.addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_city_arrow)
                setColorFilter(activity.getColor(R.color.settings_on_surface_variant))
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
        root.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(activity, 4)
        })
        return summary
    }

    fun back(activity: Activity): View = android.widget.ImageButton(activity).apply {
        setImageResource(R.drawable.ic_settings_back)
        setColorFilter(activity.getColor(R.color.settings_on_surface))
        contentDescription = activity.getString(R.string.weather_back)
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(activity.getColor(R.color.settings_card))
        }
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(activity.getColor(R.color.settings_outline)), circle, null)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val inset = dp(activity, 12)
        setPadding(inset, inset, inset, inset)
        layoutParams = LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48))
        setOnClickListener { activity.finish() }
    }

    fun divider(activity: Activity, root: LinearLayout) {
        root.addView(View(activity).apply { setBackgroundColor(activity.getColor(R.color.settings_outline)) },
            LinearLayout.LayoutParams(-1, dp(activity, 1)).apply {
                topMargin = dp(activity, 8)
                bottomMargin = dp(activity, 8)
            })
    }

    /** Size every card to the tallest measured card at the current width and font scale. */
    fun categoryGroup(activity: Activity): LinearLayout = object : LinearLayout(activity) {
        init {
            orientation = VERTICAL
            val inset = dp(activity, 8)
            setPaddingRelative(inset, 0, inset, 0)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val children = (0 until childCount).map { getChildAt(it) }
                .filter { it.visibility != View.GONE }
            val params = children.map { it.layoutParams as LinearLayout.LayoutParams }
            // Natural first pass, followed by equal heights. Always remeasure when the
            // available width, language or system font scale changes.
            params.forEach { it.height = -2 }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val tallest = children.maxOfOrNull { it.measuredHeight } ?: return
            params.forEach { it.height = tallest }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    fun category(activity: Activity, title: Int, description: Int, icon: Int, accent: Int, action: () -> Unit): View =
        LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = activity.getDrawable(R.drawable.bg_settings_card)
            clipToOutline = true
            val pad = dp(activity, 12)
            setPaddingRelative(pad, dp(activity, 10), pad, dp(activity, 10))
            minimumHeight = dp(activity, 76)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(activity, 12) }
            val iconView = ImageView(activity).apply {
                setImageResource(icon)
                setColorFilter(activity.getColor(R.color.settings_on_surface))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(activity, 15).toFloat()
                    // Five distinct subdued hue seeds, harmonized lightly with Monet.
                    setColor(androidx.core.graphics.ColorUtils.blendARGB(
                        activity.getColor(accent), activity.getColor(R.color.settings_card), .20f))
                }
                val inset = dp(activity, 11)
                setPadding(inset, inset, inset, inset)
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(iconView, LinearLayout.LayoutParams(dp(activity, 46), dp(activity, 46)).apply {
                marginEnd = dp(activity, 12)
            })
            val labels = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(label(activity, activity.getString(title), 18f, true).apply {
                    setPadding(0, 0, 0, dp(activity, 4))
                })
                addView(label(activity, activity.getString(description), 14f).apply {
                    setPadding(0, 0, 0, 0)
                })
            }
            addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.ic_city_arrow)
                setColorFilter(activity.getColor(R.color.settings_on_surface_variant))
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
