package com.marketwidget.rates

import org.xmlpull.v1.XmlPullParserFactory
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

internal object CbrRates {
    private const val OFFICIAL = "https://www.cbr.ru/scripts/XML_daily.asp"
    private const val MIRROR = "https://www.cbr-xml-daily.ru/daily_utf8.xml"
    private const val HISTORY = "https://www.cbr.ru/scripts/XML_dynamic.asp"
    private val sourceDate = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.US)
        .withResolverStyle(ResolverStyle.STRICT)
    private val requestDate = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.US)
    private val moscow = ZoneId.of("Europe/Moscow")

    data class Rate(val date: String, val value: BigDecimal)

    // One snapshot per refresh. Download the mirror once, only if a currency needs it.
    class DailySnapshot(fetch: (String) -> String = { RatesHttp.get(it) }) {
        private val official = try { fetch(OFFICIAL) } catch (_: Exception) { null }
        private val mirror by lazy {
            try { Result.success(fetch(MIRROR)) } catch (e: Exception) { Result.failure(e) }
        }

        fun rate(code: String): Rate {
            if (official != null) {
                try { return parseDaily(official, code) } catch (_: Exception) { /* Try the mirror. */ }
            }
            return parseDaily(mirror.getOrThrow(), code)
        }
    }

    private fun parser(xml: String): XmlPullParser =
        XmlPullParserFactory.newInstance().newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(StringReader(xml))
        }

    // Both endpoints use flat records with Value and Nominal. Consume up to the
    // matching end tag so fields from adjacent currencies can never mix.
    private fun XmlPullParser.fields(): Map<String, String> {
        val recordDepth = depth
        val result = mutableMapOf<String, String>()
        while (true) {
            when (next()) {
                XmlPullParser.END_TAG -> if (depth == recordDepth) return result
                XmlPullParser.END_DOCUMENT -> error("Incomplete CBR record")
                XmlPullParser.START_TAG -> if (name in fieldNames) {
                    val field = name
                    result[field] = nextText().trim()
                }
            }
        }
    }

    private val fieldNames = setOf("CharCode", "Value", "Nominal", "VunitRate")

    internal fun perUnit(amount: String, nominal: String): BigDecimal =
        decimal(amount).divide(decimal(nominal), 8, RoundingMode.HALF_UP).stripTrailingZeros()

    private fun decimal(raw: String) = raw.replace(" ", "").replace(',', '.').toBigDecimal()

    private fun parseDaily(xml: String, code: String): Rate {
        val reader = parser(xml)
        var date = ""
        while (reader.eventType != XmlPullParser.END_DOCUMENT) {
            if (reader.eventType == XmlPullParser.START_TAG) {
                when (reader.name) {
                    "ValCurs" -> date = reader.getAttributeValue(null, "Date").orEmpty()
                    "Valute" -> {
                        val fields = reader.fields()
                        val amount = fields["Value"]
                        if (fields["CharCode"] == code && amount != null) {
                            val value = perUnit(amount, fields["Nominal"] ?: "1")
                            check(value.signum() > 0) { "Invalid CBR rate for $code" }
                            LocalDate.parse(date, sourceDate)
                            return Rate(date, value)
                        }
                    }
                }
            }
            reader.next()
        }
        error("$code valid rate not found in XML response")
    }

    fun history(latestDate: String, currencyId: String, period: RatePeriod): RateSeries {
        val end = try { LocalDate.parse(latestDate, sourceDate) }
            catch (_: java.time.format.DateTimeParseException) { LocalDate.now(moscow) }
        fun encoded(date: LocalDate) = URLEncoder.encode(date.format(requestDate), "UTF-8")
        val cutoff = end.minusDays(period.days)
        val url = "$HISTORY?date_req1=${encoded(cutoff.minusDays(14))}&date_req2=${encoded(end)}&VAL_NM_RQ=$currencyId"
        return series(parseDatedHistory(RatesHttp.get(url, 6000, 8000)), cutoff, end)
    }

    internal fun parseHistory(xml: String): List<Double> = parseDatedHistory(xml).values.toList()

    internal fun series(points: Map<LocalDate, Double>, cutoff: LocalDate, end: LocalDate): RateSeries {
        val ordered = points.toSortedMap()
        val baseline = ordered.entries.lastOrNull { !it.key.isAfter(cutoff) }
        val samples = listOfNotNull(baseline) + ordered.entries.filter { it.key.isAfter(cutoff) && !it.key.isAfter(end) }
        return RateSeries(samples.map { it.value }, baseline?.value,
            samples.map { it.key.atStartOfDay(moscow).toInstant().toEpochMilli() })
    }

    private fun parseDatedHistory(xml: String): Map<LocalDate, Double> {
        val reader = parser(xml)
        val values = sortedMapOf<LocalDate, Double>()
        while (reader.eventType != XmlPullParser.END_DOCUMENT) {
            if (reader.eventType == XmlPullParser.START_TAG && reader.name == "Record") {
                val date = reader.getAttributeValue(null, "Date")
                val fields = reader.fields()
                val unit = fields["VunitRate"]
                val amount = fields["Value"]
                val nominal = fields["Nominal"] ?: "1"
                val price = when {
                    !unit.isNullOrEmpty() -> decimal(unit)
                    !amount.isNullOrEmpty() && decimal(nominal).signum() > 0 -> perUnit(amount, nominal)
                    else -> null
                }
                if (date != null && price != null && price.signum() > 0) {
                    values[LocalDate.parse(date, sourceDate)] = price.toDouble()
                }
            }
            reader.next()
        }
        check(values.isNotEmpty()) { "No records in CBR dynamic XML" }
        return values
    }
}
