package com.marketwidget.rates

import android.content.Context

internal enum class RatePeriod(val days: Long, val interval: String, val candleMinutes: Long, val label: Int) {
    DAY(1, "15", 15, R.string.rates_period_day),
    WEEK(7, "60", 60, R.string.rates_period_week),
    MONTH(30, "240", 240, R.string.rates_period_month),
    QUARTER(90, "720", 720, R.string.rates_period_quarter),
    YEAR(365, "D", 1440, R.string.rates_period_year);

    val durationMs get() = days * 86_400_000L
    val candleMs get() = candleMinutes * 60_000L
    fun cacheKey(instrument: RateInstrument, source: FiatSource = FiatSource.CBR) = "${source.quoteKey(instrument)}_period_${name.lowercase(java.util.Locale.ROOT)}"
}

internal enum class FiatSource(val label: Int, val header: Int) {
    CBR(R.string.rates_source_cbr, R.string.rates_sources),
    MOEX(R.string.rates_source_moex, R.string.rates_sources_moex);

    fun quoteKey(instrument: RateInstrument): String =
        if (this == MOEX && instrument.cbrId != null) "moex_" + instrument.quoteKey else instrument.quoteKey
}

internal data class RateSeries(val values: List<Double>, val reference: Double?)

internal object RatesPreferences {
    private const val ORDER = "instrument_order_v1"
    private const val PERIOD = "chart_period_v1"
    private const val SOURCE = "fiat_source_v1"

    fun decodeOrder(raw: String?): List<RateInstrument> {
        val known = RateInstrument.entries.associateBy { it.quoteKey }
        val saved = raw.orEmpty().split(',').mapNotNull { known[it] }.distinct()
        return saved + RateInstrument.entries.filterNot { it in saved }
    }

    fun order(context: Context) = decodeOrder(RatesStore.prefs(context).getString(ORDER, null))
    fun visible(context: Context): List<RateInstrument> {
        val prefs = RatesStore.prefs(context)
        return order(context).filter { prefs.getBoolean(it.showKey, it.defaultVisible) }
    }
    fun saveOrder(context: Context, order: List<RateInstrument>) {
        require(order.size == RateInstrument.entries.size && order.toSet().size == order.size)
        RatesStore.prefs(context).edit().putString(ORDER, order.joinToString(",") { it.quoteKey }).apply()
    }
    fun source(context: Context): FiatSource {
        val raw = RatesStore.prefs(context).getString(SOURCE, null)
        return FiatSource.entries.find { it.name == raw } ?: FiatSource.CBR
    }
    fun saveSource(context: Context, source: FiatSource) {
        RatesStore.prefs(context).edit().putString(SOURCE, source.name).apply()
    }
    fun period(context: Context): RatePeriod {
        val raw = RatesStore.prefs(context).getString(PERIOD, null)
        return RatePeriod.entries.find { it.name == raw } ?: RatePeriod.WEEK
    }
    fun savePeriod(context: Context, period: RatePeriod) {
        RatesStore.prefs(context).edit().putString(PERIOD, period.name).apply()
    }
}
