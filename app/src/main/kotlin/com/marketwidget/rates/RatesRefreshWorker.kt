package com.marketwidget.rates

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RatesRefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = synchronized(workLock) {
        if (isStopped) Result.failure() else refresh()
    }

    private fun refresh(): Result {
        val context = applicationContext
        if (!isOnline(context)) {
            RatesStore.setStatus(context, "Нет подключения к сети")
            WidgetRenderer.updateAll(context)
            return Result.retry()
        }

        val editor = RatesStore.prefs(context).edit()
        val failures = mutableListOf<String>()
        var cbrDate = ""
        val daily by lazy { CbrRates.DailySnapshot() }
        for (instrument in RateInstrument.entries) {
            if (isStopped) return Result.failure()
            try {
                val value = if (instrument.cbrId != null) {
                    val rate = daily.rate(instrument.name)
                    if (instrument == RateInstrument.USD) {
                        cbrDate = rate.date
                        editor.putString(RatesStore.USD_DATE, rate.date)
                    }
                    rate.value.toPlainString()
                } else BybitRates.price(instrument.spotSymbol)
                RatesStore.recordQuote(editor, instrument, value)
            } catch (e: Exception) {
                editor.putBoolean(RatesStore.QUOTE_FAILED_PREFIX + instrument.quoteKey, true)
                failures += "${instrument.name} ${shortError(e)}"
            }
        }

        if (isStopped) return Result.failure()
        val total = RateInstrument.entries.size
        val updated = total - failures.size
        val status = if (updated > 0) {
            val now = Date()
            editor.putLong(RatesStore.UPDATED_AT, now.time)
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            if (updated < total) "Частично $updated/$total · $time" else "Обновлено $time"
        } else "Нет связи · " + failures.joinToString(", ")
        editor.putString(RatesStore.STATUS, status).apply()
        // Publish fresh quotes before fetching potentially slow history endpoints.
        WidgetRenderer.updateAll(context)

        val forceHistory = inputData.getBoolean(INPUT_FORCE_CHARTS, false)
        for (instrument in RateInstrument.entries) {
            if (isStopped) return Result.failure()
            refreshHistory(context, instrument, cbrDate, forceHistory)
        }
        WidgetRenderer.updateAll(context)
        return if (updated == 0) Result.retry() else Result.success()
    }

    private fun refreshHistory(context: Context, instrument: RateInstrument, date: String, force: Boolean) {
        val key = instrument.quoteKey
        val id = instrument.cbrId
        val interval = if (id == null) 60 * 60_000L else 6 * 60 * 60_000L
        if (!force && !RatesHistory.shouldRefresh(context, key, interval)) return
        RatesHistory.markAttempt(context, key)
        try {
            val points = if (id == null) BybitRates.history(instrument.spotSymbol) else CbrRates.history(date, id)
            RatesHistory.replaceValues(context, key, points)
        } catch (e: Exception) {
            RatesHistory.markFailure(context, key, shortError(e))
        }
    }

    private fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    companion object {
        internal const val INPUT_FORCE_CHARTS = "force_chart_history_refresh"
        private val workLock = Any()
        private val httpCode = Regex("HTTP (\\d+)")
        private val bybitCode = Regex("Bybit kline (\\d+)")

        private fun shortError(error: Exception): String {
            for (cause in generateSequence<Throwable>(error) { it.cause }) {
                if (cause is UnknownHostException) return "DNS"
                if (cause is SocketTimeoutException) return "тайм-аут"
            }
            val message = error.message.orEmpty()
            return httpCode.find(message)?.groupValues?.get(1)
                ?: bybitCode.find(message)?.groupValues?.get(1)
                ?: if ("No Bybit candles" in message) "EMPTY" else "ERR"
        }
    }
}
