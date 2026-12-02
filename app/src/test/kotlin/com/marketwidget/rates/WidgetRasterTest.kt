package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test

class WidgetRasterTest {
    @Test fun normalDiscsUsePhysicalPixels() {
        val budget = WidgetRaster.budgetPixels(1080, 2400)
        assertEquals(600, WidgetRaster.discPixels(200f, 3f, budget))
        assertEquals(300, WidgetRaster.discPixels(100f, 3f, budget))
    }
    @Test fun largeDiscsRespectConservativeBudget() {
        val budget = WidgetRaster.budgetPixels(720, 1280)
        val pixels = WidgetRaster.discPixels(240f, 4f, budget)
        assertTrue(pixels < 960)
        assertTrue(5L * pixels * pixels <= budget)
    }
    @Test fun textUsesNativeResolutionUnlessBudgetRequiresDownsampling() {
        assertEquals(3f, WidgetRaster.fitScale(3f, 400, 60, 100000), .0001f)
        assertEquals(1.5f, WidgetRaster.fitScale(3f, 400, 60, 6000), .0001f)
        assertEquals(4f, WidgetRaster.fitScale(4f, 100, 100, 10000), .0001f)
    }
}
