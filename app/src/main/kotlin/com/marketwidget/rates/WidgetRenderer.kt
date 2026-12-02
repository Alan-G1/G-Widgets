package com.marketwidget.rates

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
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
        if (ids.isNotEmpty()) manager.updateAppWidget(ids, build(context))
    }

    private fun build(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_rates)
        val prefs = RatesStore.prefs(context)
        val visible = RateInstrument.entries.filter { prefs.getBoolean(it.showKey, true) }.toSet()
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
        return WidgetTypography.apply(context, views)
    }

    internal fun format(raw: String?, precision: Int, suffix: String, locale: Locale = Locale.getDefault()): String {
        val amount = raw?.toBigDecimalOrNull() ?: return "—"
        return DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(locale)).apply {
            maximumFractionDigits = precision
            roundingMode = RoundingMode.HALF_UP
        }.format(amount) + suffix
    }
}
