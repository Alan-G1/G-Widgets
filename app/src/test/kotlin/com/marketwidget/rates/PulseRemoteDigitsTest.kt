package com.marketwidget.rates

import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PulseRemoteDigitsTest {
    @Test fun everyRemoteDigitHasVisibleInkAndClearCellEdges() {
        for (part in PulseViews.Part.entries) {
            val strip = PulseRemoteDigits.strip(RuntimeEnvironment.getApplication(), part, Color.WHITE)
            val width = part.width / 2
            assertEquals(width * 10, strip.width)
            for (digit in 0..9) {
                var ink = 0
                for (x in 0 until width) for (y in 0 until strip.height) {
                    val alpha = Color.alpha(strip.getPixel(digit * width + x, y))
                    if (alpha > 0) ink++
                    if (x == 0 || x == width - 1 || y == 0 || y == strip.height - 1)
                        assertEquals("${part.name} $digit touches cell edge", 0, alpha)
                }
                assertTrue("${part.name} $digit is blank", ink > 0)
            }
        }
    }
}
