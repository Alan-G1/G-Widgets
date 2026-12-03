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

    fun statusText(context: Context): String {
        val prefs = prefs(context)
        val old = prefs.getString("status", "").orEmpty()
        val status = QuoteStatus.entries.find { it.name == prefs.getString(STATUS, null) } ?: legacyStatus(old)
        val stamp = prefs.getLong(UPDATED_AT, 0)
        val time = if (stamp > 0) android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(stamp))
            else old.substringAfterLast(' ', "")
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

    fun recordQuote(editor: SharedPreferences.Editor, instrument: RateInstrument, value: String, source: FiatSource = FiatSource.CBR) {
        val key = source.quoteKey(instrument)
        editor.putString(key, value)
            .putLong(QUOTE_TIME_PREFIX + key, System.currentTimeMillis())
            .putBoolean(QUOTE_FAILED_PREFIX + key, false)
    }
}
