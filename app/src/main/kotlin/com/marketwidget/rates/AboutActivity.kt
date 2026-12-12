package com.marketwidget.rates

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast

internal object AboutLinks {
    const val TELEGRAM = "https://t.me/g_design_official"
    const val X = "https://x.com/GDesignOff"
    const val GITHUB = "https://github.com/Alan-G1/G-Widgets"
    const val RELEASES = GITHUB + "/releases"
    // Add the author's verified personal payment URL before showing the button.
    const val DONATE = ""
}

class AboutActivity : Activity() {
    private fun dp(value: Int) = SettingsUi.dp(this, value)
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = SettingsUi.screen(this, getString(R.string.about_title))
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, dp(16))
            addView(ImageView(this@AboutActivity).apply {
                setImageResource(R.mipmap.ic_launcher)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(80), dp(80)))
            addView(SettingsUi.label(this@AboutActivity, getString(R.string.app_name), 28f, true).apply {
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(-1, -2))
            val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
            addView(SettingsUi.label(this@AboutActivity, getString(R.string.about_version, version), 15f).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(4))
            }, LinearLayout.LayoutParams(-1, -2))
            addView(SettingsUi.label(this@AboutActivity, getString(R.string.about_author), 15f).apply {
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
        }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val socials = object : LinearLayout(this) {
            init {
                orientation = HORIZONTAL
                setBaselineAligned(false)
            }

            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                // Both kinds of cards use their natural height at the current
                // width and font scale. Equalize without clipping larger text.
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                if (info.childCount == 0) return
                info.measure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                val target = maxOf(measuredHeight, (0 until info.childCount).maxOf {
                    info.getChildAt(it).measuredHeight
                })
                val height = View.resolveSize(target, heightMeasureSpec)
                if (height != measuredHeight) {
                    super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                }
            }
        }
        socials.addView(social(R.string.about_telegram, R.drawable.ic_about_telegram, AboutLinks.TELEGRAM),
            LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(8) })
        socials.addView(social(R.string.about_x, R.drawable.ic_about_x, AboutLinks.X),
            LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(socials, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        root.addView(info, LinearLayout.LayoutParams(-1, -2))
        SettingsUi.preference(this, info, R.string.about_github, getString(R.string.about_source),
            icon = R.drawable.ic_about_code) { open(AboutLinks.GITHUB) }
        SettingsUi.preference(this, info, R.string.about_releases, getString(R.string.about_releases_summary),
            icon = R.drawable.ic_about_history) { open(AboutLinks.RELEASES) }
        SettingsUi.groupRows(this, info)
        if (AboutLinks.DONATE.isNotBlank()) {
            root.addView(SettingsUi.button(this, R.string.about_donate) { open(AboutLinks.DONATE) },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
    }

    private fun social(label: Int, icon: Int, url: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = dp(68)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            val ink = getColor(R.color.settings_on_surface)
            background = RippleDrawable(ColorStateList.valueOf((ink and 0xffffff) or 0x22000000),
                GradientDrawable().apply {
                    cornerRadius = dp(22).toFloat()
                    setColor(getColor(R.color.settings_card))
                }, null)
            addView(ImageView(this@AboutActivity).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(ink)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(dp(24), dp(24)))
            addView(SettingsUi.label(this@AboutActivity, getString(label), 16f, true).apply {
                setTextColor(ink)
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            contentDescription = getString(label)
            isFocusable = true
            setOnClickListener { open(url) }
        }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, R.string.about_no_browser, Toast.LENGTH_SHORT).show()
        }
    }
}
