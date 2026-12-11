package com.marketwidget.rates

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.ScrollView
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.view.WindowManager
import java.util.function.Consumer
import android.os.Bundle
import android.view.Window
import android.widget.LinearLayout
import android.widget.Toast

class SearchChoiceActivity : Activity() {
    private var glass = false
    private var glassTone = GlassPalette.Tone.LIGHT
    private var blurRadius = 0
    private var glassSurface: GradientDrawable? = null
    private var blurListener: Consumer<Boolean>? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setFinishOnTouchOutside(true)
        setTitle(R.string.search_where)
        fun dp(value: Int) = SettingsUi.dp(this, value)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val target = id.takeUnless { it == AppWidgetManager.INVALID_APPWIDGET_ID }
        glass = usesGlass(this, target)
        glassTone = WidgetAppearance.glassTone(this)
        blurRadius = dp(GlassBlurSettings.normalize(WidgetAppearance.blur(this, target)) * 4).coerceAtMost(150)
        val ink = if (glass) GlassPalette.primary(this, glassTone) else getColor(R.color.widget_button_text)
        fun glassShape(color: Int, radius: Int, edge: Int) = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(color)
            setStroke(dp(1).coerceAtLeast(1), edge)
        }
        fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
            cornerRadius = dp(radius).toFloat()
            setColor(getColor(color))
        }
        if (glass) {
            // SurfaceFlinger blurs the actual windows behind this rounded window.
            // No screenshot, accessibility capture, wallpaper bitmap or storage access.
            glassSurface = glassShape(surfaceColor(glassTone, false), 28, 0x55FFFFFF)
            window.setBackgroundDrawable(glassSurface)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
            window.setElevation(0f)
        } else window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val options = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        options.addView(SettingsUi.label(this, getString(R.string.search_where), 21f, true).apply {
            setTextColor(if (glass) ink else getColor(R.color.widget_button_bg))
        })
        fun choice(label: String, icon: Int, launch: (Activity) -> Boolean) {
            val row = SettingsUi.label(this, label, 15f).apply {
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(ink)
                background = if (glass) glassShape(
                    if (glassTone == GlassPalette.Tone.LIGHT) 0x20FFFFFF else 0x18000000,
                    16, if (glassTone == GlassPalette.Tone.LIGHT) 0x33FFFFFF else 0x24000000)
                    else rounded(R.color.widget_button_bg, 16)
                val mark = requireNotNull(getDrawable(icon)).mutate()
                mark.setTint(ink)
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
            if (!glass) {
                background = rounded(R.color.widget_bg, 28)
                clipToOutline = true
            }
            addView(options)
        })
        window.setLayout((resources.displayMetrics.widthPixels - dp(56)).coerceIn(1, dp(304)), -2)
    }

    private fun updateBlur(enabled: Boolean) {
        val blurred = enabled && blurRadius > 0
        glassSurface?.setColor(surfaceColor(glassTone, blurred))
        window.setBackgroundBlurRadius(if (blurred) blurRadius else 0)
    }

    override fun onStart() {
        super.onStart()
        if (!glass) return
        val manager = getSystemService(WindowManager::class.java)
        updateBlur(manager.isCrossWindowBlurEnabled)
        val listener = Consumer<Boolean> { updateBlur(it) }
        blurListener = listener
        manager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
    }

    override fun onStop() {
        blurListener?.let {
            getSystemService(WindowManager::class.java).removeCrossWindowBlurEnabledListener(it)
        }
        blurListener = null
        super.onStop()
    }

    companion object {
        internal fun usesGlass(context: Context, id: Int?) =
            WidgetAppearance.style(context, id) == WidgetAppearance.Style.GLASS

        // Keep the tint opposite to the chosen ink, with stronger contrast
        // when the system disables cross-window blur (including zero blur).
        internal fun surfaceColor(tone: GlassPalette.Tone, blurred: Boolean): Int =
            if (tone == GlassPalette.Tone.LIGHT) {
                if (blurred) 0x80202020.toInt() else 0xC4202020.toInt()
            } else {
                if (blurred) 0x80F5F5F5.toInt() else 0xC4F5F5F5.toInt()
            }
    }
}
