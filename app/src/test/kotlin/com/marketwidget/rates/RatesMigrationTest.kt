package com.marketwidget.rates

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class RatesMigrationTest {
    @Test fun oldPreferenceKeysAndRowOrderArePreserved() {
        assertEquals(listOf("usd_rub", "eur_rub", "cny_rub", "xaut_usdt", "gram_usdt", "mnt_usdt", "btc_usdt", "eth_usdt", "bnb_usdt", "sol_usdt", "trx_usdt", "xrp_usdt", "doge_usdt"),
            RateInstrument.entries.map { it.quoteKey })
        assertEquals(listOf("show_usd", "show_eur", "show_cny", "show_xaut", "show_gram", "show_mnt", "show_btc", "show_eth", "show_bnb", "show_sol", "show_trx", "show_xrp", "show_doge"),
            RateInstrument.entries.map { it.showKey })
    }

    @Test fun defaultSpotPairsAndIndependentKeys() {
        assertEquals("BNBUSDT", RateInstrument.BNB.spotSymbol)
        assertEquals("SOLUSDT", RateInstrument.SOL.spotSymbol)
        assertEquals("TRXUSDT", RateInstrument.TRX.spotSymbol)
        assertEquals("XAUTUSDT", RateInstrument.XAUT.spotSymbol)
        assertEquals("DOGEUSDT", RateInstrument.DOGE.spotSymbol)
        assertEquals("XRPUSDT", RateInstrument.XRP.spotSymbol)
        assertEquals(setOf(RateInstrument.BTC, RateInstrument.ETH, RateInstrument.GRAM, RateInstrument.XAUT),
            RateInstrument.entries.filter { it.defaultVisible }.toSet())
        assertEquals(listOf(RateInstrument.BTC, RateInstrument.ETH, RateInstrument.GRAM, RateInstrument.XAUT),
            RatesPreferences.decodeOrder(null).take(4))
        assertEquals(13, RateInstrument.entries.map { it.quoteKey }.distinct().size)
        assertEquals(13, RateInstrument.entries.map { it.chartId }.distinct().size)
    }

    @Test fun orderMigrationKeepsUnknownAndDuplicateKeysSafe() {
        val result = RatesPreferences.decodeOrder("eth_usdt,usd_rub,eth_usdt,unknown")
        assertEquals(listOf(RateInstrument.ETH, RateInstrument.USD), result.take(2))
        assertEquals(RateInstrument.entries.toSet(), result.toSet())
        assertEquals(13, result.size)
    }

    @Test fun periodsFitWithinBybitLimitAndCachesAreSeparate() {
        for (period in RatePeriod.entries) assertTrue(period.durationMs / period.candleMs + 3 <= 1000)
        assertEquals(5, RatePeriod.entries.map { it.cacheKey(RateInstrument.ETH) }.distinct().size)
        assertEquals(365L, RatePeriod.YEAR.days)
    }

    @Test fun changeUsesValidReferenceOnly() {
        assertEquals(10.0, RateBadge.change(110.0, 100.0)!!, 0.00001)
        assertEquals(-10.0, RateBadge.change(90.0, 100.0)!!, 0.00001)
        assertNull(RateBadge.change(90.0, null))
        assertNull(RateBadge.change(90.0, 0.0))
        assertNull(RateBadge.change(Double.NaN, 1.0))
    }

    @Test fun bybitTickerFallsBackToMirrorOnlyOnFailure() {
        val urls = mutableListOf<String>()
        val payload = """{"retCode":0,"result":{"list":[{"lastPrice":"123.4500"}]}}"""
        assertEquals("123.45", BybitRates.price("BTCUSDT") { url ->
            urls += url
            if (url.startsWith("https://api.bybit.com")) throw java.net.SocketTimeoutException()
            payload
        })
        assertEquals(listOf("https://api.bybit.com", "https://api.bytick.com"), urls.map { it.substringBefore("/v5/") })
        urls.clear()
        assertEquals("123.45", BybitRates.price("BTCUSDT") { url -> urls += url; payload })
        assertEquals(1, urls.size)
        assertTrue(urls.single().startsWith("https://api.bybit.com"))
    }

    @Test fun bybitReferenceIsLastClosedCandleBeforeCutoff() {
        val json = """{"retCode":0,"result":{"list":[
            ["80","","","","100"], ["90","","","","110"], ["100","","","","120"], ["110","","","","130"]
        ]}}"""
        val series = BybitRates.parseSeries(json, "ETHUSDT", 105, 115, 10)
        assertEquals(110.0, series.reference!!, 0.0)
        assertEquals(listOf(110.0, 120.0, 130.0), series.values)
        assertNull(BybitRates.parseSeries(json, "ETHUSDT", 75, 115, 10).reference)
    }

    @Test fun cbrReferenceUsesMostRecentOfficialRateBeforeCutoff() {
        val friday = java.time.LocalDate.of(2026, 11, 27)
        val monday = friday.plusDays(3)
        val result = CbrRates.series(mapOf(friday to 80.0, monday to 82.0), monday.minusDays(1), monday)
        assertEquals(80.0, result.reference!!, 0.0)
        assertEquals(listOf(80.0, 82.0), result.values)
    }

    @Test fun moexUsesSeparateFiatKeysButSharedCryptoCache() {
        assertEquals("moex_usd_rub", FiatSource.MOEX.quoteKey(RateInstrument.USD))
        assertEquals("usd_rub", FiatSource.CBR.quoteKey(RateInstrument.USD))
        assertNotEquals(RatePeriod.WEEK.cacheKey(RateInstrument.USD, FiatSource.CBR),
            RatePeriod.WEEK.cacheKey(RateInstrument.USD, FiatSource.MOEX))
        assertEquals(RatePeriod.WEEK.cacheKey(RateInstrument.ETH, FiatSource.CBR),
            RatePeriod.WEEK.cacheKey(RateInstrument.ETH, FiatSource.MOEX))
        assertEquals(20L, RefreshScheduler.REFRESH_MINUTES)
    }

    @Test fun moexParsesMarketdataByColumnNameAndDoesNotUseSettlementPrice() {
        val json = """{"marketdata":{"columns":["LAST","SECID","SETTLEPRICE"],"data":[[89.84,"EURRUBF",90.57]]}}"""
        assertEquals("89.84", MoexRates.parsePrice(json, "EURRUBF"))
        assertEquals("USDRUBF", MoexRates.ticker(RateInstrument.USD))
        assertEquals("CNYRUB_TOM", MoexRates.ticker(RateInstrument.CNY))
        assertEquals(10, MoexRates.interval(RatePeriod.DAY))
        assertEquals(24, MoexRates.interval(RatePeriod.YEAR))
    }

    @Test fun moexCandleReferenceCrossesWeekendWithoutInventingTrades() {
        val json = """{"candles":{"columns":["close","end","begin"],"data":[
            [82.0,"2026-11-27 23:59:59","2026-11-27 23:00:00"],
            [83.0,"2026-11-30 07:59:59","2026-11-30 07:00:00"]
        ]}}"""
        val (count, candles) = MoexRates.parsePage(json)
        assertEquals(2, count)
        val result = MoexRates.series(candles, java.time.LocalDateTime.parse("2026-11-29T08:00:00"),
            java.time.LocalDateTime.parse("2026-11-30T08:00:00"))
        assertEquals(82.0, result.reference!!, 0.0)
        assertEquals(listOf(82.0, 83.0), result.values)
    }

    @Test fun moexUsesFullBrowserVerifiedEndpoints() {
        assertEquals("https://iss.moex.com/iss/engines/futures/markets/forts/boards/RFUD/securities/USDRUBF.json?iss.meta=off",
            MoexRates.quoteUrl(RateInstrument.USD))
        assertEquals("https://iss.moex.com/iss/engines/currency/markets/selt/boards/CETS/securities/CNYRUB_TOM.json?iss.meta=off",
            MoexRates.quoteUrl(RateInstrument.CNY))
        val json = """{"securities":{"columns":["SECID","PREVSETTLEPRICE"],"data":[["EURRUBF",90.57]]},
            "marketdata":{"columns":["SECID","BOARDID","BID","OFFER","SPREAD","OPEN","HIGH","LOW","LAST","QUANTITY","LASTCHANGE"],
            "data":[["EURRUBF","RFUD",89.84,89.86,0.02,90.15,90.48,89.72,89.84,47,-0.03]]}}"""
        assertEquals("89.84", MoexRates.parsePrice(json, "EURRUBF"))
        val yuan = """{"marketdata":{"columns":["HIGH","LOW","OPEN","LAST","SECID"],"data":[[12.462,12.3865,12.4355,12.4115,"CNYRUB_TOM"]]}}"""
        assertEquals("12.4115", MoexRates.parsePrice(yuan, "CNYRUB_TOM"))
    }

    @Test fun moexDiagnosticsIdentifyNetworkAndDataErrors() {
        assertEquals("DNS", MoexDiagnostics.errorCode(java.net.UnknownHostException()))
        assertEquals("TIMEOUT", MoexDiagnostics.errorCode(java.net.SocketTimeoutException()))
        assertEquals("TLS", MoexDiagnostics.errorCode(javax.net.ssl.SSLException("handshake")))
        assertEquals("HTTP 403", MoexDiagnostics.errorCode(IllegalStateException("HTTP 403")))
        assertEquals("NO_LAST", MoexDiagnostics.errorCode(IllegalStateException("No MOEX last trade for USDRUBF")))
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
