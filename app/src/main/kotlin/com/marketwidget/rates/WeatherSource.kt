package com.marketwidget.rates

import android.content.Context

/** Persist stable API identifiers, not translated labels or ordinal positions. */
internal enum class WeatherSource(val apiModel: String, val label: String) {
    BEST_MATCH("best_match", "Best Match"),
    ECMWF_IFS("ecmwf_ifs", "ECMWF IFS"),
    ECMWF_AIFS("ecmwf_aifs025_single", "ECMWF AIFS"),
    DWD_ICON("icon_seamless", "DWD ICON"),
    NOAA_GFS("ncep_gfs_seamless", "NOAA GFS");

    companion object {
        fun fromKey(key: String?): WeatherSource = entries.firstOrNull { it.apiModel == key } ?: BEST_MATCH
    }
}

internal object WeatherSourceSettings {
    private fun prefs(context: Context) =
        context.getSharedPreferences("g_weather_settings", Context.MODE_PRIVATE)

    fun temperature(context: Context): WeatherTemperature =
        WeatherTemperature.fromKey(prefs(context).getString("temperature_unit", null))

    fun saveTemperature(context: Context, unit: WeatherTemperature) {
        synchronized(WeatherWidgets.lock) {
            if (unit == temperature(context)) return
            prefs(context).edit().putString("temperature_unit", unit.key).apply()
        }
        // Display preference only; never enqueue network work or invalidate cache.
        WeatherWidgets.ids(context).forEach { WeatherWidgets.render(context, it) }
    }

    fun default(context: Context): WeatherSource =
        WeatherSource.fromKey(prefs(context).getString("default_model", null))

    fun override(context: Context, id: Int): WeatherSource? =
        WeatherWidgets.prefs(context, id).getString("model_override", null)?.let(WeatherSource::fromKey)

    fun effective(context: Context, id: Int): WeatherSource = override(context, id) ?: default(context)

    fun saveDefault(context: Context, source: WeatherSource) {
        val affected = synchronized(WeatherWidgets.lock) {
            if (source == default(context)) return
            prefs(context).edit().putString("default_model", source.apiModel).apply()
            WeatherWidgets.ids(context).filter { override(context, it) == null }.also { ids ->
                ids.forEach { id ->
                    WeatherWidgets.invalidateReading(WeatherWidgets.prefs(context, id).edit())
                        .apply()
                }
            }
        }
        affected.forEach { WeatherWidgets.render(context, it) }
        if (affected.isNotEmpty()) WeatherWidgets.refresh(context, replace = true)
    }
}

/** Single entry point for weather retrieval. MET Norway remains disabled until its
 * foreground-only/proxy/cache requirements and developer acceptance are resolved.
 */
internal object WeatherRepository {
    fun forecast(city: WeatherCity, source: WeatherSource): WeatherSnapshot =
        WeatherApi.forecast(city, source)
}
