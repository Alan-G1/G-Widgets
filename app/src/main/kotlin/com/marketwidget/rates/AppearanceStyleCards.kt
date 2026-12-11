package com.marketwidget.rates

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Two independent, equally sized style cards. Selection is a draft until Apply. */
internal class AppearanceStyleCards(
    private val activity: Activity,
    initial: WidgetAppearance.Style,
    private val onChoice: (WidgetAppearance.Style) -> Unit
) : LinearLayout(activity) {
    private data class Card(val root: LinearLayout, val icon: ImageView, val label: TextView, val check: ImageView)
    private val cards = linkedMapOf<WidgetAppearance.Style, Card>()
    private fun dp(value: Int) = SettingsUi.dp(activity, value)
    internal var selection = initial
        private set

    init {
        orientation = HORIZONTAL
        setBaselineAligned(false)
        for (style in WidgetAppearance.Style.entries) {
            val title = activity.getString(if (style == WidgetAppearance.Style.MATERIAL)
                R.string.glass_style_material else R.string.glass_style_glass)
            val card = LinearLayout(activity).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = dp(92)
                setPadding(dp(8), dp(12), dp(8), dp(12))
                contentDescription = title
                isFocusable = true
                isClickable = true
                accessibilityDelegate = object : View.AccessibilityDelegate() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = android.widget.RadioButton::class.java.name
                        info.isCheckable = true
                        info.isChecked = selection == style
                    }
                }
                setOnClickListener {
                    if (selection != style) {
                        select(style)
                        onChoice(style)
                    }
                }
            }
            val icon = ImageView(activity).apply {
                setImageResource(if (style == WidgetAppearance.Style.MATERIAL)
                    R.drawable.ic_appearance_material else R.drawable.ic_appearance_glass)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            card.addView(icon, LayoutParams(dp(28), dp(28)))
            val labels = LinearLayout(activity).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            // Reserve matching space on both sides so the name never shifts
            // when the checkmark becomes visible.
            labels.addView(View(activity), LayoutParams(dp(16), dp(16)))
            val name = SettingsUi.label(activity, title, 16f, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 0)
            }
            labels.addView(name, LayoutParams(-2, -2))
            val check = ImageView(activity).apply {
                setImageResource(R.drawable.ic_appearance_selected)
            }
            labels.addView(check, LayoutParams(dp(16), dp(16)))
            card.addView(labels, LayoutParams(-1, -2).apply { topMargin = dp(8) })
            addView(card, LayoutParams(0, -1, 1f).apply {
                if (style == WidgetAppearance.Style.MATERIAL) marginEnd = dp(8)
            })
            cards[style] = Card(card, icon, name, check)
        }
        select(initial)
    }

    fun select(style: WidgetAppearance.Style) {
        selection = style
        for ((key, card) in cards) {
            val selected = key == style
            val fill = activity.getColor(if (selected) R.color.settings_primary else R.color.settings_card)
            val ink = activity.getColor(if (selected) R.color.settings_on_primary else R.color.settings_on_surface)
            card.root.background = RippleDrawable(
                ColorStateList.valueOf((ink and 0xffffff) or 0x22000000),
                GradientDrawable().apply {
                    cornerRadius = dp(22).toFloat()
                    setColor(fill)
                }, null)
            card.root.isSelected = selected
            card.icon.imageTintList = ColorStateList.valueOf(ink)
            card.label.setTextColor(ink)
            card.check.imageTintList = ColorStateList.valueOf(ink)
            card.check.visibility = if (selected) View.VISIBLE else View.INVISIBLE
        }
    }
}
