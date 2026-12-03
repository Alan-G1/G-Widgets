package com.marketwidget.rates

import android.content.Context
import org.json.JSONException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal object MoexDiagnostics {
    private const val PREFIX = "moex_diagnostics_"

    internal fun errorCode(error: Throwable): String {
        for (cause in generateSequence(error) { it.cause }) {
            when (cause) {
                is UnknownHostException -> return "DNS"
                is SocketTimeoutException -> return "TIMEOUT"
                is SSLException -> return "TLS"
                is JSONException -> return "JSON"
            }
            val message = cause.message.orEmpty()
            Regex("HTTP (\\d{3})").find(message)?.let { return "HTTP ${it.groupValues[1]}" }
            if (message.startsWith("No MOEX last trade")) return "NO_LAST"
            if (message.startsWith("Missing MOEX column")) return "COLUMN"
            if (message.startsWith("No MOEX candles")) return "EMPTY"
            if (message.contains("pagination") || message.contains("page limit")) return "PAGINATION"
        }
        return error.javaClass.simpleName.ifBlank { "ERR" }.take(48)
    }

    private fun key(instrument: RateInstrument, period: RatePeriod?) =
        PREFIX + instrument.name + "_" + (period?.name ?: "QUOTE")

    fun record(context: Context, instrument: RateInstrument, period: RatePeriod?, error: Throwable? = null) {
        val value = if (error == null) "OK" else errorCode(error)
        RatesStore.prefs(context).edit().putString(key(instrument, period), value).apply()
        if (error != null) android.util.Log.w("GWidgets-MOEX", "${instrument.name} ${period?.name ?: "QUOTE"}: $value")
    }

    fun text(context: Context): String {
        val prefs = RatesStore.prefs(context)
        val period = RatesPreferences.period(context)
        return RateInstrument.entries.filter { it.cbrId != null }.joinToString("\n") { instrument ->
            val quote = prefs.getString(key(instrument, null), "—")
            val chart = prefs.getString(key(instrument, period), "—")
            "${instrument.name}: ${context.getString(R.string.rates_diag_quote)} $quote · ${context.getString(R.string.rates_diag_chart)} $chart"
        }
    }
}
