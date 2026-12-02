package com.marketwidget.rates

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast

class RatesSettingsActivity : Activity() {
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
            view.setPadding(left + bars.left, top + bars.top, right + bars.right, bottom + bars.bottom)
            insets
        }
        root.requestApplyInsets()
        requireViewById<View>(R.id.rates_back).setOnClickListener { finish() }
        bindSelection()
        requireViewById<View>(R.id.refresh_now).setOnClickListener {
            RefreshScheduler.manualRefresh(this)
            Toast.makeText(this, R.string.rates_refresh_started, Toast.LENGTH_SHORT).show()
        }


    }

    private fun bindSelection() {
        val prefs = RatesStore.prefs(this)
        val controls = RateInstrument.entries.associateWith { instrument ->
            requireViewById<CompoundButton>(instrument.switchId).apply {
                isChecked = prefs.getBoolean(instrument.showKey, instrument.defaultVisible)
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
