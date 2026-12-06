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
        categories.addView(SettingsUi.category(this, R.string.home_rates, R.string.home_rates_hint,
            R.drawable.ic_home_rates_classic, R.color.home_icon_rates_classic) {
            RatesSettingsActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.focus_name, R.string.focus_home_hint,
            R.drawable.ic_home_rates_plus, R.color.home_icon_rates_plus) {
            FocusConfigActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.home_weather, R.string.home_weather_hint,
            R.drawable.weather_partly, R.color.widget_icon_gram) {
            startActivity(Intent(this, WeatherSettingsActivity::class.java))
        })
        categories.addView(SettingsUi.category(this, R.string.home_clocks, R.string.home_clocks_hint,
            R.drawable.ic_category_clock, R.color.widget_icon_mnt) {
            WeatherChoiceDialog.showInfo(this, R.string.home_clocks, R.string.home_clocks_info)
        })
        categories.addView(SettingsUi.category(this, R.string.search_classic_name, R.string.search_classic_hint,
            R.drawable.ic_search_google, R.color.home_icon_rates_classic) {
            WeatherChoiceDialog.showInfo(this, R.string.search_classic_name, R.string.search_classic_hint)
        })
        categories.addView(SettingsUi.category(this, R.string.search_plus_name, R.string.search_plus_hint,
            R.drawable.ic_search_gemini, R.color.home_icon_rates_plus) {
            SearchSettingsActivity.openFromHome(this)
        })
        categories.addView(SettingsUi.category(this, R.string.appearance_title, R.string.appearance_home_hint,
            R.drawable.ic_category_transparency, R.color.home_icon_appearance) {
            startActivity(Intent(this, AppearanceSettingsActivity::class.java))
        })
        root.addView(SettingsUi.label(this, getString(R.string.widget_collection_hint), 14f))

        WidgetPreviews.publish(this)
        WidgetRenderer.updateAll(this)
        val manager = AppWidgetManager.getInstance(this)
        for (provider in listOf(ClockWidgetProvider(), AnalogClockWidgetProvider(), DiscsWidgetProvider(), WeatherWidgetProvider(), SearchClassicProvider(), SearchPlusProvider())) {
            provider.onUpdate(this, manager, manager.getAppWidgetIds(ComponentName(this, provider.javaClass)))
        }
        if (FocusWidgets.hasAnyRates(this)) {
            RefreshScheduler.schedulePeriodic(this)
        }
    }
}
