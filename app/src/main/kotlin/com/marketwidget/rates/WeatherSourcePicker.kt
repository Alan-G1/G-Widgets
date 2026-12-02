package com.marketwidget.rates

import android.app.Activity
import android.widget.LinearLayout

/** Shared compact provider/model settings for global and widget configuration. */
internal class WeatherSourcePicker(
    private val activity: Activity, root: LinearLayout, initial: WeatherSource?,
    private val allowDefault: Boolean, private val onChange: ((WeatherSource?) -> Unit)? = null
) {
    private val models = WeatherSource.entries.toList()
    private var selection: WeatherSource? = if (allowDefault) initial else initial ?: WeatherSource.BEST_MATCH

    init {
        SettingsUi.preference(activity, root, R.string.weather_provider_title, "Open-Meteo") {
            WeatherChoiceDialog.show(activity, R.string.weather_provider_title, listOf(
                WeatherChoiceDialog.Option("Open-Meteo"),
                WeatherChoiceDialog.Option("MET Norway (Yr)", activity.getString(R.string.weather_met_pending), false)
            ), 0) {}
        }
        lateinit var summary: android.widget.TextView
        summary = SettingsUi.preference(activity, root, R.string.weather_model_heading, selectionLabel()) {
            val options = (if (allowDefault) listOf(WeatherChoiceDialog.Option(defaultLabel())) else emptyList()) +
                models.map { WeatherChoiceDialog.Option(it.label) }
            val index = if (allowDefault) selection?.let { models.indexOf(it) + 1 } ?: 0
                else models.indexOf(selection ?: WeatherSource.BEST_MATCH)
            WeatherChoiceDialog.show(activity, R.string.weather_model_heading, options, index) { chosen ->
                selection = models.getOrNull(chosen - if (allowDefault) 1 else 0)
                summary.text = selectionLabel()
                onChange?.invoke(selection)
            }
        }
    }

    private fun defaultLabel() = activity.getString(R.string.weather_use_default, WeatherSourceSettings.default(activity).label)
    private fun selectionLabel() = selection?.label ?: defaultLabel()
    fun selected(): WeatherSource? = selection
}
