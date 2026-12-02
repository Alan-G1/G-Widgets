package com.marketwidget.rates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val root = requireViewById<View>(R.id.main_root)
        val left = root.paddingLeft
        val top = root.paddingTop
        val right = root.paddingRight
        val bottom = root.paddingBottom
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.statusBars() or
                WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
            view.setPadding(left, top + bars.top, right, bottom + bars.bottom)
            insets
        }
        bindSelection()
        requireViewById<View>(R.id.refresh_now).setOnClickListener {
            RefreshScheduler.manualRefresh(this)
            Toast.makeText(this, R.string.rates_refresh_started, Toast.LENGTH_SHORT).show()
        }

        WidgetPreviews.publish(this)
        WidgetRenderer.updateAll(this)
        val manager = AppWidgetManager.getInstance(this)
        for (provider in listOf(ClockWidgetProvider(), AnalogClockWidgetProvider(), WeatherWidgetProvider(), PulseWidgetProvider())) {
            provider.onUpdate(this, manager, manager.getAppWidgetIds(ComponentName(this, provider.javaClass)))
        }
        if (manager.getAppWidgetIds(ComponentName(this, RatesWidgetProvider::class.java)).isNotEmpty()) {
            RefreshScheduler.schedulePeriodic(this)
        }
    }

    private fun bindSelection() {
        val prefs = RatesStore.prefs(this)
        val controls = RateInstrument.entries.associateWith { instrument ->
            requireViewById<CompoundButton>(instrument.switchId).apply {
                isChecked = prefs.getBoolean(instrument.showKey, true)
            }
        }
        val count = requireViewById<TextView>(R.id.selection_count)
        fun updateCount() {
            count.text = getString(R.string.rates_selection_count, controls.values.count { it.isChecked }, controls.size)
        }
        updateCount()
        controls.forEach { (instrument, control) ->
            control.setOnCheckedChangeListener { button, checked ->
                if (controls.values.none { it.isChecked }) {
                    button.isChecked = true
                    Toast.makeText(this, R.string.rates_require_selection, Toast.LENGTH_SHORT).show()
                } else {
                    prefs.edit().putBoolean(instrument.showKey, checked).apply()
                    updateCount()
                    WidgetRenderer.updateAll(this)
                }
            }
        }
    }
}
