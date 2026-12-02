package com.marketwidget.rates

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class RatesMigrationTest {
    @Test fun oldPreferenceKeysAndRowOrderArePreserved() {
        assertEquals(listOf("usd_rub", "eur_rub", "cny_rub", "gram_usdt", "mnt_usdt", "btc_usdt", "eth_usdt", "bnb_usdt", "sol_usdt"),
            RateInstrument.entries.map { it.quoteKey })
        assertEquals(listOf("show_usd", "show_eur", "show_cny", "show_gram", "show_mnt", "show_btc", "show_eth", "show_bnb", "show_sol"),
            RateInstrument.entries.map { it.showKey })
    }

    @Test fun newSpotPairsAreOptInAndHaveIndependentKeys() {
        assertEquals("BNBUSDT", RateInstrument.BNB.spotSymbol)
        assertEquals("SOLUSDT", RateInstrument.SOL.spotSymbol)
        assertEquals(listOf(RateInstrument.BNB, RateInstrument.SOL),
            RateInstrument.entries.filterNot { it.defaultVisible })
        assertEquals(9, RateInstrument.entries.map { it.quoteKey }.distinct().size)
        assertEquals(9, RateInstrument.entries.map { it.chartId }.distinct().size)
    }

    private fun currency(code: String, value: String, nominal: Int = 1) =
        "<Valute><CharCode>$code</CharCode><Value>$value</Value><Nominal>$nominal</Nominal></Valute>"

    @Test fun mirrorIsFetchedOnlyOnceForMissingOrInvalidCurrencies() {
        val primary = currency("USD", "8 000,50", 100) + currency("EUR", "0")
        val backup = currency("EUR", "92,03") + currency("CNY", "12,45")
        var requests = 0
        val snapshot = CbrRates.DailySnapshot {
            val records = if (++requests == 1) primary else backup
            "<ValCurs Date='01.12.2026'>$records</ValCurs>"
        }
        assertEquals("80.005", snapshot.rate("USD").value.toPlainString())
        assertEquals(1, requests)
        assertEquals("92.03", snapshot.rate("EUR").value.toPlainString())
        assertEquals("12.45", snapshot.rate("CNY").value.toPlainString())
        assertEquals(2, requests)
    }

    @Test fun historyPrefersPerUnitAndOrdersByDate() {
        val xml = """<ValCurs>
            <Record Date="02.12.2026"><Nominal>100</Nominal><Value>7100</Value><VunitRate>72,5</VunitRate></Record>
            <Record Date="01.12.2026"><Nominal>10</Nominal><Value>700,0</Value></Record>
            </ValCurs>"""
        assertEquals(listOf(70.0, 72.5), CbrRates.parseHistory(xml))
    }

    @Test fun candlesIgnoreInvalidRowsAndSortUniqueTimestamps() {
        val json = """{"retCode":0,"result":{"list":[
            ["120","","","","1.2"], ["105"], ["100","","","","1.0"],
            ["120","","","","1.3"], ["130","","","","2"], ["110","","","","-1"]
        ]}}"""
        assertEquals(listOf(1.0, 1.3), BybitRates.parseCandles(json, "BTCUSDT", 100, 120))
    }

    @Test fun retryIntervalsAndClockRollbackRemainCompatible() {
        val hour = 3_600_000L
        assertTrue(RatesHistory.isDue(0, 0, hour, 10))
        assertFalse(RatesHistory.isDue(100, 101, hour, hour + 100))
        assertTrue(RatesHistory.isDue(100, 101, hour, hour + 101))
        assertFalse(RatesHistory.isDue(101, 100, hour, 900_100))
        assertTrue(RatesHistory.isDue(101, 100, hour, 900_101))
        assertTrue(RatesHistory.isDue(101, 100, hour, 99))
    }

    @Test fun widgetPreservesQuotePrecisionAndMissingPlaceholder() {
        assertEquals("1,234.57 ₽", WidgetRenderer.format("1234.565", 2, " ₽", Locale.US))
        assertEquals("0.00000001", WidgetRenderer.format("0.00000001", 8, "", Locale.US))
        assertEquals("—", WidgetRenderer.format("bad", 2, " ₽", Locale.US))
    }
}
