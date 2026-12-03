package com.marketwidget.rates

import android.content.Context
import android.util.Log
import androidx.work.Worker
import androidx.work.WorkerParameters

class WeatherWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    companion object { private val workLock = Any() }

    private data class Fetch(val snapshot: WeatherSnapshot?, val failure: WeatherRefreshPolicy.Failure? = null)

    override fun doWork(): Result = synchronized(workLock) {
        val context = applicationContext
        val readings = mutableMapOf<Triple<Double, Double, WeatherSource>, Fetch>()
        var retry = false
        for (id in WeatherWidgets.ids(context)) {
            if (isStopped) return@synchronized Result.failure()
            val (city, revision, source) = synchronized(WeatherWidgets.lock) config@{
                val p = WeatherWidgets.prefs(context, id)
                if (!WeatherRefreshPolicy.due(p.getLong("updated", 0), p.getBoolean("failed", false),
                        p.getLong("retry_after", 0), System.currentTimeMillis())) {
                    // A retry or a second queued task must not fetch a recently updated widget again.
                    WeatherWidgets.render(context, id)
                    return@config Triple(null, null, WeatherSource.BEST_MATCH)
                }
                Triple(WeatherWidgets.city(context, id), p.getString("revision", null),
                    WeatherSourceSettings.effective(context, id))
            }
            if (city == null || revision == null) continue
            val key = Triple(city.latitude, city.longitude, source)
            val fetch = readings.getOrPut(key) {
                try { Fetch(WeatherRepository.forecast(city, source)) }
                catch (error: Exception) {
                    val failure = WeatherRefreshPolicy.classify(error)
                    // Never log a URL, location, response body or other personal data.
                    val status = (error as? WeatherHttpException)?.status
                    Log.w("GWeather", "Weather request failed: ${failure.name}; ${status ?: error.javaClass.simpleName}")
                    Fetch(null, failure)
                }
            }
            if (isStopped) return@synchronized Result.failure()
            synchronized(WeatherWidgets.lock) {
                val prefs = WeatherWidgets.prefs(context, id)
                if (prefs.getString("revision", null) == revision && id in WeatherWidgets.ids(context)) {
                    val snapshot = fetch.snapshot
                    val edit = prefs.edit().putBoolean("failed", snapshot == null)
                    if (snapshot != null) {
                        edit.putString("temp", snapshot.temperature)
                            .putString("temp_celsius", snapshot.celsius?.toString())
                            .putInt("weather_code", snapshot.code)
                            .putBoolean("is_day", snapshot.isDay).remove("condition").remove("forecast")
                            .remove("retry_after")
                            .putLong("updated", System.currentTimeMillis())
                    } else {
                        val failure = fetch.failure ?: WeatherRefreshPolicy.Failure.CLIENT
                        edit.putLong("retry_after", System.currentTimeMillis() + failure.cooldown)
                        if (WeatherRefreshPolicy.shouldRetry(failure, runAttemptCount)) retry = true
                    }
                    edit.apply()
                    WeatherWidgets.render(context, id)
                }
            }
        }
        // Retry transient failures (including partial failures) twice with backoff.
        // Permanent errors and quota limits wait for a later scheduled run.
        if (retry) Result.retry() else Result.success()
    }
}
