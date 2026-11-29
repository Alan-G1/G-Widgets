package com.marketwidget.rates

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

internal data class WeatherCity(val label: String, val latitude: Double, val longitude: Double)
internal data class WeatherSnapshot(val temperature: String, val condition: String, val forecast: String)

internal object WeatherApi {
    private const val MAX_BYTES = 512 * 1024
    private fun getJson(address: String): JSONObject {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 7000
            connection.readTimeout = 10000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) error("HTTP " + connection.responseCode)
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

    fun search(query: String): List<WeatherCity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val results = getJson("https://geocoding-api.open-meteo.com/v1/search?name=" +
            encoded + "&count=8&language=" + Locale.getDefault().language + "&format=json")
            .optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull { i ->
            val item = results.optJSONObject(i) ?: return@mapNotNull null
            val lat = item.optDouble("latitude")
            val lon = item.optDouble("longitude")
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
            val label = listOf(item.optString("name"), item.optString("admin1"), item.optString("country"))
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            if (label.isBlank()) null else WeatherCity(label, lat, lon)
        }
    }

    fun forecast(city: WeatherCity): WeatherSnapshot {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=" + city.latitude +
            "&longitude=" + city.longitude +
            "&current=temperature_2m,apparent_temperature,weather_code" +
            "&hourly=temperature_2m,precipitation_probability&forecast_days=2&timezone=auto"
        val json = getJson(url)
        val current = json.getJSONObject("current")
        val temp = current.getDouble("temperature_2m")
        val feels = current.getDouble("apparent_temperature")
        require(temp.isFinite() && feels.isFinite())
        val time = current.getString("time")
        val hourly = json.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val temperatures = hourly.getJSONArray("temperature_2m")
        val probabilities = hourly.getJSONArray("precipitation_probability")
        val next = (0 until times.length()).filter { times.getString(it) > time }.take(3)
            .mapNotNull { i ->
                val t = temperatures.optDouble(i)
                if (!t.isFinite()) return@mapNotNull null
                val hour = times.getString(i).substringAfter('T').take(5)
                val pop = probabilities.optInt(i, -1)
                hour + " " + t.roundToInt() + "°" + if (pop in 0..100) " (" + pop + "%)" else ""
            }
        return WeatherSnapshot(temp.roundToInt().toString() + "°",
            weatherDescription(current.getInt("weather_code")) + " · ощущается " + feels.roundToInt() + "°",
            if (next.isEmpty()) "Прогноз недоступен" else next.joinToString(" · "))
    }

    internal fun weatherDescription(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Переменная облачность"
        3 -> "Облачно"
        45, 48 -> "Туман"
        51, 53, 55, 56, 57 -> "Морось"
        61, 63, 65, 66, 67, 80, 81, 82 -> "Дождь"
        71, 73, 75, 77, 85, 86 -> "Снег"
        95, 96, 99 -> "Гроза"
        else -> "Погода неизвестна"
    }
}
