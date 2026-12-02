package com.marketwidget.rates

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

class WeatherSettingsActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.button(this, R.string.weather_back) { finish() })
        root.addView(SettingsUi.label(this, getString(R.string.home_weather), 30f, true))
        root.addView(SettingsUi.label(this, getString(R.string.weather_default_hint), 16f))
        val picker = WeatherSourcePicker(this, root, WeatherSourceSettings.default(this), false)
        root.addView(SettingsUi.button(this, R.string.weather_save) {
            WeatherSourceSettings.saveDefault(this, picker.selected() ?: WeatherSource.BEST_MATCH)
            Toast.makeText(this, R.string.weather_saved, Toast.LENGTH_SHORT).show()
            finish()
        })
        root.addView(SettingsUi.label(this, getString(R.string.weather_update_interval), 14f))
        root.addView(SettingsUi.button(this, R.string.weather_attribution) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/"))) }
            catch (_: android.content.ActivityNotFoundException) {}
        })
        root.addView(SettingsUi.button(this, R.string.weather_data_license) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://creativecommons.org/licenses/by/4.0/"))) }
            catch (_: android.content.ActivityNotFoundException) {}
        })
    }
}
