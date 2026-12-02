package com.marketwidget.rates

import android.content.Context
import android.content.SharedPreferences

internal object RatesStore {
    const val USD_DATE = "usd_date"
    const val UPDATED_AT = "updated_at"
    const val STATUS = "status"
    const val QUOTE_TIME_PREFIX = "quote_time_"
    const val QUOTE_FAILED_PREFIX = "quote_failed_"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("market_rates_cache", Context.MODE_PRIVATE)

    fun setStatus(context: Context, status: String) {
        prefs(context).edit().putString(STATUS, status).apply()
    }

    fun recordQuote(editor: SharedPreferences.Editor, instrument: RateInstrument, value: String) {
        val key = instrument.quoteKey
        editor.putString(key, value)
            .putLong(QUOTE_TIME_PREFIX + key, System.currentTimeMillis())
            .putBoolean(QUOTE_FAILED_PREFIX + key, false)
    }
}
