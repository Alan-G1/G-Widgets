package com.marketwidget.rates

import android.app.Activity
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
        val categories = SettingsUi.categoryGroup(this)
        root.addView(categories, android.widget.LinearLayout.LayoutParams(-1, -2))
        categories.addView(SettingsUi.category(this, R.string.appearance_title, R.string.appearance_home_hint,
            R.drawable.ic_category_transparency, R.color.home_icon_appearance) {
            startActivity(Intent(this, AppearanceSettingsActivity::class.java))
        })
        categories.addView(SettingsUi.category(this, R.string.home_rates, R.string.home_rates_hint,
            R.drawable.ic_home_rates_classic, R.color.home_icon_rates_classic) {
            RatesSettingsActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.focus_name, R.string.focus_home_hint,
            R.drawable.ic_home_rates_plus, R.color.home_icon_rates_plus) {
            FocusConfigActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.home_weather, R.string.home_weather_hint,
            R.drawable.weather_partly, R.color.home_icon_weather) {
            startActivity(Intent(this, WeatherSettingsActivity::class.java))
        })
        categories.addView(SettingsUi.category(this, R.string.search_name, R.string.search_settings_hint,
            R.drawable.ic_search_magnifier, R.color.home_icon_search) {
            SearchSettingsActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.about_title, R.string.about_home_summary,
            R.drawable.ic_about_info, R.color.settings_selected) {
            startActivity(Intent(this, AboutActivity::class.java))
        })
        root.addView(SettingsUi.label(this, getString(R.string.widget_collection_hint), 14f))

        WidgetPreviews.publish(this)
        // Keep cold-process recovery, but opening settings repeatedly must
        // not redraw every widget or enqueue the same background work.
        val configuration = android.content.res.Configuration(resources.configuration)
        if (reconciledConfiguration == configuration) return
        WidgetRenderer.updateAll(this)
        val manager = AppWidgetManager.getInstance(this)
        for (provider in listOf(ClockWidgetProvider(), AnalogClockWidgetProvider(), DiscsWidgetProvider(), WeatherWidgetProvider(), SearchClassicProvider(), SearchPlusProvider())) {
            val ids = manager.getAppWidgetIds(ComponentName(this, provider.javaClass))
            if (ids.isNotEmpty()) provider.onUpdate(this, manager, ids)
        }
        if (FocusWidgets.hasAnyRates(this)) {
            RefreshScheduler.schedulePeriodic(this)
        }
        reconciledConfiguration = configuration
    }

    companion object {
        private var reconciledConfiguration: android.content.res.Configuration? = null
    }
}
