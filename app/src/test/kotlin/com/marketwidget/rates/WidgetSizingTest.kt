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
    @Test fun longerTemperatureFitsWithinWidth() {
        val short = WidgetSizing.weather(140f, 100f, "4°")
        val long = WidgetSizing.weather(140f, 100f, "-40°*")
        assertTrue(long.temperatureSp < short.temperatureSp)
        assertTrue(long.temperatureSp > 0)
    }
    @Test fun invalidSizesAndFontScaleRemainFinite() {
        assertTrue(WidgetSizing.clock(Float.NaN, 0f, 0f).timeSp.isFinite())
        assertTrue(WidgetSizing.weather(0f, Float.NaN, "—°").temperatureSp.isFinite())
        assertTrue(WidgetSizing.clock(140f, 100f, 2f).timeSp < WidgetSizing.clock(140f, 100f).timeSp)
    }
}
