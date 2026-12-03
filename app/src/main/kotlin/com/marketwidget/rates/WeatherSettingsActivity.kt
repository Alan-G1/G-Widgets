package com.marketwidget.rates

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

class WeatherSettingsActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.home_weather), 30f, true))
        WeatherSourcePicker(this, root, WeatherSourceSettings.default(this), false) { source ->
            WeatherSourceSettings.saveDefault(this, source ?: WeatherSource.BEST_MATCH)
        }
        lateinit var summary: TextView
        summary = SettingsUi.preference(this, root, R.string.weather_temperature_title,
            getString(WeatherSourceSettings.temperature(this).labelId)) {
            val units = WeatherTemperature.entries
            WeatherChoiceDialog.show(this, R.string.weather_temperature_title,
                units.map { WeatherChoiceDialog.Option(getString(it.labelId)) },
                units.indexOf(WeatherSourceSettings.temperature(this))) { chosen ->
                val unit = units[chosen]
                WeatherSourceSettings.saveTemperature(this, unit)
                summary.setText(unit.labelId)
            }
        }
        SettingsUi.divider(this, root)
        SettingsUi.preference(this, root, R.string.weather_update_title, getString(R.string.weather_update_summary)) {
            WeatherWidgets.refresh(this)
            android.widget.Toast.makeText(this, R.string.weather_refresh_requested, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
}
