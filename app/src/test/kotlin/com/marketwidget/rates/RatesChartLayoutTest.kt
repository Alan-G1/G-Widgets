package com.marketwidget.rates

import android.graphics.Color
import android.view.View
import android.util.SizeF
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RatesChartLayoutTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun px(dp: Int) = (dp * context.resources.displayMetrics.density).roundToInt()

    @Test fun sparklineUsesNativeDensityAndTallerPlot() {
        val bitmap = sparkline(context, listOf(0.0, 1.0, 0.0))
        assertEquals(px(100), bitmap.width)
        assertEquals(px(26), bitmap.height)
        assertEquals(context.resources.displayMetrics.densityDpi, bitmap.density)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val visibleRows = (0 until bitmap.height).filter { y ->
            (0 until bitmap.width).any { x -> Color.alpha(pixels[y * bitmap.width + x]) > 128 }
        }
        assertTrue("Plot must use at least 80% of bitmap height", visibleRows.size >= bitmap.height * .8f)
    }

    private fun verifyLayout(layoutId: Int, visible: Set<RateInstrument>, heightDp: Int, tall: Boolean) {
        val bitmap = sparkline(context, listOf(0.0, 1.0, 0.0))
        val views = RemoteViews(context.packageName, layoutId)
        for (instrument in RateInstrument.entries) {
            val show = instrument in visible
            views.setViewVisibility(instrument.rowId, if (show) View.VISIBLE else View.GONE)
            instrument.dividerId?.let {
                views.setViewVisibility(it, if (show && instrument != visible.last()) View.VISIBLE else View.GONE)
            }
            if (layoutId == R.layout.widget_rates && show) {
                views.setImageViewBitmap(instrument.chartId, bitmap)
            }
        }
        if (layoutId == R.layout.widget_rates) {
            WidgetRenderer.compactIfNeeded(context, views, visible, listOf(SizeF(250f, heightDp.toFloat())))
            WidgetTypography.apply(context, views, imageCount = 32)
            WidgetRenderer.fitCharts(context, views, visible, listOf(SizeF(250f, heightDp.toFloat())))
        }
        val root = views.apply(context, FrameLayout(context))
        if (visible.size <= 7) {
            assertEquals(px(9), root.paddingLeft)
            assertEquals(px(9), root.paddingRight)
            assertEquals(px(9), root.paddingTop)
            assertEquals(px(9), root.paddingBottom)
        }
        root.measure(
            View.MeasureSpec.makeMeasureSpec(px(250), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(heightDp), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        for (instrument in visible) {
            val row = root.findViewById<View>(instrument.rowId)
            val chart = root.findViewById<ImageView>(instrument.chartId)
            val column = chart.parent as View
            assertTrue("Chart must stay within the row: ${instrument.name}",
                column.top + chart.bottom <= row.height - column.paddingBottom)
            assertTrue("Chart must have room to draw: ${instrument.name}; row=${row.height}, column=${column.height}, chart=${chart.height}", chart.height > 0)
            if (tall) assertTrue("Chart must be at least 20dp high: ${instrument.name}; row=${row.height}, column=${column.height}, chart=${chart.height}", chart.height >= px(20))
            assertTrue("Chart must not stretch beyond its intended height", chart.height <= px(26))
        }
    }

    @Test fun changingInstalledPeriodUpdatesHeaderChartAndBadgeWithoutChangingOtherWidget() {
        val first = 801
        val second = 802
        val prefs = RatesStore.prefs(context)
        prefs.edit().clear().commit()
        RatesPreferences.delete(context, first)
        RatesPreferences.delete(context, second)
        try {
            RatesPreferences.savePeriod(context, RatePeriod.MONTH)
            for (id in listOf(first, second)) {
                val local = RatesPreferences.prefs(context, id)
                for (instrument in RateInstrument.entries)
                    local.edit().putBoolean(instrument.showKey, instrument == RateInstrument.USD).commit()
            }
            val key = RateInstrument.USD.quoteKey
            prefs.edit().putString(key, "100")
                .putLong(RatesStore.QUOTE_TIME_PREFIX + key, System.currentTimeMillis()).commit()
            RatesHistory.replaceValues(context, RatePeriod.MONTH.cacheKey(RateInstrument.USD),
                RateSeries(listOf(80.0, 100.0), 80.0))
            RatesHistory.replaceValues(context, RatePeriod.WEEK.cacheKey(RateInstrument.USD),
                RateSeries(listOf(125.0, 100.0), 125.0))
            fun render(id: Int) = WidgetRenderer.build(context, listOf(SizeF(250f, 320f)), id)
                .apply(context, FrameLayout(context))
            fun header(root: View) = root.findViewById<android.widget.TextView>(R.id.header_sources).text.toString()
            fun badge(root: View) = root.findViewById<ImageView>(R.id.usd_badge).contentDescription.toString()
            assertTrue(header(render(first)).contains(context.getString(R.string.rates_period_month)))
            val target = requireNotNull(RatesSettingsActivity.homeTargets(intArrayOf(first)).single())
            RatesPreferences.savePeriod(context, RatePeriod.WEEK, target)
            val changed = render(first)
            assertTrue(header(changed).contains(context.getString(R.string.rates_period_week)))
            assertTrue(changed.findViewById<ImageView>(R.id.usd_chart).contentDescription.toString()
                .contains(context.getString(R.string.rates_period_week)))
            assertTrue(badge(changed).contains("20"))
            val unchanged = render(second)
            assertTrue(header(unchanged).contains(context.getString(R.string.rates_period_month)))
            assertTrue(badge(unchanged).contains("25"))
            assertEquals(RatePeriod.MONTH, RatesPreferences.period(context))
        } finally {
            RatesPreferences.delete(context, first)
            RatesPreferences.delete(context, second)
            prefs.edit().clear().commit()
        }
    }

    @Test fun sortedWidgetUsesFirstSlotForEthAndPreservesPreferenceKeys() {
        val prefs = RatesStore.prefs(context)
        prefs.edit().clear().commit()
        val order = listOf(RateInstrument.ETH) + RateInstrument.entries.filter { it != RateInstrument.ETH }
        RatesPreferences.saveOrder(context, order)
        RatesPreferences.savePeriod(context, RatePeriod.MONTH)
        prefs.edit().putString(RateInstrument.ETH.quoteKey, "3245.8")
            .putLong(RatesStore.QUOTE_TIME_PREFIX + RateInstrument.ETH.quoteKey, System.currentTimeMillis()).commit()
        RatesHistory.replaceValues(context, RatePeriod.MONTH.cacheKey(RateInstrument.ETH), RateSeries(listOf(3000.0, 3245.8), 3000.0))
        for (instrument in RateInstrument.entries) prefs.edit().putBoolean(instrument.showKey,
            instrument in setOf(RateInstrument.ETH, RateInstrument.USD, RateInstrument.MNT)).commit()
        val root = WidgetRenderer.build(context, listOf(SizeF(250f, 320f))).apply(context, FrameLayout(context))
        assertEquals("ETH / USDT", root.findViewById<android.widget.TextView>(R.id.usd_label).text.toString())
        val badge = root.findViewById<ImageView>(R.id.usd_badge)
        assertNotNull(badge.drawable)
        assertEquals(View.VISIBLE, badge.visibility)
        assertTrue(badge.contentDescription.toString().contains("+"))
        assertEquals(RatePeriod.MONTH, RatesPreferences.period(context))
        assertTrue(root.findViewById<android.widget.TextView>(R.id.header_sources).text.toString().contains(context.getString(R.string.rates_period_month)))
        prefs.edit().clear().commit()
    }

    @Test fun moexUsesPlainPairLabelsAndMatchingHeaderFooterTypography() {
        val prefs = RatesStore.prefs(context)
        prefs.edit().clear().commit()
        try {
            RatesPreferences.saveSource(context, FiatSource.MOEX)
            RatesPreferences.savePeriod(context, RatePeriod.MONTH)
            val fiat = listOf(RateInstrument.USD, RateInstrument.EUR, RateInstrument.CNY)
            RatesPreferences.saveOrder(context, fiat + RateInstrument.entries.filterNot { it in fiat })
            prefs.edit().apply {
                for (instrument in RateInstrument.entries) putBoolean(instrument.showKey, instrument in fiat)
            }.commit()
            val root = WidgetRenderer.build(context, listOf(SizeF(250f, 480f)))
                .apply(context, FrameLayout(context))
            assertEquals("USD / RUB", root.findViewById<android.widget.TextView>(R.id.usd_label).text.toString())
            assertEquals("EUR / RUB", root.findViewById<android.widget.TextView>(R.id.eur_label).text.toString())
            assertEquals("CNY / RUB", root.findViewById<android.widget.TextView>(R.id.cny_label).text.toString())
            for (layout in listOf(R.layout.widget_rates, R.layout.widget_rates_preview)) {
                val view = RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
                val title = view.findViewById<android.widget.TextView>(R.id.header_title)
                val sources = view.findViewById<android.widget.TextView>(R.id.header_sources)
                val status = view.findViewById<android.widget.TextView>(R.id.widget_status)
                val expected = android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_SP, 14f, context.resources.displayMetrics)
                assertEquals(expected, title.textSize, .01f)
                assertEquals(status.textSize, sources.textSize, .01f)
            }
        } finally {
            prefs.edit().clear().commit()
        }
    }

    @Test fun metadataHasIdenticalNativePixelHeightAndNoImageScaling() {
        val prefs = RatesStore.prefs(context)
        prefs.edit().clear().commit()
        try {
            RatesPreferences.saveSource(context, FiatSource.MOEX)
            RatesPreferences.savePeriod(context, RatePeriod.MONTH)
            for (instrument in RateInstrument.entries) prefs.edit().putBoolean(instrument.showKey,
                instrument in setOf(RateInstrument.USD, RateInstrument.EUR, RateInstrument.CNY,
                    RateInstrument.GRAM, RateInstrument.MNT)).commit()
            prefs.edit().putLong(RatesStore.UPDATED_AT, System.currentTimeMillis()).commit()
            RatesStore.setStatus(context, QuoteStatus.UPDATED)
            for ((width, height) in listOf(215 to 400, 250 to 400, 250 to 320)) {
                if (height == 320) for (instrument in RateInstrument.entries) prefs.edit().putBoolean(instrument.showKey, true).commit()
                val root = WidgetRenderer.build(context, listOf(SizeF(width.toFloat(), height.toFloat())))
                    .apply(context, FrameLayout(context))
                root.measure(View.MeasureSpec.makeMeasureSpec(px(width), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(px(height), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                val sources = root.findViewById<ImageView>(R.id.header_sources_ink)
                val status = root.findViewById<ImageView>(R.id.widget_status_ink)
                val title = root.findViewById<ImageView>(R.id.header_title_ink)
                for (image in listOf(title, sources, status)) {
                    val bitmap = (image.drawable as android.graphics.drawable.BitmapDrawable).bitmap
                    assertEquals("Native width", bitmap.width, image.width)
                    assertEquals("Native height", bitmap.height, image.height)
                    assertEquals(android.graphics.Bitmap.DENSITY_NONE, bitmap.density)
                    val matrix = FloatArray(9)
                    image.imageMatrix.getValues(matrix)
                    assertEquals(1f, matrix[android.graphics.Matrix.MSCALE_X], .001f)
                    assertEquals(1f, matrix[android.graphics.Matrix.MSCALE_Y], .001f)
                }
                assertEquals("Sources and footer must have the same rendered height", status.height, sources.height)
                val header = root.findViewById<View>(R.id.rates_header)
                val sourceBox = root.findViewById<View>(R.id.header_sources_box)
                val titleBox = root.findViewById<View>(R.id.header_title_box)
                val column = sourceBox.parent as View
                assertTrue("Title overlaps source: titleBottom=${titleBox.bottom}, sourceTop=${sourceBox.top}", titleBox.bottom <= sourceBox.top)
                assertTrue("Source outside header: columnTop=${column.top}, sourceBottom=${sourceBox.bottom}, headerHeight=${header.height}", column.top + sourceBox.bottom <= header.height)
                assertTrue("Header must not crop its column", column.top >= 0)
                assertTrue("Header must not grow unnecessarily", header.height <= px(if (height == 320) 36 else 48))
            }
        } finally {
            prefs.edit().clear().commit()
        }
    }

    @Test fun fourRatesHaveTallerChartsInWidget() {
        val visible = setOf(RateInstrument.USD, RateInstrument.GRAM, RateInstrument.MNT, RateInstrument.BTC)
        verifyLayout(R.layout.widget_rates, visible, 320, true)
    }

    @Test fun sevenRatesFitWithoutOverlappingDividers() {
        val legacy = RateInstrument.entries.filter { it.legacyDefaultVisible }.toSet()
        verifyLayout(R.layout.widget_rates, legacy, 320, false)
        verifyLayout(R.layout.widget_rates_preview, legacy, 320, false)
    }

    @Test fun elevenRatesFitInCompactAndTallWidgets() {
        val all = RateInstrument.entries.toSet()
        verifyLayout(R.layout.widget_rates, all, 320, false)
        verifyLayout(R.layout.widget_rates, all, 480, false)
        verifyLayout(R.layout.widget_rates_preview, all, 480, false)
    }
}
