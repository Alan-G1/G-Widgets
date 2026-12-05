package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FocusWidgetTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun modesFollowSizeAndFontScale() {
        assertEquals(FocusMode.COMPACT, FocusRenderer.mode(SizeF(145f, 145f)))
        assertEquals(FocusMode.DUO, FocusRenderer.mode(SizeF(250f, 200f)))
        assertEquals(FocusMode.EXTENDED, FocusRenderer.mode(SizeF(280f, 290f)))
        assertEquals(FocusMode.COMPACT, FocusRenderer.mode(SizeF(250f, 200f), 1.5f))
    }

    @Test fun configurationsAreIndependentAndRestorePreservesSecondaryCoins() {
        val first = 9101
        val second = 9102
        val restored = 9103
        FocusWidgets.delete(context, intArrayOf(first, second, restored))
        try {
            val original = FocusConfig(RateInstrument.BTC, listOf(RateInstrument.XRP, RateInstrument.TRX), RatePeriod.MONTH)
            FocusWidgets.save(context, first, original)
            val promoted = original.promote(RateInstrument.XRP)
            assertEquals(RateInstrument.XRP, promoted.primary)
            assertEquals(listOf(RateInstrument.BTC, RateInstrument.TRX), promoted.secondary)
            FocusWidgets.save(context, second, promoted.copy(period = RatePeriod.DAY))
            assertEquals(original, FocusWidgets.config(context, first))
            FocusWidgets.restore(context, intArrayOf(first), intArrayOf(restored))
            assertEquals(original, FocusWidgets.config(context, restored))
            assertEquals(RatePeriod.DAY, FocusWidgets.config(context, second).period)
            assertEquals(listOf(RateInstrument.XRP), FocusConfig(RateInstrument.BTC,
                listOf(RateInstrument.BTC, RateInstrument.XRP, RateInstrument.XRP, RateInstrument.USD)).normalized().secondary)
        } finally { FocusWidgets.delete(context, intArrayOf(first, second, restored)) }
    }

    @Test fun sharedRequestsDeduplicateIdenticalHistoryAcrossProviders() {
        val focus = FocusConfig().ratesConfig()
        val regular = RatesConfig(listOf(RateInstrument.BTC, RateInstrument.XRP), RatePeriod.WEEK, FiatSource.CBR)
        val requests = ratesRequests(listOf(regular, focus))
        assertEquals(3, requests.size)
        assertEquals(3, requests.map { it.quoteKey }.distinct().size)
    }

    @Test fun allThreeLayoutsUseSameConfigurationAndRealCache() {
        val config = FocusConfig()
        val cache = RatesStore.prefs(context)
        cache.edit().clear().commit()
        try {
            for ((instrument, value) in listOf(RateInstrument.BTC to "100", RateInstrument.XRP to "0.75", RateInstrument.TRX to "0.25")) {
                val editor = cache.edit()
                RatesStore.recordQuote(editor, instrument, value)
                editor.commit()
                val n = value.toDouble()
                RatesHistory.replaceValues(context, config.period.cacheKey(instrument), RateSeries(listOf(n*.8, n), n*.8))
            }
            for ((mode, size) in listOf(FocusMode.COMPACT to SizeF(145f, 145f),
                FocusMode.DUO to SizeF(250f, 200f), FocusMode.EXTENDED to SizeF(280f, 290f))) {
                val root = FocusRenderer.build(context, size, config).apply(context, FrameLayout(context))
                assertEquals("100", root.findViewById<TextView>(R.id.focus_price).text.toString())
                assertNotNull(root.findViewById<ImageView>(R.id.focus_chart).drawable)
                root.measure(View.MeasureSpec.makeMeasureSpec(size.width.toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(size.height.toInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                assertTrue(root.findViewById<View>(R.id.focus_chart).height > 0)
                if (mode == FocusMode.COMPACT) assertNull(root.findViewById<View>(R.id.focus_extras))
                else {
                    assertEquals("XRP", root.findViewById<TextView>(R.id.focus_extra_1_label).text.toString())
                    assertEquals("TRX", root.findViewById<TextView>(R.id.focus_extra_2_label).text.toString())
                }
                if (mode == FocusMode.EXTENDED) {
                    assertNotNull(root.findViewById<ImageView>(R.id.focus_extra_1_chart).drawable)
                    assertEquals("100", root.findViewById<TextView>(R.id.focus_axis_high).text.toString())
                }
            }
        } finally { cache.edit().clear().commit() }
    }
}
