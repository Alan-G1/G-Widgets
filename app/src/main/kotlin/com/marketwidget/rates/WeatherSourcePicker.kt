package com.marketwidget.rates

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView

/** Shared picker for the app default and per-widget override. */
internal class WeatherSourcePicker(
    private val activity: Activity, root: LinearLayout, initial: WeatherSource?, private val allowDefault: Boolean
) {
    private val models = WeatherSource.entries.toList()
    private val font = activity.resources.getFont(R.font.google_sans)
    private val spinner = Spinner(activity)
    init {
        root.addView(SettingsUi.label(activity, activity.getString(R.string.weather_provider_heading), 12f))
        root.addView(SettingsUi.label(activity, "Open-Meteo", 20f, true))
        root.addView(SettingsUi.label(activity, activity.getString(R.string.weather_model_heading), 14f))
        val labels = (if (allowDefault) listOf(activity.getString(R.string.weather_use_default,
            WeatherSourceSettings.default(activity).label)) else emptyList()) + models.map { it.label }
        spinner.adapter = object : ArrayAdapter<String>(activity, android.R.layout.simple_spinner_item, labels) {
            init { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            private fun style(view: View): View = view.apply {
                (this as? TextView)?.apply { typeface = font; textSize = 16f }
            }
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                style(super.getView(position, convertView, parent))
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View =
                style(super.getDropDownView(position, convertView, parent))
        }
        spinner.minimumHeight = SettingsUi.dp(activity, 48)
        spinner.contentDescription = activity.getString(R.string.weather_model_heading)
        spinner.setSelection(if (allowDefault) initial?.let { models.indexOf(it) + 1 } ?: 0
            else models.indexOf(initial ?: WeatherSource.BEST_MATCH))
        root.addView(spinner, LinearLayout.LayoutParams(-1, -2))
        root.addView(SettingsUi.label(activity, "MET Norway", 18f, true))
        root.addView(SettingsUi.label(activity, activity.getString(R.string.weather_met_pending), 13f))
        root.addView(SettingsUi.button(activity, R.string.weather_met_terms) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://docs.api.met.no/doc/TermsOfService")))
            } catch (_: android.content.ActivityNotFoundException) {}
        })
    }

    fun selected(): WeatherSource? {
        val index = spinner.selectedItemPosition - if (allowDefault) 1 else 0
        return models.getOrNull(index)
    }
}
