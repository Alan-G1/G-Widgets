package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PulseRemoteDigitsTest {
    @Test fun atlasHasTenEqualCellsForEachWeight() {
        val context = RuntimeEnvironment.getApplication()
        for (weight in listOf(500, 700)) {
            val cells = PulseRemoteDigits.create(context, weight, Color.WHITE)
            assertEquals(10, cells.size)
            cells.forEach {
                assertEquals(PulseRemoteDigits.WIDTH, it.width)
                assertEquals(PulseRemoteDigits.HEIGHT, it.height)
                assertEquals(Bitmap.Config.ARGB_8888, it.config)
            }
        }
    }
    @Test(expected = IllegalArgumentException::class)
    fun invalidWeightIsRejected() {
        PulseRemoteDigits.create(RuntimeEnvironment.getApplication(), 400, Color.WHITE)
    }
}
