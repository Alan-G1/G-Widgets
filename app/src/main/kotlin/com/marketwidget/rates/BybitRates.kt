package com.marketwidget.rates

import org.json.JSONObject

internal object BybitRates {
    private const val PRIMARY = "https://api.bybit.com"
    private const val MIRROR = "https://api.bytick.com"

    fun price(symbol: String, fetch: (String) -> String = { RatesHttp.get(it) }): String {
        val path = "/v5/market/tickers?category=spot&symbol=$symbol"
        var primaryFailure: Exception? = null
        for (host in listOf(PRIMARY, MIRROR)) {
            try {
                return parsePrice(fetch(host + path), symbol)
            } catch (e: Exception) {
                if (primaryFailure == null) primaryFailure = e
            }
        }
        throw IllegalStateException("Bybit " + primaryFailure?.message.orEmpty(), primaryFailure)
    }

    // A single-symbol request stays small. For multiple symbols the Spot endpoint
    // returns all tickers; retain only the requested pairs, then try the mirror
    // once for any missing/invalid pairs. Never substitute another market.
    fun prices(symbols: Set<String>, fetch: (String) -> String = {
        RatesHttp.get(it, maxChars = 4 * 1024 * 1024)
    }): Map<String, String> {
        if (symbols.isEmpty()) return emptyMap()
        if (symbols.size == 1) return mapOf(symbols.single() to price(symbols.single(), fetch))
        val found = linkedMapOf<String, String>()
        var firstFailure: Exception? = null
        for (host in listOf(PRIMARY, MIRROR)) {
            try {
                found.putAll(parsePrices(fetch("$host/v5/market/tickers?category=spot"), symbols - found.keys))
                if (found.keys.containsAll(symbols)) break
            } catch (e: Exception) {
                if (firstFailure == null) firstFailure = e
            }
        }
        if (found.isEmpty()) throw IllegalStateException("No valid Bybit Spot tickers", firstFailure)
        return found
    }

    internal fun parsePrices(json: String, symbols: Set<String>): Map<String, String> {
        val response = JSONObject(json)
        check(response.optInt("retCode", -1) == 0) { "Bybit API error" }
        val tickers = response.getJSONObject("result").getJSONArray("list")
        val prices = linkedMapOf<String, String>()
        for (i in 0 until tickers.length()) {
            val row = tickers.optJSONObject(i) ?: continue
            val symbol = row.optString("symbol")
            if (symbol !in symbols || symbol in prices) continue
            val price = row.optString("lastPrice").toBigDecimalOrNull() ?: continue
            if (price.signum() > 0) prices[symbol] = price.stripTrailingZeros().toPlainString()
        }
        return prices
    }

    private fun parsePrice(json: String, symbol: String): String {
        val response = JSONObject(json)
        check(response.optInt("retCode", -1) == 0) { "Bybit API error: " + response.optString("retMsg") }
        val tickers = response.getJSONObject("result").getJSONArray("list")
        check(tickers.length() > 0) { "No Spot ticker for $symbol" }
        val row = tickers.getJSONObject(0)
        check(row.optString("symbol", symbol) == symbol) { "Unexpected Spot symbol" }
        val price = row.getString("lastPrice").toBigDecimal()
        check(price.signum() > 0) { "Invalid price for $symbol" }
        return price.stripTrailingZeros().toPlainString()
    }

    fun history(symbol: String, period: RatePeriod): RateSeries {
        val end = System.currentTimeMillis()
        val cutoff = end - period.durationMs
        val start = cutoff - 2 * period.candleMs
        val path = "/v5/market/kline?category=spot&symbol=$symbol&interval=${period.interval}&start=$start&end=$end&limit=1000"
        var primaryFailure: Exception? = null
        for (host in listOf(PRIMARY, MIRROR)) {
            try {
                return parseSeries(RatesHttp.get(host + path, 6000, 8000), symbol, cutoff, end, period.candleMs)
            } catch (e: Exception) {
                if (primaryFailure == null) primaryFailure = e
            }
        }
        throw IllegalStateException("Bybit " + primaryFailure?.message.orEmpty(), primaryFailure)
    }

    internal fun parseCandles(json: String, symbol: String, start: Long, end: Long): List<Double> =
        candles(json, symbol, start, end).values.toList()

    internal fun parseSeries(json: String, symbol: String, cutoff: Long, end: Long, step: Long): RateSeries {
        val points = candles(json, symbol, cutoff - 2 * step, end)
        // A candle timestamp is its opening time; use the last closed candle at or before cutoff.
        val baseline = points.entries.lastOrNull { (time, _) -> time + step <= cutoff && time + step > cutoff - step }
        val samples = listOfNotNull(baseline) + points.entries.filter { it.key + step > cutoff }
        return RateSeries(samples.map { it.value }, baseline?.value, samples.map { minOf(it.key + step, end) })
    }

    private fun candles(json: String, symbol: String, start: Long, end: Long): Map<Long, Double> {
        val response = JSONObject(json)
        val code = response.optInt("retCode", -1)
        check(code == 0) { "Bybit kline $code: " + response.optString("retMsg") }
        val rows = response.getJSONObject("result").getJSONArray("list")
        val prices = sortedMapOf<Long, Double>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            val time = row.optString(0).toLongOrNull() ?: continue
            if (time !in start..end) continue
            val close = row.optString(4).toBigDecimalOrNull() ?: continue
            if (close.signum() > 0 && close.toDouble().isFinite()) prices[time] = close.toDouble()
        }
        check(prices.isNotEmpty()) { "No Bybit candles for $symbol" }
        return prices
    }
}
