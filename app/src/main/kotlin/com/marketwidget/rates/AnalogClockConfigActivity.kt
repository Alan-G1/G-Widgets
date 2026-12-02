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
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID ||
            provider?.packageName != packageName || provider.className != AnalogClockWidgetProvider::class.java.name) {
            finish()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.widget_bg))
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        setContentView(root)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            view.setPadding(dp(16) + bars.left, dp(12) + bars.top, dp(16) + bars.right, dp(12) + bars.bottom)
            insets
        }
        root.requestApplyInsets()
        root.addView(TextView(this).apply {
            typeface = resources.getFont(R.font.google_sans)
            setText(R.string.analog_choose_face)
            setTextColor(getColor(R.color.widget_text_primary))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 25f)
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
            setPadding(0, dp(12), 0, dp(22))
        }, LinearLayout.LayoutParams(-1, -2))

        val scroll = ScrollView(this).apply { isFillViewport = true }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(getColor(R.color.widget_card_surface))
            }
            setPadding(dp(12), dp(16), dp(12), dp(16))
        }
        scroll.addView(list, FrameLayout.LayoutParams(-1, -2))
        // Same RemoteViews and graphics as the home-screen widget, not a screenshot.
        val previewSide = (resources.configuration.screenWidthDp - 64).coerceIn(100, 220)
        AnalogFace.entries.forEach { face ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, dp(16), 0, dp(16))
                isFocusable = true
                isClickable = true
                contentDescription = getString(face.label)
                background = RippleDrawable(
                    ColorStateList.valueOf(getColor(R.color.widget_divider)), null,
                    GradientDrawable().apply { setColor(android.graphics.Color.WHITE); cornerRadius = dp(16).toFloat() })
            }
            val host = FrameLayout(this)
            val preview = AnalogClockViews.views(this, face, previewSide.toFloat()).apply(this, host)
            preview.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            host.addView(preview, FrameLayout.LayoutParams(-1, -1))
            if (face == AnalogFace.DISCS) {
                refreshDiscs = { AnalogClockViews.views(this, face, previewSide.toFloat()).reapply(this, preview) }
            }
            row.addView(host, LinearLayout.LayoutParams(dp(previewSide), dp(previewSide)))
            row.addView(TextView(this).apply {
                typeface = resources.getFont(R.font.google_sans)
                setText(face.label)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTextColor(getColor(R.color.widget_text_primary))
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setPadding(0, dp(14), 0, 0)
            }, LinearLayout.LayoutParams(-1, -2))
            row.setOnClickListener {
                AnalogClockViews.save(this, id, face)
                AnalogClockViews.render(this, manager, id, manager.getAppWidgetOptions(id))
                DiscUpdates.schedule(this)
                setResult(RESULT_OK, result)
                finish()
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
            if (face == AnalogFace.DISCS) {
                val settings = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                if (settings.resolveActivity(packageManager) != null) {
                    exactButton = Button(this).apply {
                        setText(if (WidgetTypography.systemHasFont) R.string.disc_exact_updates else R.string.clock_exact_updates)
                        setAllCaps(false)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.create(resources.getFont(R.font.google_sans), 500, false)
                        val labelColor = getColor(R.color.widget_button_text)
                        setTextColor(labelColor)
                        minHeight = dp(48)
                        stateListAnimator = null
                        backgroundTintList = null
                        val fill = GradientDrawable().apply {
                            cornerRadius = dp(100).toFloat()
                            setColor(getColor(R.color.widget_button_bg))
                        }
                        val ripple = Color.argb(31, Color.red(labelColor), Color.green(labelColor), Color.blue(labelColor))
                        background = RippleDrawable(ColorStateList.valueOf(ripple), fill, null)
                        setPadding(dp(20), dp(10), dp(20), dp(10))
                        setOnClickListener { startActivity(settings) }
                        list.addView(this, LinearLayout.LayoutParams(-2, -2).apply {
                            bottomMargin = dp(8)
                        })
                    }
                }
            }
        }
    }
}
