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

    private fun parsePrice(json: String, symbol: String): String {
        val response = JSONObject(json)
        check(response.optInt("retCode", -1) == 0) { "Bybit API error: " + response.optString("retMsg") }
        val tickers = response.getJSONObject("result").getJSONArray("list")
        check(tickers.length() > 0) { "No Spot ticker for $symbol" }
        val price = tickers.getJSONObject(0).getString("lastPrice").toBigDecimal()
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
        val reference = points.entries.lastOrNull { (time, _) -> time + step <= cutoff && time + step > cutoff - step }?.value
        val values = listOfNotNull(reference) + points.filterKeys { it + step > cutoff }.values
        return RateSeries(values, reference)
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
