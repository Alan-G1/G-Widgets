package com.marketwidget.rates

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class WeatherWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object { private val workLock = Any() }
    override fun doWork(): Result = synchronized(workLock) {
        val context = applicationContext
        // A single work run shares both successes and failures for identical requests.
        val readings = mutableMapOf<Triple<Double, Double, WeatherSource>, WeatherSnapshot?>()
        var attempted = 0
        var succeeded = 0
        for (id in WeatherWidgets.ids(context)) {
            if (isStopped) return@synchronized Result.failure()
            val (city, revision, source) = synchronized(WeatherWidgets.lock) {
                Triple(WeatherWidgets.city(context, id), WeatherWidgets.prefs(context, id).getString("revision", null),
                    WeatherSourceSettings.effective(context, id))
            }
            if (city == null || revision == null) continue
            attempted++
            val key = Triple(city.latitude, city.longitude, source)
            if (!readings.containsKey(key)) {
                readings[key] = try { WeatherRepository.forecast(city, source) } catch (_: Exception) { null }
            }
            val snapshot = readings[key]
            if (isStopped) return@synchronized Result.failure()
            synchronized(WeatherWidgets.lock) {
                val prefs = WeatherWidgets.prefs(context, id)
                if (prefs.getString("revision", null) == revision && id in WeatherWidgets.ids(context)) {
                    val edit = prefs.edit().putBoolean("failed", snapshot == null)
                    if (snapshot != null) {
                        edit.putString("temp", snapshot.temperature)
                            .putString("temp_celsius", snapshot.celsius?.toString())
                            .putInt("weather_code", snapshot.code)
                            .putBoolean("is_day", snapshot.isDay).remove("condition").remove("forecast")
                            .putLong("updated", System.currentTimeMillis())
                        succeeded++
                    }
                    edit.apply()
                    WeatherWidgets.render(context, id)
                }
            }
        }
        // Keep cached data on failure. Periodic work or a tap retries later, avoiding a long retry chain.
        if (attempted > 0 && succeeded == 0) Result.failure() else Result.success()
    }
}
