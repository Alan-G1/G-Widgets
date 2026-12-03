package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test

class WidgetSizingTest {
    @Test fun clockScalesInSquareAndTallWidgets() {
        val compact = WidgetSizing.clock(140f, 100f)
        val square = WidgetSizing.clock(220f, 210f)
        val tall = WidgetSizing.clock(140f, 300f)
        assertFalse(compact.tall)
        assertFalse(square.tall)
        assertTrue(tall.tall)
        assertTrue(compact.timeSp in 35f..40f)
        assertTrue(square.timeSp > compact.timeSp)
        assertTrue(tall.timeSp > compact.timeSp)
        assertTrue(tall.dateSp < tall.timeSp)
    }
    @Test fun weatherScalesIconAndTemperatureTogether() {
        val compact = WidgetSizing.weather(140f, 100f, "-4°")
        val square = WidgetSizing.weather(220f, 210f, "-4°")
        val tall = WidgetSizing.weather(140f, 300f, "-4°")
        assertFalse(compact.tall)
        assertTrue(tall.tall)
        assertTrue(square.temperatureSp > compact.temperatureSp)
        assertTrue(tall.temperatureSp > compact.temperatureSp)
        assertTrue(tall.iconDp > compact.iconDp)
    }
    @Test fun weatherSharesClassicTypographyAtTheSameSize() {
        for ((w, h) in listOf(140f to 100f, 220f to 210f)) {
            for (fontScale in listOf(1f, 1.5f)) {
                val classic = WidgetSizing.clock(w, h, fontScale)
                val weather = WidgetSizing.weather(w, h, "-4°", fontScale)
                assertTrue(weather.temperatureSp in 1f..classic.timeSp)
                assertEquals(classic.dateSp, weather.citySp, .001f)
            }
        }
        val classic = WidgetSizing.clock(140f, 100f)
        val weather = WidgetSizing.weather(140f, 100f, "-16°")
        assertTrue(weather.temperatureSp in 1f..classic.timeSp)
        val tallClock = WidgetSizing.clock(140f, 300f)
        val tallWeather = WidgetSizing.weather(140f, 300f, "-16°")
        assertEquals(tallClock.dateSp, tallWeather.citySp, .001f)
        assertTrue(tallWeather.temperatureSp in 1f..tallClock.timeSp)
    }

    @Test fun allReadingsUseSameClassicFontAndIconSize() {
        for ((w,h) in listOf(72f to 48f, 140f to 100f, 140f to 140f, 140f to 300f, 224f to 100f)) {
            for (unit in WeatherTemperature.entries) {
                val expected = WidgetSizing.weather(w, h, unit)
                assertTrue(expected.temperatureSp > 0 && expected.iconDp > 0)
                for (value in unit.layoutSamples)
                    assertEquals(value, expected, WidgetSizing.weather(w, h, value))
            }
        }
    }
    @Test fun invalidSizesAndFontScaleRemainFinite() {
        assertTrue(WidgetSizing.clock(Float.NaN, 0f, 0f).timeSp.isFinite())
        assertTrue(WidgetSizing.weather(0f, Float.NaN, "—°").temperatureSp.isFinite())
        assertTrue(WidgetSizing.clock(140f, 100f, 2f).timeSp < WidgetSizing.clock(140f, 100f).timeSp)
    }
}
