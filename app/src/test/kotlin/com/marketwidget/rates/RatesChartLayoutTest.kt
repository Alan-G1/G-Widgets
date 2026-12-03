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

    @Test fun fourRatesHaveTallerChartsInWidget() {
        val visible = setOf(RateInstrument.USD, RateInstrument.GRAM, RateInstrument.MNT, RateInstrument.BTC)
        verifyLayout(R.layout.widget_rates, visible, 320, true)
    }

    @Test fun sevenRatesFitWithoutOverlappingDividers() {
        val legacy = RateInstrument.entries.filter { it.defaultVisible }.toSet()
        verifyLayout(R.layout.widget_rates, legacy, 320, false)
        verifyLayout(R.layout.widget_rates_preview, legacy, 320, false)
    }

    @Test fun nineRatesFitInCompactAndTallWidgets() {
        val all = RateInstrument.entries.toSet()
        verifyLayout(R.layout.widget_rates, all, 320, false)
        verifyLayout(R.layout.widget_rates, all, 480, false)
        verifyLayout(R.layout.widget_rates_preview, all, 420, false)
    }
}
