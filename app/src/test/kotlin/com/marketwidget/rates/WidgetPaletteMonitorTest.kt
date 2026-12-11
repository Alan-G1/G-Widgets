package com.marketwidget.rates

import android.content.res.Configuration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetPaletteMonitorTest {
    @Test fun signatureChangesOnlyForPaletteOrNightMode() {
        val light = Configuration.UI_MODE_NIGHT_NO
        val dark = Configuration.UI_MODE_NIGHT_YES
        val colors = intArrayOf(0xff112233.toInt(), 0xff445566.toInt())
        val first = WidgetPaletteMonitor.signature(light, colors)
        assertEquals(first, WidgetPaletteMonitor.signature(light or Configuration.UI_MODE_TYPE_NORMAL, colors.copyOf()))
        assertNotEquals(first, WidgetPaletteMonitor.signature(dark, colors))
        assertNotEquals(first, WidgetPaletteMonitor.signature(light, intArrayOf(colors[0], 0xff778899.toInt())))
    }
}
