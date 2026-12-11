package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RatesOptimizationTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun freshRatesWidgetStartsWithFourAssetsInRequestedOrder() {
        val context = RuntimeEnvironment.getApplication()
        val defaults = RatesStore.prefs(context)
        defaults.edit().clear().commit()
        val id = 9081
        RatesPreferences.delete(context,id)
        try {
            assertEquals(listOf(RateInstrument.BTC,RateInstrument.ETH,RateInstrument.GRAM,RateInstrument.XAUT),
                RatesPreferences.visible(context,id))
            RatesPreferences.prefs(context,id).edit().putBoolean(RateInstrument.GRAM.showKey,false).commit()
            assertFalse(RateInstrument.GRAM in RatesPreferences.visible(context,id))
            assertTrue(RateInstrument.GRAM in RatesPreferences.visible(context))
        } finally {
            RatesPreferences.delete(context,id)
            defaults.edit().clear().commit()
        }
    }

    @Test fun legacySevenAssetTemplateIsReplacedWithoutTouchingExistingWidgets() {
        val defaults = RatesStore.prefs(context)
        val old = 9082
        val fresh = 9083
        defaults.edit().clear().commit()
        RatesPreferences.delete(context, old)
        RatesPreferences.delete(context, fresh)
        try {
            // Create an independent configured instance, then simulate an
            // upgrade from the previous release with the old global template.
            val original = RatesPreferences.prefs(context, old)
            val oldEdit = original.edit().putString("instrument_order_v1",
                RateInstrument.entries.joinToString(",") { it.quoteKey })
            val legacyEdit = defaults.edit().remove("rates_defaults_v3")
                .putBoolean("rates_defaults_v2", true)
                .putString("instrument_order_v1", RateInstrument.entries.joinToString(",") { it.quoteKey })
                .putString("chart_period_v1", RatePeriod.MONTH.name)
                .putString("fiat_source_v1", FiatSource.MOEX.name)
                .putString(RateInstrument.BTC.quoteKey, "123")
            for (instrument in RateInstrument.entries) {
                oldEdit.putBoolean(instrument.showKey, instrument.legacyDefaultVisible)
                legacyEdit.putBoolean(instrument.showKey, instrument.legacyDefaultVisible)
            }
            oldEdit.commit()
            legacyEdit.commit()
            assertEquals(RateInstrument.entries.filter { it.legacyDefaultVisible },
                RatesPreferences.visible(context, old))
            assertEquals(RatesPreferences.defaultSelection, RatesPreferences.visible(context, fresh))
            assertEquals(RatePeriod.MONTH, RatesPreferences.period(context, fresh))
            assertEquals(FiatSource.MOEX, RatesPreferences.source(context, fresh))
            assertEquals("123", defaults.getString(RateInstrument.BTC.quoteKey, null))
            // A later explicit edit of the new-widget template must survive.
            defaults.edit().putBoolean(RateInstrument.USD.showKey, true).commit()
            assertTrue(RateInstrument.USD in RatesPreferences.visible(context))
            assertFalse(RateInstrument.USD in RatesPreferences.visible(context, fresh))
        } finally {
            RatesPreferences.delete(context, old)
            RatesPreferences.delete(context, fresh)
            defaults.edit().clear().commit()
        }
    }

    @Test fun migrationPreservesNonFactorySelectionsAndOrders() {
        val defaults = RatesStore.prefs(context)
        val id = 9084
        try {
            for (customOrder in listOf(false, true)) {
                defaults.edit().clear().commit()
                RatesPreferences.delete(context, id)
                val order = if (customOrder) RateInstrument.entries.reversed() else RateInstrument.entries.toList()
                val edit = defaults.edit().putBoolean("rates_defaults_v2", true)
                    .putString("instrument_order_v1", order.joinToString(",") { it.quoteKey })
                val selection = if (customOrder) RateInstrument.entries.filter { it.legacyDefaultVisible }
                    else listOf(RateInstrument.ETH, RateInstrument.XAUT)
                for (instrument in RateInstrument.entries) edit.putBoolean(instrument.showKey, instrument in selection)
                edit.commit()
                assertEquals(order.filter { it in selection }, RatesPreferences.visible(context, id))
            }
        } finally {
            RatesPreferences.delete(context, id)
            defaults.edit().clear().commit()
        }
    }

    @Test fun widgetSettingsMigrateAndRemainIndependent() {
        val first = 401
        val second = 402
        val defaults = RatesStore.prefs(context)
        defaults.edit().clear().commit()
        RatesPreferences.delete(context, first)
        RatesPreferences.delete(context, second)
        try {
            RatesPreferences.saveSource(context, FiatSource.MOEX)
            RatesPreferences.savePeriod(context, RatePeriod.MONTH)
            defaults.edit().putBoolean(RateInstrument.BTC.showKey, false).commit()
            assertEquals(RatePeriod.MONTH, RatesPreferences.period(context, first))
            assertEquals(FiatSource.MOEX, RatesPreferences.source(context, first))
            assertFalse(RateInstrument.BTC in RatesPreferences.visible(context, first))
            RatesPreferences.savePeriod(context, RatePeriod.DAY, first)
            RatesPreferences.saveSource(context, FiatSource.CBR, first)
            RatesPreferences.prefs(context, first).edit().putBoolean(RateInstrument.BTC.showKey, true).commit()
            assertEquals(RatePeriod.MONTH, RatesPreferences.period(context, second))
            assertEquals(FiatSource.MOEX, RatesPreferences.source(context, second))
            assertFalse(RateInstrument.BTC in RatesPreferences.visible(context, second))
            assertTrue(RateInstrument.BTC in RatesPreferences.visible(context, first))
            assertEquals(RatePeriod.MONTH, RatesPreferences.period(context))
        } finally {
            RatesPreferences.delete(context, first)
            RatesPreferences.delete(context, second)
            defaults.edit().clear().commit()
        }
    }

    @Test fun sharedRequestsDeduplicateCryptoButKeepFiatSourcesAndPeriods() {
        val selection = listOf(RateInstrument.USD, RateInstrument.BTC)
        val requests = ratesRequests(listOf(
            RatesConfig(selection, RatePeriod.DAY, FiatSource.CBR),
            RatesConfig(selection, RatePeriod.DAY, FiatSource.MOEX),
            RatesConfig(listOf(RateInstrument.BTC), RatePeriod.WEEK, FiatSource.CBR)
        ))
        assertEquals(4, requests.size)
        assertEquals(3, requests.distinctBy { it.quoteKey }.size)
        assertEquals(2, requests.count { it.instrument == RateInstrument.BTC })
    }

    @Test fun batchOnlyFallsBackForMissingSymbols() {
        val urls = mutableListOf<String>()
        val prices = BybitRates.prices(setOf("BTCUSDT", "ETHUSDT")) { url ->
            urls += url
            if (urls.size == 1) """{"retCode":0,"result":{"list":[{"symbol":"BTCUSDT","lastPrice":"100.00"},{"symbol":"ETHUSDT","lastPrice":"0"},{"symbol":"SOLUSDT","lastPrice":"50"}]}}"""
            else """{"retCode":0,"result":{"list":[{"symbol":"BTCUSDT","lastPrice":"99"},{"symbol":"ETHUSDT","lastPrice":"20"}]}}"""
        }
        assertEquals(mapOf("BTCUSDT" to "100", "ETHUSDT" to "20"), prices)
        assertEquals(listOf("https://api.bybit.com/v5/market/tickers?category=spot",
            "https://api.bytick.com/v5/market/tickers?category=spot"), urls)
        var calls = 0
        val complete = BybitRates.prices(setOf("BTCUSDT", "ETHUSDT")) {
            calls++
            """{"retCode":0,"result":{"list":[{"symbol":"BTCUSDT","lastPrice":"100"},{"symbol":"ETHUSDT","lastPrice":"20"}]}}"""
        }
        assertEquals(2, complete.size)
        assertEquals(1, calls)
    }

    @Test fun cacheKeepsRealTimestampsAndLegacyValues() {
        val prefs = RatesStore.prefs(context)
        prefs.edit().clear().commit()
        try {
            val key = RatePeriod.WEEK.cacheKey(RateInstrument.BTC)
            RatesHistory.replaceValues(context, key, RateSeries(listOf(100.0, 110.0, 120.0), 100.0,
                listOf(1000L, 2000L, 5000L)))
            val chart = RatesHistory.chart(context, key)
            assertEquals(listOf(1000L, 2000L, 5000L), chart.timestamps)
            assertEquals(listOf(0f, .25f, 1f), chartFractions(chart.values.size, chart.timestamps))
            RatesHistory.replaceValues(context, key, RateSeries(listOf(100.0, 110.0, 120.0), 100.0))
            assertTrue(RatesHistory.chart(context, key).timestamps.isEmpty())
            assertEquals(listOf(0f, .5f, 1f), chartFractions(3, emptyList()))
            val editor = prefs.edit()
            RatesStore.recordQuote(editor, RateInstrument.BTC, "120")
            editor.commit()
            val now = System.currentTimeMillis()
            assertTrue(RatesStore.quoteRecentlyFetched(prefs, RateInstrument.BTC.quoteKey, now))
            assertFalse(RatesStore.quoteRecentlyFetched(prefs, RateInstrument.BTC.quoteKey, now + 120_000L))
        } finally {
            prefs.edit().clear().commit()
        }
    }
}
