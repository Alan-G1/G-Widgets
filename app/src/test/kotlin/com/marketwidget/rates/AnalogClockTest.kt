package com.marketwidget.rates

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalogClockTest {
    @Test fun stableFaceKeysAndFallback() {
        assertEquals(4, AnalogFace.entries.map { it.key }.distinct().size)
        AnalogFace.entries.forEach { assertEquals(it, AnalogFace.fromKey(it.key)) }
        assertEquals(AnalogFace.NUMBERS, AnalogFace.fromKey(null))
        assertEquals(AnalogFace.NUMBERS, AnalogFace.fromKey("unknown"))
    }

    @Test fun dialStaysSquareAndBounded() {
        assertEquals(110f, AnalogClockViews.side(250f, 110f), 0f)
        assertEquals(110f, AnalogClockViews.side(110f, 250f), 0f)
        assertEquals(240f, AnalogClockViews.side(400f, 400f), 0f)
        assertEquals(120f, AnalogClockViews.side(0f, 100f), 0f)
        assertEquals(120f, AnalogClockViews.side(Float.NaN, 100f), 0f)
    }
}
