package com.marketwidget.rates

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class RatesRefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result = synchronized(workLock) {
        if (isStopped) Result.failure() else refresh()
    }

    private fun refresh(): Result {
        val context = applicationContext
        if (!isOnline(context)) {
            RatesStore.setStatus(context, QuoteStatus.OFFLINE)
            WidgetRenderer.updateAll(context)
            return Result.retry()
        }

        val configs = RatesPreferences.ids(context).map { RatesPreferences.config(context, it) } +
            FocusWidgets.ids(context).map { FocusWidgets.config(context, it).ratesConfig() }
        val requests = ratesRequests(configs)
        if (requests.isEmpty()) return Result.success()
        val quotes = requests.distinctBy { it.quoteKey }
        val editor = RatesStore.prefs(context).edit()
        val failures = mutableListOf<String>()
        var cbrDate = ""
        val daily by lazy { CbrRates.DailySnapshot() }
        val forceHistory = inputData.getBoolean(INPUT_FORCE_CHARTS, false)
        val cache = RatesStore.prefs(context)
        val now = System.currentTimeMillis()
        val pending = quotes.filter { request ->
            forceHistory || !RatesStore.quoteRecentlyFetched(cache, request.quoteKey, now)
        }
        val cryptoSymbols = pending.filter { it.instrument.cbrId == null }.map { it.instrument.spotSymbol }.toSet()
        val crypto by lazy { runCatching { BybitRates.prices(cryptoSymbols) } }
        for (request in quotes) {
            if (isStopped) return Result.failure()
            if (request !in pending) continue
            val (instrument, source) = request
            try {
                val value = if (instrument.cbrId != null && source == FiatSource.MOEX) {
                    MoexRates.price(instrument).also { MoexDiagnostics.record(context, instrument, null) }
                } else if (instrument.cbrId != null) {
                    val rate = daily.rate(instrument.name)
                    cbrDate = rate.date
                    if (instrument == RateInstrument.USD) editor.putString(RatesStore.USD_DATE, rate.date)
                    rate.value.toPlainString()
                } else crypto.getOrThrow()[instrument.spotSymbol] ?: error("No Spot ticker")
                RatesStore.recordQuote(editor, instrument, value, source)
            } catch (e: Exception) {
                editor.putBoolean(RatesStore.QUOTE_FAILED_PREFIX + request.quoteKey, true)
                val moex = instrument.cbrId != null && source == FiatSource.MOEX
                if (moex) MoexDiagnostics.record(context, instrument, null, e)
                failures += "${instrument.name} ${if (moex) MoexDiagnostics.errorCode(e) else shortError(e)}"
            }
        }

        if (isStopped) return Result.failure()
        val total = quotes.size
        val updated = total - failures.size
        if (updated > 0) editor.putLong(RatesStore.UPDATED_AT, System.currentTimeMillis())
        val status = when (updated) {
            0 -> QuoteStatus.FAILED
            total -> QuoteStatus.UPDATED
            else -> QuoteStatus.PARTIAL
        }
        RatesStore.writeStatus(editor, status, updated, failures.joinToString(", ")).apply()
        WidgetRenderer.updateAll(context)

        var historyAttempted = false
        for ((instrument, source, period) in requests) {
            if (isStopped) break
            if (refreshHistory(context, instrument, cbrDate, forceHistory, period, source))
                historyAttempted = true
        }
        // The first redraw already showed cached charts. Only a history
        // attempt can change the graph or its failure state.
        if (historyAttempted) WidgetRenderer.updateAll(context)
        return if (updated == 0) Result.retry() else Result.success()
    }

    private fun refreshHistory(context: Context, instrument: RateInstrument, date: String, force: Boolean, period: RatePeriod, source: FiatSource): Boolean {
        val key = period.cacheKey(instrument, source)
        val id = instrument.cbrId
        val interval = when {
            id == null || source == FiatSource.MOEX -> maxOf(RefreshScheduler.REFRESH_MINUTES * 60_000L,
                minOf(period.candleMs, 60 * 60_000L))
            else -> 6 * 60 * 60_000L
        }
        if (!force && !RatesHistory.shouldRefresh(context, key, interval)) return false
        RatesHistory.markAttempt(context, key)
        try {
            val points = when {
                id == null -> BybitRates.history(instrument.spotSymbol, period)
                source == FiatSource.MOEX -> MoexRates.history(instrument, period)
                else -> CbrRates.history(date, id, period)
            }
            RatesHistory.replaceValues(context, key, points)
            if (id != null && source == FiatSource.MOEX) MoexDiagnostics.record(context, instrument, period)
        } catch (e: Exception) {
            if (id != null && source == FiatSource.MOEX) MoexDiagnostics.record(context, instrument, period, e)
            RatesHistory.markFailure(context, key, shortError(e))
        }
        return true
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
                if (cause is SocketTimeoutException) return "TIMEOUT"
            }
            val message = error.message.orEmpty()
            return httpCode.find(message)?.groupValues?.get(1)
                ?: bybitCode.find(message)?.groupValues?.get(1)
                ?: if ("No Bybit candles" in message) "EMPTY" else "ERR"
        }
    }
}
