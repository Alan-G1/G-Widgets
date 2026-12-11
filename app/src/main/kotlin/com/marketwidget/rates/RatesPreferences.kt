package com.marketwidget.rates

import android.content.Context
import android.content.SharedPreferences
import android.appwidget.AppWidgetManager
import android.content.ComponentName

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

    fun referenceMaxAgeMs(instrument: RateInstrument): Long =
        if (this == CBR && instrument.cbrId != null) 12 * 60 * 60_000L else 2 * 60 * 60_000L
}

internal data class RateSeries(val values: List<Double>, val reference: Double?, val timestamps: List<Long> = emptyList()) {
    init { require(timestamps.isEmpty() || timestamps.size == values.size) }
}

internal data class RatesConfig(val visible: List<RateInstrument>, val period: RatePeriod, val source: FiatSource)
internal data class RatesRequest(val instrument: RateInstrument, val source: FiatSource, val period: RatePeriod) {
    val quoteKey get() = source.quoteKey(instrument)
    val historyKey get() = period.cacheKey(instrument, source)
}

internal fun ratesRequests(configs: List<RatesConfig>): List<RatesRequest> =
    configs.flatMap { config -> config.visible.map { RatesRequest(it, config.source, config.period) } }
        .distinctBy { it.historyKey }

internal object RatesPreferences {
    private const val ORDER = "instrument_order_v1"
    private const val PERIOD = "chart_period_v1"
    private const val SOURCE = "fiat_source_v1"
    private const val DEFAULTS_VERSION = "rates_defaults_v2"
    private const val FOUR_ASSET_DEFAULTS_VERSION = "rates_defaults_v3"
    internal val defaultSelection = listOf(RateInstrument.BTC, RateInstrument.ETH, RateInstrument.GRAM, RateInstrument.XAUT)

    fun decodeOrder(raw: String?): List<RateInstrument> {
        if (raw.isNullOrBlank()) return defaultSelection + RateInstrument.entries.filterNot { it in defaultSelection }
        val known = RateInstrument.entries.associateBy { it.quoteKey }
        val saved = raw.orEmpty().split(',').mapNotNull { known[it] }.distinct()
        val order = (saved + RateInstrument.entries.filterNot { it in saved }).toMutableList()
        if (RateInstrument.XAUT !in saved) {
            order.remove(RateInstrument.XAUT)
            order.add(order.indexOfLast { it.cbrId != null } + 1, RateInstrument.XAUT)
        }
        return order
    }

    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, RatesWidgetProvider::class.java))

    private fun local(context: Context, id: Int): SharedPreferences =
        context.applicationContext.getSharedPreferences("rates_widget_$id", Context.MODE_PRIVATE)

    // Snapshot the legacy defaults once, before any individual settings are edited.
    @Synchronized fun prefs(context: Context, id: Int? = null): SharedPreferences {
        val defaults = RatesStore.prefs(context)
        if (!defaults.getBoolean(DEFAULTS_VERSION, false)) {
            val legacy = RateInstrument.entries.any { defaults.contains(it.showKey) } || defaults.contains(ORDER)
            val edit = defaults.edit().putBoolean(DEFAULTS_VERSION, true)
            if (!defaults.contains(ORDER)) edit.putString(ORDER,
                (if (legacy) RateInstrument.entries.toList() else decodeOrder(null)).joinToString(",") { it.quoteKey })
            for (instrument in RateInstrument.entries) if (!defaults.contains(instrument.showKey))
                edit.putBoolean(instrument.showKey, if (legacy) instrument.legacyDefaultVisible else instrument.defaultVisible)
            edit.apply()
        }
        if (!defaults.getBoolean(FOUR_ASSET_DEFAULTS_VERSION, false)) {
            // Previous releases copied the old factory selection into the new
            // widget template. Upgrade only that recognizable legacy preset,
            // not a different user selection or a customized order.
            val legacySelection = RateInstrument.entries.all {
                defaults.getBoolean(it.showKey, it.defaultVisible) == it.legacyDefaultVisible
            }
            val legacyOrder = decodeOrder(defaults.getString(ORDER, null)) == RateInstrument.entries.toList()
            val edit = defaults.edit().putBoolean(FOUR_ASSET_DEFAULTS_VERSION, true)
            if (legacySelection && legacyOrder) {
                edit.putString(ORDER, decodeOrder(null).joinToString(",") { it.quoteKey })
                RateInstrument.entries.forEach { edit.putBoolean(it.showKey, it.defaultVisible) }
            }
            // Never rewrite per-widget preferences, chart periods, sources or
            // cached quote/history data. The migration runs only once.
            edit.apply()
        }
        if (id == null) return defaults
        val target = local(context, id)
        if (!target.getBoolean("configured_v1", false)) copySettings(defaults, target)
        else if (!target.contains(ORDER)) target.edit().putString(ORDER,
            RateInstrument.entries.joinToString(",") { it.quoteKey }).apply()
        return target
    }

    private fun copySettings(from: SharedPreferences, to: SharedPreferences) {
        val edit = to.edit().clear().putBoolean("configured_v1", true)
        for (key in listOf(ORDER, PERIOD, SOURCE)) from.getString(key, null)?.let { edit.putString(key, it) }
        for (instrument in RateInstrument.entries)
            edit.putBoolean(instrument.showKey, from.getBoolean(instrument.showKey, instrument.defaultVisible))
        edit.apply()
    }

    @Synchronized fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
        oldIds.zip(newIds).filter { (old, new) -> old != new }.forEach { (old, new) ->
            copySettings(prefs(context, old), local(context, new))
        }
        oldIds.filter { it !in newIds }.forEach { delete(context, it) }
    }

    fun delete(context: Context, id: Int) { context.applicationContext.deleteSharedPreferences("rates_widget_$id") }

    fun config(context: Context, id: Int? = null) =
        RatesConfig(visible(context, id), period(context, id), source(context, id))

    fun order(context: Context, id: Int? = null) = decodeOrder(prefs(context, id).getString(ORDER, null))
    fun visible(context: Context, id: Int? = null): List<RateInstrument> {
        val prefs = prefs(context, id)
        return order(context, id).filter { prefs.getBoolean(it.showKey, it.defaultVisible) }
    }
    fun saveOrder(context: Context, order: List<RateInstrument>, id: Int? = null) {
        require(order.size == RateInstrument.entries.size && order.toSet().size == order.size)
        prefs(context, id).edit().putString(ORDER, order.joinToString(",") { it.quoteKey }).apply()
    }
    fun source(context: Context, id: Int? = null): FiatSource {
        val raw = prefs(context, id).getString(SOURCE, null)
        return FiatSource.entries.find { it.name == raw } ?: FiatSource.CBR
    }
    fun saveSource(context: Context, source: FiatSource, id: Int? = null) {
        prefs(context, id).edit().putString(SOURCE, source.name).apply()
    }
    fun period(context: Context, id: Int? = null): RatePeriod {
        val raw = prefs(context, id).getString(PERIOD, null)
        return RatePeriod.entries.find { it.name == raw } ?: RatePeriod.WEEK
    }
    fun savePeriod(context: Context, period: RatePeriod, id: Int? = null) {
        prefs(context, id).edit().putString(PERIOD, period.name).apply()
    }
}
