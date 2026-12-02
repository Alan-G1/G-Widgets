package com.marketwidget.rates

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalogClockTest {
    @Test fun stableFaceKeysAndFallback() {
        assertEquals(7, AnalogFace.entries.map { it.key }.distinct().size)
        AnalogFace.entries.forEach { assertEquals(it, AnalogFace.fromKey(it.key)) }
        assertEquals(AnalogFace.NUMBERS, AnalogFace.fromKey(null))
        assertEquals(AnalogFace.NUMBERS, AnalogFace.fromKey("unknown"))
    }

    @Test fun digitsAlignAtTheWindowForEveryMinuteIncludingMidnight() {
        assertEquals(listOf(3, 10, 6, 10), DigitDisc.entries.map { it.count })
        for (minute in 0 until 24 * 60) {
            val time = java.time.LocalTime.of(minute / 60, minute % 60)
            val digits = DigitDisc.entries.map { disc ->
                val active = disc.active(time)
                val aligned = (0 until disc.count).filter { disc.angle(it, active) % 360f == 0f }
                aligned.single()
            }
            assertEquals(time.hour, digits[0] * 10 + digits[1])
            assertEquals(time.minute, digits[2] * 10 + digits[3])
        }
    }

    @Test fun discsUseBoldOnlyForTheTimeWindow() {
        assertEquals(500, DiscFrame.RING_WEIGHT)
        assertEquals(700, DiscFrame.READOUT_WEIGHT)
    }

    @Test fun dialStaysSquareAndBounded() {
        assertEquals(110f, AnalogClockViews.side(250f, 110f), 0f)
        assertEquals(110f, AnalogClockViews.side(110f, 250f), 0f)
        assertEquals(240f, AnalogClockViews.side(400f, 400f), 0f)
        assertEquals(120f, AnalogClockViews.side(0f, 100f), 0f)
        assertEquals(120f, AnalogClockViews.side(Float.NaN, 100f), 0f)
    }
}
