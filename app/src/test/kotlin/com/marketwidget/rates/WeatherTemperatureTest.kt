package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test

class WeatherTemperatureTest {
    @Test fun oldUnitsAlwaysMigrateToCelsius() {
        for (key in listOf(null, "celsius", "fahrenheit", "invalid"))
            assertEquals(WeatherTemperature.CELSIUS, WeatherTemperature.fromKey(key))
        assertEquals(1, WeatherTemperature.entries.size)
    }

    @Test fun celsiusCacheAndMissingData() {
        val c = WeatherTemperature.CELSIUS
        assertEquals("-16°", c.format("-16.2", null))
        assertEquals("9°", c.format("9", null))
        assertEquals("-10°", c.format(null, "-10°"))
        assertEquals("-10°C", c.format(null, "-10°", true))
        assertEquals("—°", c.format("NaN", "—°"))
        assertEquals("—°", c.format(null, null))
        assertEquals("5°", c.format("Infinity", "5°"))
        assertEquals("—°", c.format("-150", null))
        assertEquals("—°", c.format("100", null))
    }

    @Test fun layoutCoversAllValidatedCelsiusValues() {
        val c = WeatherTemperature.CELSIUS
        for (n in -990..990)
            assertTrue(c.format((n / 10.0).toString(), null) in c.layoutSamples)
        assertTrue(c.format(null, null) in c.layoutSamples)
    }
}
