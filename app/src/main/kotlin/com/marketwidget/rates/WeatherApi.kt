package com.marketwidget.rates

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

internal data class WeatherCity(val label: String, val latitude: Double, val longitude: Double, val name: String = label.substringBefore(',').trim())
internal data class WeatherSnapshot(val temperature: String, val code: Int, val isDay: Boolean,
    val celsius: Double? = null)

internal class WeatherHttpException(val status: Int) : java.io.IOException("HTTP $status")

internal object WeatherApi {
    private const val MAX_BYTES = 512 * 1024
    private fun getJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 7000
            connection.readTimeout = 10000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status !in 200..299) throw WeatherHttpException(status)
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= MAX_BYTES) { "Response too large" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return JSONObject(String(bytes, Charsets.UTF_8)).also { require(!it.optBoolean("error")) }
        } finally { connection.disconnect() }
    }

    fun search(query: String, language: String): List<WeatherCity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val results = getJson("https://geocoding-api.open-meteo.com/v1/search?name=" +
            encoded + "&count=8&language=" + language + "&format=json")
            .optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val item = results.optJSONObject(i) ?: return@mapNotNull null
            val lat = item.optDouble("latitude")
            val lon = item.optDouble("longitude")
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val label = listOf(item.optString("name"), item.optString("admin1"), item.optString("country"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            val name = item.optString("name").trim()
            if (name.isBlank()) null else WeatherCity(label, lat, lon, name)
        }
    }

    internal fun forecastUrl(city: WeatherCity, source: WeatherSource): String =
        "https://api.open-meteo.com/v1/forecast?latitude=" + city.latitude +
            "&longitude=" + city.longitude + "&current=temperature_2m,weather_code,is_day" +
            "&temperature_unit=celsius&timezone=auto&models=" + source.apiModel

    fun forecast(city: WeatherCity, source: WeatherSource = WeatherSource.BEST_MATCH): WeatherSnapshot {
        val current = getJson(forecastUrl(city, source)).getJSONObject("current")
        val temp = current.getDouble("temperature_2m")
        require(WeatherTemperature.valid(temp)) { "Invalid near-surface air temperature" }
        return WeatherSnapshot(temp.roundToInt().toString() + "°",
            current.optInt("weather_code", -1), current.optInt("is_day", 1) == 1, temp)
    }

    // Compatibility with the previous version's cached condition strings.
    internal fun legacyCode(condition: String?): Int = when (condition?.substringBefore(" ·")) {
        "Ясно" -> 0
        "Переменная облачность" -> 2
        "Облачно" -> 3
        "Туман" -> 45
        "Морось" -> 51
        "Дождь" -> 63
        "Снег" -> 75
        "Гроза" -> 95
        else -> -1
    }

    internal fun iconKind(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "sun" else "moon"
        1, 2 -> if (isDay) "partly" else "partly_night"
        3 -> "cloud"
        45, 48 -> "fog"
        51, 53, 55 -> "drizzle"
        56, 57, 66, 67 -> "sleet"
        61, 63, 65, 80, 81, 82 -> "rain"
        71, 73, 75, 77, 85, 86 -> "snow"
        95, 96, 99 -> "thunder"
        else -> "unknown"
    }

    internal fun weatherDescription(code: Int): Int = when (iconKind(code, true)) {
        "sun" -> R.string.weather_condition_clear
        "partly" -> R.string.weather_condition_partly
        "cloud" -> R.string.weather_condition_overcast
        "fog" -> R.string.weather_condition_fog
        "drizzle" -> R.string.weather_condition_drizzle
        "sleet" -> R.string.weather_condition_sleet
        "rain" -> R.string.weather_condition_rain
        "snow" -> R.string.weather_condition_snow
        "thunder" -> R.string.weather_condition_thunder
        else -> R.string.weather_condition_unknown
    }
}
