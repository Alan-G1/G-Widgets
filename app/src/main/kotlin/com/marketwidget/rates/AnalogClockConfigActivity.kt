package com.marketwidget.rates

import android.app.AlarmManager
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.net.Uri
import android.provider.Settings
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

class AnalogClockConfigActivity : Activity() {
    private lateinit var tapApp: WidgetTapApp

    override fun onSaveInstanceState(outState: Bundle) {
        if (::tapApp.isInitialized) tapApp.keepDraft(outState)
        super.onSaveInstanceState(outState)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    private var refreshDiscs: (() -> Unit)? = null
    private var exactButton: Button? = null
    private val clockChange = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { refreshDiscs?.invoke() }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(clockChange, IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        })
        refreshDiscs?.invoke()
        exactButton?.visibility = if (getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) View.GONE else View.VISIBLE
    }

    override fun onStop() {
        unregisterReceiver(clockChange)
        super.onStop()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val manager = AppWidgetManager.getInstance(this)
        val provider = manager.getAppWidgetInfo(id)?.provider
        val digital = provider?.className == ClockWidgetProvider::class.java.name
        val discs = provider?.className == DiscsWidgetProvider::class.java.name
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID ||
            provider?.packageName != packageName ||
            (!digital && !discs && provider.className != AnalogClockWidgetProvider::class.java.name)) {
            finish()
            return
        }

        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.settings_surface))
        }
        setContentView(shell)
        shell.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        shell.requestApplyInsets()
        shell.addView(SettingsUi.toolbar(this, getString(if (discs) R.string.discs_widget_name
            else if (digital) R.string.clock_widget_name else R.string.analog_clock_name)),
            LinearLayout.LayoutParams(-1, -2))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(8))
        }
        shell.addView(root, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(SettingsUi.label(this, getString(R.string.analog_choose_face), 15f))

        tapApp = WidgetTapApp(this, id, root, state)
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(getColor(R.color.settings_card))
            }
            setPadding(dp(12), dp(16), dp(12), dp(16))
        }
        scroll.addView(list, FrameLayout.LayoutParams(-1, -2))
        // Same RemoteViews and graphics as the home-screen widget, not a screenshot.
        val previewSide = (resources.configuration.screenWidthDp - 64).coerceIn(100, 220)
        // Null represents the existing digital time-and-date style. Preserve the legacy
        // Discs preference for analog instances, but never offer it to new analog widgets.
        val choices = if (discs) listOf(AnalogFace.DISCS)
            else AnalogFace.pickerChoices(digital, digital && AnalogClockViews.face(this, id) == AnalogFace.DISCS)
        fun applyFace(face: AnalogFace?) {
            tapApp.save()
            if (face == null) AnalogClockViews.delete(this, intArrayOf(id))
            else AnalogClockViews.save(this, id, face)
            if (digital) ClockWidgetProvider().render(this, manager, id, manager.getAppWidgetOptions(id))
            else AnalogClockViews.render(this, manager, id, manager.getAppWidgetOptions(id),
                forcedFace = if (discs) AnalogFace.DISCS else null)
            DiscUpdates.schedule(this)
            setResult(RESULT_OK, result)
            finish()
        }
        root.addView(SettingsUi.button(this, R.string.appearance_apply) {
            val current = AnalogClockViews.face(this, id)
            applyFace(if (discs) AnalogFace.DISCS else if (current in choices) current else null)
        })
        choices.forEach { face ->
            val label = face?.label ?: R.string.clock_face_classic
            val previewHeight = if (face == null || face.isPulse)
                (previewSide * .65f).roundToInt() else previewSide
            val previewViews = when (face) {
                null -> android.widget.RemoteViews(packageName, R.layout.widget_clock_preview)
                AnalogFace.PULSE, AnalogFace.PULSE_II -> PulseViews.preview(this, previewSide.toFloat(), previewHeight.toFloat(), equalDigits = face == AnalogFace.PULSE_II)
                else -> AnalogClockViews.views(this, face, previewSide.toFloat())
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(16), 0, dp(16))
                isFocusable = true
                isClickable = true
                contentDescription = getString(label)
                background = RippleDrawable(
                    ColorStateList.valueOf(getColor(R.color.settings_outline)), null,
                    GradientDrawable().apply { setColor(android.graphics.Color.WHITE); cornerRadius = dp(16).toFloat() })
            }
            val host = FrameLayout(this)
            val preview = previewViews.apply(this, host)
            preview.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            host.addView(preview, FrameLayout.LayoutParams(-1, -1))
            if (face == AnalogFace.DISCS) {
                refreshDiscs = { AnalogClockViews.views(this, face, previewSide.toFloat()).reapply(this, preview) }
            }
            row.addView(host, LinearLayout.LayoutParams(dp(previewSide), dp(previewHeight)))
            row.addView(TextView(this).apply {
                typeface = resources.getFont(R.font.google_sans)
                setText(label)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTextColor(getColor(R.color.settings_on_surface))
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setPadding(0, dp(14), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            row.setOnClickListener { applyFace(face) }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (face == AnalogFace.DISCS || (!digital && face == choices.last() && !WidgetTypography.systemHasFont)) {
                val settings = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                if (settings.resolveActivity(packageManager) != null) {
                    exactButton = SettingsUi.button(this,
                        if (WidgetTypography.systemHasFont) R.string.disc_exact_updates else R.string.clock_exact_updates) {
                        startActivity(settings)
                    }.apply {
                        list.addView(this, LinearLayout.LayoutParams(-2, -2).apply {
                            bottomMargin = dp(8)
                        })
                    }
                }
            }
        }
    }
}
