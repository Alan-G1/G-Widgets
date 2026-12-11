package com.marketwidget.rates

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView

/** Single choice with app typography and dynamic colors, including disabled options. */
internal object WeatherChoiceDialog {
    data class Option(val label: String, val detail: String? = null, val enabled: Boolean = true,
        val preview: android.widget.RemoteViews? = null, val previewWidth: Int = 140, val previewHeight: Int = 100,
        val icon: Int? = null, val tintIcon: Boolean = true)

    fun showInfo(activity: Activity, title: Int, message: Int) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SettingsUi.dp(activity, 24)
            setPadding(pad, pad, pad, pad)
            accessibilityPaneTitle = activity.getString(title)
            background = GradientDrawable().apply {
                cornerRadius = SettingsUi.dp(activity, 28).toFloat()
                setColor(activity.getColor(R.color.settings_card))
            }
        }
        root.addView(SettingsUi.label(activity, activity.getString(title), 22f, true))
        root.addView(SettingsUi.label(activity, activity.getString(message), 16f))
        root.addView(SettingsUi.button(activity, android.R.string.ok) { dialog.dismiss() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = SettingsUi.dp(activity, 12) })
        showDialog(activity, dialog, root)
    }

    internal fun showDialog(activity: Activity, dialog: Dialog, root: LinearLayout) {
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            val available = activity.resources.displayMetrics.widthPixels - SettingsUi.dp(activity, 40)
            setLayout(available.coerceAtMost(SettingsUi.dp(activity, 440)).coerceAtLeast(1), -2)
        }
    }

    fun show(activity: Activity, title: Int, options: List<Option>, selected: Int, onSelect: (Int) -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = SettingsUi.dp(activity, 22)
            setPadding(pad, pad, pad, pad)
            accessibilityPaneTitle = activity.getString(title)
            background = GradientDrawable().apply {
                cornerRadius = SettingsUi.dp(activity, 28).toFloat()
                setColor(activity.getColor(R.color.settings_card))
            }
        }
        root.addView(SettingsUi.label(activity, activity.getString(title), 22f, true).apply {
            setPadding(0, 0, 0, SettingsUi.dp(activity, 12))
        })
        val scroll = ScrollView(activity).apply { isVerticalScrollBarEnabled = false }
        val choices = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        options.forEachIndexed { index, option ->
            val radio = RadioButton(activity).apply {
                text = option.label
                textSize = 17f
                typeface = activity.resources.getFont(R.font.google_sans)
                setTextColor(activity.getColor(if (option.enabled) R.color.settings_on_surface else R.color.settings_on_surface_variant))
                buttonTintList = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(activity.getColor(R.color.settings_primary), activity.getColor(R.color.settings_on_surface_variant)))
                isChecked = index == selected
                isEnabled = option.enabled
                if (index == selected) {
                    background = GradientDrawable().apply {
                        cornerRadius = SettingsUi.dp(activity, 20).toFloat()
                        setColor(activity.getColor(R.color.settings_selected))
                    }
                }
                minimumHeight = SettingsUi.dp(activity, 56)
                compoundDrawablePadding = SettingsUi.dp(activity, 12)
                option.icon?.let { res ->
                    val mark = requireNotNull(activity.getDrawable(res)).mutate()
                    val side = SettingsUi.dp(activity, 24)
                    mark.setBounds(0, 0, side, side)
                    if (option.tintIcon) mark.setTint(activity.getColor(if (option.enabled) R.color.settings_on_surface else R.color.settings_on_surface_variant))
                    setCompoundDrawablesRelative(null, null, mark, null)
                }
                setPaddingRelative(SettingsUi.dp(activity, 12), SettingsUi.dp(activity, 8),
                    SettingsUi.dp(activity, 12), SettingsUi.dp(activity, 8))
                setOnClickListener {
                    if (option.enabled) {
                        dialog.dismiss()
                        onSelect(index)
                    }
                }
            }
            choices.addView(radio, LinearLayout.LayoutParams(-1, -2))
            option.preview?.let { views ->
                val host = FrameLayout(activity).apply {
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    addView(views.apply(activity, this), FrameLayout.LayoutParams(-1, -1))
                    if (option.enabled) setOnClickListener {
                        dialog.dismiss()
                        onSelect(index)
                    }
                }
                choices.addView(host, LinearLayout.LayoutParams(
                    SettingsUi.dp(activity, option.previewWidth), SettingsUi.dp(activity, option.previewHeight)).apply {
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    bottomMargin = SettingsUi.dp(activity, 12)
                })
            }
            option.detail?.let { detail ->
                choices.addView(SettingsUi.label(activity, detail, 13f).apply {
                    setPaddingRelative(SettingsUi.dp(activity, 32), 0, 0, SettingsUi.dp(activity, 8))
                })
            }
        }
        scroll.addView(choices, FrameLayout.LayoutParams(-1, -2))
        root.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        showDialog(activity, dialog, root)
    }
}
