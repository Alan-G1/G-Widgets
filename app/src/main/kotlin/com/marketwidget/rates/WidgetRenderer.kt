package com.marketwidget.rates

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.util.SizeF
import android.util.TypedValue
import android.widget.FrameLayout
import kotlin.math.roundToInt
import android.widget.RemoteViews
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

internal object WidgetRenderer {
    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        update(context, manager, manager.getAppWidgetIds(ComponentName(context, RatesWidgetProvider::class.java)))
        FocusWidgets.updateAll(context)
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val sizes = AdaptiveWidgetViews.sizes(manager.getAppWidgetOptions(id), SizeF(210f, 300f))
            manager.updateAppWidget(id, build(context, sizes, id))
        }
    }

    internal fun build(context: Context, sizes: List<SizeF>, id: Int? = null): RemoteViews {
        val views = RemoteViews(context.packageName, GlassPresentation.layout(context, R.layout.widget_rates, id))
        if (id != null) WidgetAppearance.apply(context, views, android.R.id.background, id)
        val prefs = RatesStore.prefs(context)
        val ordered = RatesPreferences.visible(context, id)
        val visible = RateInstrument.entries.take(ordered.size).toSet()
        val lastVisible = visible.lastOrNull()
        val period = RatesPreferences.period(context, id)
        val source = RatesPreferences.source(context, id)
        val sourceText = context.getString(source.header) + " · " + context.getString(period.label)
        val statusText = RatesStore.statusText(context, if (id != null) RatesPreferences.config(context, id) else null)
        val headerTextHeight = RatesHeaderTypography.apply(context, views, sizes, sourceText, statusText,
            horizontalPadding(visible.size))
        val now = System.currentTimeMillis()
        for ((index, slot) in RateInstrument.entries.withIndex()) {
            val instrument = ordered.getOrNull(index)
            val show = instrument != null
            views.setViewVisibility(slot.rowId, if (show) View.VISIBLE else View.GONE)
            slot.dividerId?.let {
                views.setViewVisibility(it, if (show && slot != lastVisible) View.VISIBLE else View.GONE)
            }
            if (instrument == null) continue
            val key = source.quoteKey(instrument)
            val ids = rateSlotIds(slot)
            views.setTextViewText(ids.label, instrument.pair)
            views.setContentDescription(slot.chartId, context.getString(R.string.rates_chart_description, instrument.pair, context.getString(period.label)))
            val raw = prefs.getString(key, null)
            val updated = prefs.getLong(RatesStore.QUOTE_TIME_PREFIX + key, 0)
            val stale = raw != null && (prefs.getBoolean(RatesStore.QUOTE_FAILED_PREFIX + key, false)
                || updated == 0L || now - updated !in 0..45 * 60_000L)
            val value = format(raw, instrument.precision, if (instrument.cbrId != null) " ₽" else "")
            views.setTextViewText(slot.valueId, if (stale) "$value *" else value)
            views.setContentDescription(slot.valueId, if (stale) context.getString(R.string.widget_stale_reading, value) else value)
            val historyKey = period.cacheKey(instrument, source)
            val reference = RatesHistory.reference(context, historyKey, source.referenceMaxAgeMs(instrument))
            val percent = if (stale) null else RateBadge.change(raw?.toDoubleOrNull(), reference)
            val badge = RateBadge.render(context, percent)
            views.setImageViewBitmap(ids.badge, badge.bitmap)
            views.setContentDescription(ids.badge, context.getString(R.string.rates_change_description, context.getString(period.label), badge.text))
            views.setImageViewBitmap(slot.chartId, RatesHistory.chart(context, historyKey).let { sparkline(context, it.values, it.timestamps) })
        }
        val intent = Intent(context, RatesWidgetProvider::class.java).setAction(RatesWidgetProvider.ACTION_REFRESH)
        val action = PendingIntent.getBroadcast(context, 1107, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.refresh_button, action)
        if (id != null) {
            val settings = Intent(context, RatesSettingsActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val config = PendingIntent.getActivity(context, id, settings,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.header_title_box, config)
            views.setOnClickPendingIntent(R.id.header_sources_box, config)
        }
        compactIfNeeded(context, views, visible, sizes, headerTextHeight)
        WidgetTypography.apply(context, views, imageCount = maxOf(20, visible.size * 4 + 3))
        fitCharts(context, views, visible, sizes)
        fitBadges(context, views, visible, sizes)
        val frame = ClockGlass.frames[id ?: -1]
        val density = context.resources.displayMetrics.density
        val size = if (frame == null) sizes.first() else sizes.minByOrNull {
            kotlin.math.abs(it.width*density-frame.position.bounds.width()) +
                kotlin.math.abs(it.height*density-frame.position.bounds.height())
        } ?: sizes.first()
        GlassPresentation.finish(context,views,id,size.width,size.height)
        return views
    }

    private data class SlotIds(val label: Int, val badge: Int, val valueBox: Int)
    private fun rateSlotIds(slot: RateInstrument): SlotIds = when (slot) {
        RateInstrument.USD -> SlotIds(R.id.usd_label, R.id.usd_badge, R.id.usd_value_box)
        RateInstrument.EUR -> SlotIds(R.id.eur_label, R.id.eur_badge, R.id.eur_value_box)
        RateInstrument.CNY -> SlotIds(R.id.cny_label, R.id.cny_badge, R.id.cny_value_box)
        RateInstrument.GRAM -> SlotIds(R.id.gram_label, R.id.gram_badge, R.id.gram_value_box)
        RateInstrument.MNT -> SlotIds(R.id.mnt_label, R.id.mnt_badge, R.id.mnt_value_box)
        RateInstrument.BTC -> SlotIds(R.id.btc_label, R.id.btc_badge, R.id.btc_value_box)
        RateInstrument.ETH -> SlotIds(R.id.eth_label, R.id.eth_badge, R.id.eth_value_box)
        RateInstrument.BNB -> SlotIds(R.id.bnb_label, R.id.bnb_badge, R.id.bnb_value_box)
        RateInstrument.SOL -> SlotIds(R.id.sol_label, R.id.sol_badge, R.id.sol_value_box)
        RateInstrument.TRX -> SlotIds(R.id.trx_label, R.id.trx_badge, R.id.trx_value_box)
        RateInstrument.XRP -> SlotIds(R.id.xrp_label, R.id.xrp_badge, R.id.xrp_value_box)
        RateInstrument.DOGE -> SlotIds(R.id.doge_label, R.id.doge_badge, R.id.doge_value_box)
        RateInstrument.XAUT -> SlotIds(R.id.xaut_label, R.id.xaut_badge, R.id.xaut_value_box)
    }

    // At very small row heights preserve legible prices and charts instead of
    // shrinking text or allowing the percentage pill to collide with dividers.
    private fun fitBadges(context: Context, views: RemoteViews, visible: Set<RateInstrument>, sizes: List<SizeF>) {
        val density = context.resources.displayMetrics.density
        val root = views.apply(context, FrameLayout(context))
        val hide = mutableSetOf<RateInstrument>()
        for (size in sizes) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec((size.width * density).roundToInt().coerceAtLeast(1), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((size.height * density).roundToInt().coerceAtLeast(1), View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            for (slot in visible) {
                val row = root.findViewById<View>(slot.rowId)
                val value = root.findViewById<View>(rateSlotIds(slot).valueBox)
                val badge = root.findViewById<View>(rateSlotIds(slot).badge)
                if (row.height < value.measuredHeight + badge.measuredHeight + (2 * density).roundToInt()) hide += slot
            }
        }
        for (slot in visible) views.setViewVisibility(rateSlotIds(slot).badge, if (slot in hide) View.GONE else View.VISIBLE)
    }

    private fun horizontalPadding(instrumentCount: Int) = if (instrumentCount <= 7) 9 else 15

    // Short widgets with more than seven rows recover space from the header and vertical padding.
    internal fun compactIfNeeded(context: Context, views: RemoteViews, visible: Set<RateInstrument>, sizes: List<SizeF>, headerTextHeight: Int = 0) {
        val compact = visible.size > 7 && sizes.any { it.height < 400f }
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        val dense = visible.size > 9 && sizes.any { it.height < 400f }
        val side = horizontalPadding(visible.size)
        val vertical = dp(if (dense) 5 else if (compact) 8 else side)
        // Explicitly restore defaults on reapply when the selection or size changes.
        views.setViewPadding(GlassPresentation.paddingTarget(views), dp(side), vertical, dp(side), vertical)
        views.setViewLayoutHeight(R.id.rates_header, maxOf(dp(if (compact) 36 else 48), headerTextHeight).toFloat(), TypedValue.COMPLEX_UNIT_PX)
        val root = views.apply(context, FrameLayout(context))
        for (instrument in RateInstrument.entries) {
            val column = root.findViewById<View>(instrument.chartId).parent as View
            views.setViewPadding(column.id, 0, dp(if (compact) 0 else 1), 0, dp(if (dense) 0 else if (compact) 1 else 3))
            val slot = rateSlotIds(instrument)
            val labelBox = root.findViewById<View>(slot.label).parent as View
            views.setViewLayoutHeight(labelBox.id, if (dense) 16f else 20f, TypedValue.COMPLEX_UNIT_SP)
            views.setViewLayoutHeight(slot.valueBox, if (dense) 20f else 24f, TypedValue.COMPLEX_UNIT_SP)
            views.setTextViewTextSize(slot.label, TypedValue.COMPLEX_UNIT_SP, if (dense) 12f else 14f)
            views.setTextViewTextSize(instrument.valueId, TypedValue.COMPLEX_UNIT_SP, if (dense) 15f else 18f)
        }
    }

    /** Measure actual text and available row height before assigning an explicit chart size.
     * A 1dp probe avoids the circular match-parent/weight measurement in launcher layouts. */
    internal fun fitCharts(context: Context, views: RemoteViews, visible: Set<RateInstrument>, sizes: List<SizeF>) {
        if (visible.isEmpty()) return
        val density = context.resources.displayMetrics.density
        val maxHeight = (26f * density).roundToInt().coerceAtLeast(1)
        val root = views.apply(context, FrameLayout(context))
        var chartHeight = maxHeight
        for (size in sizes) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec((size.width * density).roundToInt().coerceAtLeast(1), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((size.height * density).roundToInt().coerceAtLeast(1), View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            for (instrument in visible) {
                val row = root.findViewById<View>(instrument.rowId)
                val chart = root.findViewById<View>(instrument.chartId)
                val column = chart.parent as ViewGroup
                val label = column.getChildAt(0)
                val available = row.measuredHeight - label.measuredHeight -
                    column.paddingTop - column.paddingBottom
                chartHeight = minOf(chartHeight, available.coerceAtLeast(0))
            }
        }
        for (instrument in visible) {
            views.setViewLayoutHeight(instrument.chartId, chartHeight.toFloat(), TypedValue.COMPLEX_UNIT_PX)
        }
    }

    internal fun format(raw: String?, precision: Int, suffix: String, locale: Locale = Locale.getDefault()): String {
        val amount = raw?.toBigDecimalOrNull() ?: return "—"
        return DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(locale)).apply {
            maximumFractionDigits = precision
            roundingMode = RoundingMode.HALF_UP
        }.format(amount) + suffix
    }
}
