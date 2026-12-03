package com.marketwidget.rates

import org.json.JSONObject
import org.json.JSONArray
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal object MoexRates {
    private const val HOST = "https://iss.moex.com/iss/engines"
    private val moscow = ZoneId.of("Europe/Moscow")
    private val timestamp = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", java.util.Locale.ROOT)

    internal fun ticker(instrument: RateInstrument): String = when (instrument) {
        RateInstrument.USD -> "USDRUBF"
        RateInstrument.EUR -> "EURRUBF"
        RateInstrument.CNY -> "CNYRUB_TOM"
        else -> error("Not a MOEX currency")
    }

    private fun endpoint(instrument: RateInstrument): String {
        val market = if (instrument == RateInstrument.CNY) "currency/markets/selt/boards/CETS"
            else "futures/markets/forts/boards/RFUD"
        return "$HOST/$market/securities/${ticker(instrument)}"
    }

    internal fun interval(period: RatePeriod): Int = when (period) {
        RatePeriod.DAY -> 10
        RatePeriod.WEEK, RatePeriod.MONTH -> 60
        RatePeriod.QUARTER, RatePeriod.YEAR -> 24
    }

    fun price(instrument: RateInstrument): String {
        val url = endpoint(instrument) + ".json?iss.meta=off&iss.only=marketdata&marketdata.columns=SECID,LAST"
        return parsePrice(RatesHttp.get(url, 6000, 8000), ticker(instrument))
    }

    internal fun parsePrice(json: String, ticker: String): String {
        val table = JSONObject(json).getJSONObject("marketdata")
        val id = column(table, "SECID")
        val last = column(table, "LAST")
        val rows = table.getJSONArray("data")
        for (i in 0 until rows.length()) {
            val row = rows.optJSONArray(i) ?: continue
            if (row.optString(id) != ticker) continue
            val price = row.optString(last).toBigDecimalOrNull()
            if (price != null && price.signum() > 0) return price.stripTrailingZeros().toPlainString()
        }
        error("No MOEX last trade for $ticker")
    }

    internal data class Candle(val begin: LocalDateTime, val end: LocalDateTime, val close: Double)

    private fun column(table: JSONObject, name: String): Int {
        val columns = table.getJSONArray("columns")
        return (0 until columns.length()).firstOrNull { columns.optString(it).equals(name, true) }
            ?: error("Missing MOEX column $name")
    }

    internal fun parsePage(json: String): Pair<Int, List<Candle>> {
        val table = JSONObject(json).getJSONObject("candles")
        val begin = column(table, "begin")
        val end = column(table, "end")
        val close = column(table, "close")
        val rows = table.getJSONArray("data")
        val candles = (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONArray(i) ?: return@mapNotNull null
            val price = row.optDouble(close)
            if (!price.isFinite() || price <= 0) return@mapNotNull null
            try {
                Candle(LocalDateTime.parse(row.optString(begin), timestamp),
                    LocalDateTime.parse(row.optString(end), timestamp), price)
            } catch (_: java.time.format.DateTimeParseException) { null }
        }
        return rows.length() to candles
    }

    internal fun series(candles: List<Candle>, cutoff: LocalDateTime, end: LocalDateTime): RateSeries {
        val ordered = candles.distinctBy { it.begin }.sortedBy { it.begin }
        val reference = ordered.lastOrNull { !it.end.isAfter(cutoff) }?.close
        val values = listOfNotNull(reference) + ordered.filter {
            it.end.isAfter(cutoff) && !it.begin.isAfter(end)
        }.map { it.close }
        return RateSeries(values, reference)
    }

    fun history(instrument: RateInstrument, period: RatePeriod): RateSeries {
        val end = LocalDateTime.now(moscow)
        val cutoff = end.minusDays(period.days)
        // Include prior trading sessions for a baseline on weekends and holidays.
        // For an intraday graph the extra 14 days can require multiple ISS pages.
        val from = cutoff.toLocalDate().minusDays(14)
        val url = endpoint(instrument) + "/candles.json?iss.meta=off&iss.only=candles&candles.columns=begin,end,close" +
            "&from=$from&till=${end.toLocalDate()}&interval=${interval(period)}"
        val candles = mutableListOf<Candle>()
        var offset = 0
        repeat(30) {
            val (count, page) = parsePage(RatesHttp.get("$url&start=$offset", 6000, 8000))
            if (count == 0) {
                val result = series(candles, cutoff, end)
                check(result.values.isNotEmpty()) { "No MOEX candles" }
                return result
            }
            val priorLast = candles.lastOrNull()?.begin
            check(page.isEmpty() || priorLast == null || page.any { it.begin.isAfter(priorLast) }) {
                "MOEX candle pagination did not advance"
            }
            candles.addAll(page)
            offset += count
        }
        error("MOEX candle page limit exceeded")
    }
}
