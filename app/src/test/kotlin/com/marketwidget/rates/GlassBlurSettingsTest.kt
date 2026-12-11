package com.marketwidget.rates

import org.junit.Assert.assertEquals
import org.junit.Test

class GlassBlurSettingsTest {
    @Test fun defaultMatchesPreviousFourPassBlur() {
        assertEquals(4, GlassBlurSettings.DEFAULT_STEPS)
        assertEquals(20, GlassBlurSettings.MAX_STEPS)
    }

    @Test fun clearGlassRetainsFullSamplingResolution() {
        assertEquals(1, ClockGlassImage.sampleDivisor(0))
        for (step in 1..GlassBlurSettings.MAX_STEPS) {
            assertEquals(6, ClockGlassImage.sampleDivisor(step))
        }
    }

    @Test fun everySliderStepIsPreservedAndInvalidValuesClamped() {
        for (step in 0..20) assertEquals(step, GlassBlurSettings.normalize(step))
        assertEquals(0, GlassBlurSettings.normalize(-1))
        assertEquals(20, GlassBlurSettings.normalize(21))
    }
}
