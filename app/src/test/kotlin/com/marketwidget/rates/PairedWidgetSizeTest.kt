package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class PairedWidgetSizeTest {
    @Test fun clockAndWeatherShareProviderSizeContract() {
        val res = RuntimeEnvironment.getApplication().resources
        val ns = "http://schemas.android.com/apk/res/android"
        for (layout in listOf(R.xml.clock_widget_info, R.xml.weather_widget_info)) {
            val parser = res.getXml(layout)
            try {
                while (parser.eventType != XmlPullParser.START_TAG &&
                    parser.eventType != XmlPullParser.END_DOCUMENT) parser.next()
                assertEquals("appwidget-provider", parser.name)
                assertEquals(2, parser.getAttributeIntValue(ns, "targetCellWidth", -1))
                assertEquals(1, parser.getAttributeIntValue(ns, "targetCellHeight", -1))
                for ((name, resource) in listOf(
                    "minWidth" to R.dimen.paired_widget_default_width,
                    "minHeight" to R.dimen.paired_widget_default_height,
                    "minResizeWidth" to R.dimen.paired_widget_min_width,
                    "minResizeHeight" to R.dimen.paired_widget_min_height
                )) assertEquals(name, resource, parser.getAttributeResourceValue(ns, name, 0))
                assertEquals(3, parser.getAttributeIntValue(ns, "resizeMode", 0))
                assertNull(parser.getAttributeValue(ns, "maxResizeWidth"))
                assertNull(parser.getAttributeValue(ns, "maxResizeHeight"))
            } finally { parser.close() }
        }
        assertEquals(72f, res.getDimension(R.dimen.paired_widget_default_width), .01f)
        assertEquals(48f, res.getDimension(R.dimen.paired_widget_default_height), .01f)
        assertEquals(72f, res.getDimension(R.dimen.paired_widget_min_width), .01f)
        assertEquals(48f, res.getDimension(R.dimen.paired_widget_min_height), .01f)
    }

    @Test fun discsHaveIndependentSquareDefaultWithoutChangingPairedProviders() {
        val res = RuntimeEnvironment.getApplication().resources
        val ns = "http://schemas.android.com/apk/res/android"
        val parser = res.getXml(R.xml.discs_widget_info)
        try {
            while (parser.eventType != XmlPullParser.START_TAG &&
                parser.eventType != XmlPullParser.END_DOCUMENT) parser.next()
            assertEquals(2, parser.getAttributeIntValue(ns, "targetCellWidth", -1))
            assertEquals(2, parser.getAttributeIntValue(ns, "targetCellHeight", -1))
            val dims = res.obtainAttributes(parser, intArrayOf(android.R.attr.minWidth, android.R.attr.minHeight,
                android.R.attr.minResizeWidth, android.R.attr.minResizeHeight))
            try {
                assertEquals(110f, dims.getDimension(0, -1f), .01f)
                assertEquals(110f, dims.getDimension(1, -1f), .01f)
                assertEquals(100f, dims.getDimension(2, -1f), .01f)
                assertEquals(100f, dims.getDimension(3, -1f), .01f)
            } finally { dims.recycle() }
        } finally { parser.close() }
        assertEquals(144f, AnalogClockViews.side(144f, 160f), .01f)
    }

    @Test fun classicWeatherSupportsSameCompactAndSquareSizesAsClock() {
        for ((w,h) in listOf(72f to 48f, 72f to 72f, 88f to 88f, 100f to 48f, 150f to 100f, 140f to 140f, 140f to 220f, 240f to 100f)) {
            val clock = WidgetSizing.clock(w,h)
            for (value in listOf("-17°", "99°", "—°")) {
                val weather = WidgetSizing.weather(w,h,value)
                assertEquals(clock.tall, weather.tall)
                assertEquals(clock.dateSp, weather.citySp, .001f)
                assertTrue(weather.temperatureSp > 0 && weather.temperatureSp <= clock.timeSp)
                assertTrue(weather.iconDp > 0)
            }
        }
    }
    @Test fun denseTwoCellGridIsNotBlockedByEitherDimensionContract() {
        val res = RuntimeEnvironment.getApplication().resources
        // Model a dense host with 44dp cells and up to 16dp total widget padding.
        // Check both fallback and explicit minimums, since hosts can use either.
        val twoCellContent = 2 * 44f - 16f
        for (resource in listOf(R.dimen.paired_widget_default_width,
            R.dimen.paired_widget_default_height, R.dimen.paired_widget_min_width,
            R.dimen.paired_widget_min_height)) {
            assertTrue(res.getDimension(resource) <= twoCellContent)
        }
    }
}
