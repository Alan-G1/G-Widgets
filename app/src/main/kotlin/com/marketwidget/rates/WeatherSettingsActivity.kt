package com.marketwidget.rates

import android.app.Activity
import android.os.Bundle

class WeatherSettingsActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.home_weather), 30f, true))
        WeatherSourcePicker(this, root, WeatherSourceSettings.default(this), false) { source ->
            WeatherSourceSettings.saveDefault(this, source ?: WeatherSource.BEST_MATCH)
        }
        SettingsUi.divider(this, root)
        SettingsUi.preference(this, root, R.string.weather_update_title, getString(R.string.weather_update_summary)) {
            WeatherWidgets.manualRefresh(this)
            android.widget.Toast.makeText(this, R.string.weather_refresh_requested, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
