package com.marketwidget.rates

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.label(this, getString(R.string.app_name), 32f, true))
        root.addView(SettingsUi.label(this, getString(R.string.home_settings_hint), 16f))
        root.addView(SettingsUi.category(this, R.string.home_rates, R.string.home_rates_hint) {
            startActivity(Intent(this, RatesSettingsActivity::class.java))
        })
        root.addView(SettingsUi.category(this, R.string.home_weather, R.string.home_weather_hint) {
            startActivity(Intent(this, WeatherSettingsActivity::class.java))
        })
        root.addView(SettingsUi.category(this, R.string.home_clocks, R.string.home_clocks_hint) {
            AlertDialog.Builder(this).setTitle(R.string.home_clocks)
                .setMessage(R.string.home_clocks_info).setPositiveButton(android.R.string.ok, null).show()
        })
        root.addView(SettingsUi.label(this, getString(R.string.widget_collection_hint), 14f))

        WidgetPreviews.publish(this)
        WidgetRenderer.updateAll(this)
        val manager = AppWidgetManager.getInstance(this)
        for (provider in listOf(ClockWidgetProvider(), AnalogClockWidgetProvider(), WeatherWidgetProvider())) {
            provider.onUpdate(this, manager, manager.getAppWidgetIds(ComponentName(this, provider.javaClass)))
        }
        if (manager.getAppWidgetIds(ComponentName(this, RatesWidgetProvider::class.java)).isNotEmpty()) {
            RefreshScheduler.schedulePeriodic(this)
        }
    }
}
