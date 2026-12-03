package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test

class WeatherTemperatureTest {
    @Test fun defaultsAndKeys() {
        assertEquals(WeatherTemperature.CELSIUS, WeatherTemperature.fromKey(null))
        assertEquals(WeatherTemperature.CELSIUS, WeatherTemperature.fromKey("invalid"))
        assertEquals(WeatherTemperature.FAHRENHEIT, WeatherTemperature.fromKey("fahrenheit"))
    }
    @Test fun conversionUsesUnroundedCelsius() {
        val f = WeatherTemperature.FAHRENHEIT
        assertEquals("32°F", f.format("0", null))
        assertEquals("212°F", f.format("100", null))
        assertEquals("-40°F", f.format("-40", null))
        assertEquals("33°F", f.format("0.4", "0°"))
        assertEquals("31°F", f.format("-0.4", "0°"))
    }
    @Test fun legacyAndMissingData() {
        assertEquals("14°F", WeatherTemperature.FAHRENHEIT.format(null, "-10°"))
        assertEquals("-10°", WeatherTemperature.CELSIUS.format(null, "-10°"))
        assertEquals("-10°C", WeatherTemperature.CELSIUS.format(null, "-10°", true))
        assertEquals("—°F", WeatherTemperature.FAHRENHEIT.format("NaN", "—°"))
        assertEquals("—°", WeatherTemperature.CELSIUS.format(null, null))
        assertEquals("41°F", WeatherTemperature.FAHRENHEIT.format("Infinity", "5°"))
    }
    @Test fun layoutRangeCoversEverySupportedFormattedIntegerAndPlaceholder() {
        for (unit in WeatherTemperature.entries) {
            for (n in -1500..1000)
                assertTrue(unit.format((n / 10.0).toString(), null) in unit.layoutSamples)
            assertTrue(unit.format(null, null) in unit.layoutSamples)
        }
    }
}
