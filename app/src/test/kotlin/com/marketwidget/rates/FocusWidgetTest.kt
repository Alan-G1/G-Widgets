package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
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
        assertEquals(FocusMode.COMPACT, FocusRenderer.mode(SizeF(145f, 95f)))
        assertEquals(FocusMode.DUO, FocusRenderer.mode(SizeF(205f, 290f)))
        assertEquals(FocusMode.DUO, FocusRenderer.mode(SizeF(205f, 200f)))
        assertEquals(FocusMode.DUO, FocusRenderer.mode(SizeF(250f, 200f)))
        assertEquals(FocusMode.EXTENDED, FocusRenderer.mode(SizeF(280f, 290f)))
        assertEquals(FocusMode.COMPACT, FocusRenderer.mode(SizeF(250f, 200f), 1.5f))
    }

    @Test fun homeRatesNameMatchesWidgetName() {
        assertEquals("G•Rates Classic", context.getString(R.string.widget_name))
        assertEquals(context.getString(R.string.widget_name), context.getString(R.string.home_rates))
        assertEquals("G•Rates Plus", context.getString(R.string.focus_name))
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
            assertEquals(listOf(RateInstrument.XRP, RateInstrument.USD), FocusConfig(RateInstrument.BTC,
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

    @Test fun fiatAssetsSavePromoteAndRenderWithSharedOfficialRates() {
        val widgetId = 9104
        val assets = listOf(RateInstrument.USD, RateInstrument.EUR, RateInstrument.CNY)
        assertTrue(FocusWidgets.instruments.containsAll(assets))
        val config = FocusConfig(assets.first(), assets.drop(1), RatePeriod.DAY)
        val cache = RatesStore.prefs(context)
        cache.edit().clear().commit()
        try {
            FocusWidgets.save(context, widgetId, config)
            assertEquals(config, FocusWidgets.config(context, widgetId))
            val promoted = config.promote(RateInstrument.CNY)
            assertEquals(RateInstrument.CNY, promoted.primary)
            assertEquals(listOf(RateInstrument.EUR, RateInstrument.USD), promoted.secondary)
            val requests = ratesRequests(listOf(config.ratesConfig()))
            assertEquals(assets, requests.map { it.instrument })
            assertTrue(requests.all { it.source == FiatSource.CBR })
            for ((instrument, value) in assets.zip(listOf(100.0, 110.0, 14.0))) {
                val editor = cache.edit()
                RatesStore.recordQuote(editor, instrument, value.toString(), FiatSource.CBR)
                editor.commit()
                RatesHistory.replaceValues(context, config.period.cacheKey(instrument, FiatSource.CBR),
                    RateSeries(listOf(value * .8, value), value * .8))
            }
            val root = FocusRenderer.build(context, SizeF(280f, 290f), config)
                .apply(context, FrameLayout(context))
            assertEquals("USD / RUB", root.findViewById<TextView>(R.id.focus_label).text.toString())
            assertEquals("100 ₽", root.findViewById<TextView>(R.id.focus_price).text.toString())
            assertEquals("110 ₽", root.findViewById<TextView>(R.id.focus_extra_1_price).text.toString())
            assertEquals("14 ₽", root.findViewById<TextView>(R.id.focus_extra_2_price).text.toString())
            assertNotNull(root.findViewById<ImageView>(R.id.focus_chart).drawable)
            assertTrue(root.findViewById<ImageView>(R.id.focus_badge).contentDescription.toString().contains("+25"))
            assertNotNull(root.findViewById<ImageView>(R.id.focus_extra_2_icon).background)
        } finally {
            FocusWidgets.delete(context, intArrayOf(widgetId))
            cache.edit().clear().commit()
        }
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
            for ((mode, size) in listOf(FocusMode.COMPACT to SizeF(145f, 95f),
                FocusMode.DUO to SizeF(205f, 290f), FocusMode.DUO to SizeF(205f, 200f),
                FocusMode.DUO to SizeF(250f, 200f), FocusMode.EXTENDED to SizeF(280f, 290f))) {
                val root = FocusRenderer.build(context, size, config).apply(context, FrameLayout(context))
                assertEquals("100", root.findViewById<TextView>(R.id.focus_price).text.toString())
                root.measure(View.MeasureSpec.makeMeasureSpec(size.width.toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(size.height.toInt(), View.MeasureSpec.EXACTLY))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                if (mode == FocusMode.COMPACT) {
                    assertNull(root.findViewById<View>(R.id.focus_chart))
                    assertNull(root.findViewById<View>(R.id.focus_period_next))
                    assertNull(root.findViewById<View>(R.id.focus_extras))
                    assertEquals(context.getString(config.period.label), root.findViewById<TextView>(R.id.focus_period_label).text.toString())
                    val header = root.findViewById<LinearLayout>(R.id.focus_header)
                    val title = root.findViewById<View>(R.id.focus_compact_title)
                    val price = root.findViewById<View>(R.id.focus_compact_price_group)
                    val footer = root.findViewById<View>(R.id.focus_compact_footer)
                    assertTrue(kotlin.math.abs(title.left + title.right - header.width) <= 2)
                    assertTrue(kotlin.math.abs(footer.left + footer.right - header.width) <= 2)
                    assertTrue(title.bottom <= price.top)
                    assertTrue(price.bottom <= footer.top)
                    assertEquals(title.height, footer.height)
                    val badge = root.findViewById<ImageView>(R.id.focus_badge)
                    val density = context.resources.displayMetrics.density
                    assertEquals(15f, badge.height / density, 1f)
                    assertTrue(root.paddingLeft >= 10)
                    assertEquals(root.paddingLeft, root.paddingRight)
                } else {
                    assertNotNull(root.findViewById<ImageView>(R.id.focus_chart).drawable)
                    assertTrue(root.findViewById<View>(R.id.focus_chart).height > 0)
                    if (mode == FocusMode.DUO) {
                        val density = context.resources.displayMetrics.density
                        val pad = root.paddingLeft
                        assertEquals(9f, pad / density, 1f)
                        assertEquals(pad, root.paddingRight)
                        assertEquals(pad, root.paddingTop)
                        assertEquals(pad, root.paddingBottom)
                        val icon = root.findViewById<View>(R.id.focus_icon)
                        val badge = root.findViewById<View>(R.id.focus_badge)
                        val row = icon.parent as View
                        assertEquals(4f, icon.left / density, 1f)
                        assertEquals(icon.left, row.width - badge.right)
                    }
                    assertEquals(LinearLayout.HORIZONTAL, root.findViewById<LinearLayout>(R.id.focus_extras).orientation)
                    val first = root.findViewById<View>(R.id.focus_extra_1)
                    val second = root.findViewById<View>(R.id.focus_extra_2)
                    assertEquals(first.top, second.top)
                    assertTrue(second.left - first.right >= 6)
                    assertNotNull(root.findViewById<ImageView>(R.id.focus_extra_1_change).drawable)
                    assertNotNull(root.findViewById<ImageView>(R.id.focus_extra_2_change).drawable)
                    if (mode == FocusMode.DUO) {
                        val period = root.findViewById<TextView>(R.id.focus_period_next)
                        assertTrue(period.text.toString().startsWith(context.getString(config.period.label)))
                        assertEquals(context.getColor(R.color.widget_button_text), period.currentTextColor)
                    }
                    assertEquals("XRP", root.findViewById<TextView>(R.id.focus_extra_1_label).text.toString())
                    assertEquals("TRX", root.findViewById<TextView>(R.id.focus_extra_2_label).text.toString())
                }
                if (mode == FocusMode.EXTENDED) {
                    assertEquals("100", root.findViewById<TextView>(R.id.focus_axis_high).text.toString())
                    assertEquals(context.getColor(R.color.widget_button_text), root.findViewById<TextView>(R.id.focus_period_week).currentTextColor)
                    assertEquals(context.getColor(R.color.widget_text_primary), root.findViewById<TextView>(R.id.focus_period_day).currentTextColor)
                }
            }
        } finally { cache.edit().clear().commit() }
    }
}
