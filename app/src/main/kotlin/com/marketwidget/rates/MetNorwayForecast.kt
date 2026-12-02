package com.marketwidget.rates

import org.json.JSONObject
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Offline parser for Locationforecast 2.0 compact responses. No network access.
 * Live usage is deliberately not enabled; see docs/weather-providers.md.
 */
internal object MetNorwayForecast {
    fun parse(body: JSONObject, now: Instant): WeatherSnapshot? {
        val items = body.getJSONObject("properties").getJSONArray("timeseries")
        // Select the latest hourly slot at or before now; reject an expired or future slot.
        var selected: JSONObject? = null
        var latest: Instant? = null
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            val time = Instant.parse(item.getString("time"))
            if (!time.isAfter(now) && (latest == null || time.isAfter(latest))) {
                latest = time
                selected = item
            }
        }
        val start = latest ?: return null
        if (!now.isBefore(start.plusSeconds(3600))) return null
        val data = selected?.getJSONObject("data") ?: return null
        val temp = data.getJSONObject("instant").getJSONObject("details").getDouble("air_temperature")
        if (!temp.isFinite()) return null
        val symbol = data.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code")
            ?.takeIf { it.isNotBlank() } ?: return null
        // Polar twilight is treated as night. For icons without a time suffix,
        // day/night is immaterial. Unknown symbols retain the unknown icon.
        return WeatherSnapshot(temp.roundToInt().toString() + "°", code(symbol),
            !symbol.endsWith("_night") && !symbol.endsWith("_polartwilight"))
    }

    internal fun code(symbol: String): Int {
        val name = symbol.substringBefore('_')
        return when {
            name.contains("thunder") -> 95
            name.contains("sleet") -> 66
            name.contains("snow") -> 75
            name.contains("rain") -> 63
            name == "clearsky" -> 0
            name == "fair" || name == "partlycloudy" -> 2
            name == "cloudy" -> 3
            name == "fog" -> 45
            else -> -1
        }
    }
}
