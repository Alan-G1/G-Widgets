package com.marketwidget.rates

import android.content.Context
import android.content.SharedPreferences

internal enum class QuoteStatus { WAITING, LOADING, REFRESHING, OFFLINE, UPDATED, PARTIAL, FAILED }

internal object RatesStore {
    const val USD_DATE = "usd_date"
    const val UPDATED_AT = "updated_at"
    private const val STATUS = "quote_status_code"
    private const val COUNT = "quote_status_count"
    private const val DETAILS = "quote_status_details"
    const val QUOTE_TIME_PREFIX = "quote_time_"
    const val QUOTE_FAILED_PREFIX = "quote_failed_"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("market_rates_cache", Context.MODE_PRIVATE)

    fun setStatus(context: Context, status: QuoteStatus) {
        writeStatus(prefs(context).edit(), status).apply()
    }

    fun writeStatus(editor: SharedPreferences.Editor, status: QuoteStatus, count: Int = 0, details: String = "") =
        editor.putString(STATUS, status.name).putInt(COUNT, count).putString(DETAILS, details).remove("status")

    fun statusText(context: Context, config: RatesConfig? = null): String {
        val prefs = prefs(context)
        val old = prefs.getString("status", "").orEmpty()
        val status = QuoteStatus.entries.find { it.name == prefs.getString(STATUS, null) } ?: legacyStatus(old)
        val stamp = prefs.getLong(UPDATED_AT, 0)
        val time = if (stamp > 0) android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(stamp))
            else old.substringAfterLast(' ', "")
        if (config != null && status in setOf(QuoteStatus.UPDATED, QuoteStatus.PARTIAL, QuoteStatus.FAILED)) {
            val now = System.currentTimeMillis()
            val times = config.visible.mapNotNull { instrument ->
                val key = config.source.quoteKey(instrument)
                val at = prefs.getLong(QUOTE_TIME_PREFIX + key, 0)
                at.takeIf { it > 0 && now - it in 0..45 * 60_000L &&
                    !prefs.getBoolean(QUOTE_FAILED_PREFIX + key, false) }
            }
            if (times.isEmpty()) return context.getString(R.string.rates_failed, context.getString(R.string.rates_failure_unknown))
            val localTime = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(times.min()))
            return if (times.size == config.visible.size) context.getString(R.string.rates_updated, localTime)
            else context.getString(R.string.rates_partial, times.size, localTime, config.visible.size)
        }
        return when (status) {
            QuoteStatus.WAITING -> context.getString(R.string.rates_waiting)
            QuoteStatus.LOADING -> context.getString(R.string.rates_loading)
            QuoteStatus.REFRESHING -> context.getString(R.string.rates_refreshing)
            QuoteStatus.OFFLINE -> context.getString(R.string.rates_offline)
            QuoteStatus.UPDATED -> context.getString(R.string.rates_updated, time)
            QuoteStatus.PARTIAL -> {
                val count = prefs.getInt(COUNT, old.substringBefore('/').substringAfterLast(' ').toIntOrNull() ?: 0)
                context.getString(R.string.rates_partial, count, time, RateInstrument.entries.size)
            }
            QuoteStatus.FAILED -> {
                val details = prefs.getString(DETAILS, null) ?: old.substringAfter(" · ", "")
                val localized = details.split(", ").filter { it.isNotBlank() }.joinToString(", ") {
                    val code = it.substringAfterLast(' ')
                    val message = when (code) {
                        "TIMEOUT", "тайм-аут" -> context.getString(R.string.rates_failure_timeout)
                        "EMPTY" -> context.getString(R.string.rates_failure_empty)
                        "ERR" -> context.getString(R.string.rates_failure_error)
                        "неизвестно" -> context.getString(R.string.rates_failure_unknown)
                        else -> code
                    }
                    it.dropLast(code.length) + message
                }
                context.getString(R.string.rates_failed, localized.ifBlank { context.getString(R.string.rates_failure_unknown) })
            }
        }
    }

    internal fun legacyStatus(text: String): QuoteStatus = when {
        text.startsWith("Получаем") -> QuoteStatus.LOADING
        text.startsWith("Обновляем") -> QuoteStatus.REFRESHING
        text.startsWith("Нет подключения") -> QuoteStatus.OFFLINE
        text.startsWith("Обновлено") -> QuoteStatus.UPDATED
        text.startsWith("Частично") -> QuoteStatus.PARTIAL
        text.startsWith("Нет связи") -> QuoteStatus.FAILED
        else -> QuoteStatus.WAITING
    }

    // Suppress duplicate fetches from consecutive widget placement/configuration events.
    fun quoteRecentlyFetched(prefs: SharedPreferences, key: String, now: Long): Boolean =
        prefs.getLong(QUOTE_TIME_PREFIX + key, 0).let { at ->
            at > 0 && now - at in 0 until 120_000L && !prefs.getBoolean(QUOTE_FAILED_PREFIX + key, false)
        }

    fun recordQuote(editor: SharedPreferences.Editor, instrument: RateInstrument, value: String, source: FiatSource = FiatSource.CBR) {
        val key = source.quoteKey(instrument)
        editor.putString(key, value)
            .putLong(QUOTE_TIME_PREFIX + key, System.currentTimeMillis())
            .putBoolean(QUOTE_FAILED_PREFIX + key, false)
    }
}
