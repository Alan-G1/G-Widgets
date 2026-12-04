package com.marketwidget.rates

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal object RatesHistory {
    private const val HISTORY = "chart_history_"
    private const val ATTEMPT = "weekly_source_charts_attempted_"
    private const val SUCCESS = "weekly_source_charts_success_"
    private const val STATUS = "weekly_source_charts_status_"
    private const val FAILED_RETRY_MS = 15 * 60_000L
    private const val MAX_POINTS = 1000
    private const val REFERENCE = "chart_reference_"

    fun shouldRefresh(context: Context, key: String, interval: Long): Boolean {
        val prefs = RatesStore.prefs(context)
        return isDue(prefs.getLong(ATTEMPT + key, 0), prefs.getLong(SUCCESS + key, 0),
            interval, System.currentTimeMillis())
    }

    internal fun isDue(attempt: Long, success: Long, interval: Long, now: Long): Boolean {
        if (attempt == 0L) return true
        val succeeded = success >= attempt && success != 0L
        val reference = if (succeeded) success else attempt
        val delay = if (succeeded) interval else minOf(interval, FAILED_RETRY_MS)
        return now < reference || now - reference >= delay
    }

    fun markAttempt(context: Context, key: String) {
        RatesStore.prefs(context).edit().putLong(ATTEMPT + key, System.currentTimeMillis()).apply()
    }

    fun markFailure(context: Context, key: String, detail: String) {
        RatesStore.prefs(context).edit().putString(STATUS + key, "!$detail").apply()
    }

    fun replaceValues(context: Context, key: String, series: RateSeries) {
        val samples = JSONArray()
        series.values.indices.toList().takeLast(MAX_POINTS).forEach { index ->
            val value = series.values[index]
            if (value.isFinite() && value > 0) {
                val point = JSONObject().put("v", value)
                series.timestamps.getOrNull(index)?.let { point.put("t", it) }
                samples.put(point)
            }
        }
        require(samples.length() > 0) { "Historical source returned no valid prices" }
        val editor = RatesStore.prefs(context).edit()
        val reference = series.reference?.takeIf { it.isFinite() && it > 0 }
        if (reference == null) editor.remove(REFERENCE + key) else editor.putString(REFERENCE + key, reference.toString())
        editor.putString(HISTORY + key, samples.toString())
            .putLong(SUCCESS + key, System.currentTimeMillis())
            .putString(STATUS + key, samples.length().toString()).apply()
    }

    fun reference(context: Context, key: String, maxAgeMs: Long): Double? {
        val prefs = RatesStore.prefs(context)
        val stamp = prefs.getLong(SUCCESS + key, 0)
        if (stamp == 0L || System.currentTimeMillis() - stamp !in 0..maxAgeMs) return null
        return prefs.getString(REFERENCE + key, null)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    }

    fun getValues(context: Context, key: String): List<Double> = chart(context, key).values

    fun chart(context: Context, key: String): RateSeries {
        val empty = RateSeries(emptyList(), null)
        val raw = RatesStore.prefs(context).getString(HISTORY + key, null) ?: return empty
        val samples = try { JSONArray(raw) } catch (_: org.json.JSONException) { return empty }
        val points = (0 until samples.length()).mapNotNull { i ->
            val point = samples.optJSONObject(i) ?: return@mapNotNull null
            val value = point.optDouble("v").takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
            value to point.optLong("t", Long.MIN_VALUE)
        }
        // Old caches remain visible until the next real download. Do not invent timestamps.
        val times = points.map { it.second }.takeIf { list ->
            list.none { it == Long.MIN_VALUE } && list.zipWithNext().all { (a, b) -> a <= b }
        }.orEmpty()
        return RateSeries(points.map { it.first }, null, times)
    }
}
