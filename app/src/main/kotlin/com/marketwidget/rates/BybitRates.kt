package com.marketwidget.rates

import org.json.JSONObject

internal object BybitRates {
    private const val PRIMARY = "https://api.bybit.com"
    private const val MIRROR = "https://api.bytick.com"
    private const val WEEK_MS = 7 * 24 * 60 * 60_000L

    fun price(symbol: String): String {
        val response = JSONObject(RatesHttp.get("$PRIMARY/v5/market/tickers?category=spot&symbol=$symbol"))
        check(response.optInt("retCode", -1) == 0) { "Bybit API error: " + response.optString("retMsg") }
        val tickers = response.getJSONObject("result").getJSONArray("list")
        check(tickers.length() > 0) { "No Spot ticker for $symbol" }
        val price = tickers.getJSONObject(0).getString("lastPrice").toBigDecimal()
        check(price.signum() > 0) { "Invalid price for $symbol" }
        return price.stripTrailingZeros().toPlainString()
    }

    fun history(symbol: String): List<Double> {
        val end = System.currentTimeMillis()
        val start = end - WEEK_MS
        val path = "/v5/market/kline?category=spot&symbol=$symbol&interval=60&start=$start&end=$end&limit=200"
        var primaryFailure: Exception? = null
        for (host in listOf(PRIMARY, MIRROR)) {
            try {
                return parseCandles(RatesHttp.get(host + path, 6000, 8000), symbol, start, end)
            } catch (e: Exception) {
                if (primaryFailure == null) primaryFailure = e
            }
        }
        throw IllegalStateException("Bybit " + primaryFailure?.message.orEmpty(), primaryFailure)
    }

    internal fun parseCandles(json: String, symbol: String, start: Long, end: Long): List<Double> {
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
            if (close.signum() > 0) prices[time] = close.toDouble()
        }
        check(prices.isNotEmpty()) { "No Bybit candles for $symbol" }
        return prices.values.toList()
    }
}
