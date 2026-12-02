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
    }

    fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val sizes = AdaptiveWidgetViews.sizes(manager.getAppWidgetOptions(id), SizeF(250f, 320f))
            manager.updateAppWidget(id, build(context, sizes))
        }
    }

    private fun build(context: Context, sizes: List<SizeF>): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_rates)
        val prefs = RatesStore.prefs(context)
        val visible = RateInstrument.entries.filter { prefs.getBoolean(it.showKey, it.defaultVisible) }.toSet()
        val lastVisible = visible.lastOrNull()
        val now = System.currentTimeMillis()
        for (instrument in RateInstrument.entries) {
            val key = instrument.quoteKey
            val show = instrument in visible
            views.setViewVisibility(instrument.rowId, if (show) View.VISIBLE else View.GONE)
            instrument.dividerId?.let {
                views.setViewVisibility(it, if (show && instrument != lastVisible) View.VISIBLE else View.GONE)
            }
            val raw = prefs.getString(key, null)
            val updated = prefs.getLong(RatesStore.QUOTE_TIME_PREFIX + key, 0)
            val stale = raw != null && (prefs.getBoolean(RatesStore.QUOTE_FAILED_PREFIX + key, false)
                || updated == 0L || now - updated !in 0..45 * 60_000L)
            val value = format(raw, instrument.precision, if (instrument.cbrId != null) " ₽" else "")
            views.setTextViewText(instrument.valueId, if (stale) "$value *" else value)
            views.setContentDescription(instrument.valueId, if (stale) context.getString(R.string.widget_stale_reading, value) else value)
            if (show) {
                views.setImageViewBitmap(instrument.chartId, sparkline(context, RatesHistory.getValues(context, key)))
            }
        }
        views.setTextViewText(R.id.widget_status, RatesStore.statusText(context))
        val intent = Intent(context, RatesWidgetProvider::class.java).setAction(RatesWidgetProvider.ACTION_REFRESH)
        val action = PendingIntent.getBroadcast(context, 1107, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.refresh_button, action)
        compactIfNeeded(context, views, visible, sizes)
        WidgetTypography.apply(context, views, imageCount = maxOf(20, visible.size * 3 + 3))
        fitCharts(context, views, visible, sizes)
        return views
    }

    // Preserve the usual layout for existing selections. With eight or nine
    // instruments on a short widget, recover space from the header and padding.
    internal fun compactIfNeeded(context: Context, views: RemoteViews, visible: Set<RateInstrument>, sizes: List<SizeF>) {
        val compact = visible.size > 7 && sizes.any { it.height < 400f }
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        val outer = dp(if (compact) 8 else 15)
        // Explicitly restore defaults on reapply when the selection or size changes.
        views.setViewPadding(android.R.id.background, dp(15), outer, dp(15), outer)
        views.setViewLayoutHeight(R.id.rates_header, if (compact) 36f else 48f, TypedValue.COMPLEX_UNIT_DIP)
        val root = views.apply(context, FrameLayout(context))
        for (instrument in RateInstrument.entries) {
            val column = root.findViewById<View>(instrument.chartId).parent as View
            views.setViewPadding(column.id, 0, dp(if (compact) 0 else 1), 0, dp(if (compact) 1 else 3))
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
