package com.marketwidget.rates

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
        SettingsUi.preference(this, root, R.string.weather_update_title, getString(R.string.weather_update_summary))
        SettingsUi.divider(this, root)
        SettingsUi.preference(this, root, R.string.weather_data_source_title, getString(R.string.weather_attribution)) {
            open("https://open-meteo.com/")
        }
        SettingsUi.preference(this, root, R.string.weather_data_license_title, "CC BY 4.0") {
            open("https://creativecommons.org/licenses/by/4.0/")
        }
        SettingsUi.preference(this, root, R.string.weather_met_terms, "MET Norway") {
            open("https://docs.api.met.no/doc/TermsOfService")
        }
    }

    private fun open(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (_: android.content.ActivityNotFoundException) {}
    }
}
