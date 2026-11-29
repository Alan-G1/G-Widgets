package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

/** Live TextClocks are hosted by the launcher; resizing never needs a timer or background work. */
class ClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> render(context, manager, id, manager.getAppWidgetOptions(id)) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        render(context, manager, id, newOptions ?: manager.getAppWidgetOptions(id))
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val views = AdaptiveWidgetViews.build(options, SizeF(140f, 100f)) { size ->
            val metrics = WidgetSizing.clock(size.width, size.height, context.resources.configuration.fontScale)
            RemoteViews(context.packageName, if (metrics.tall) R.layout.widget_clock_tall else R.layout.widget_clock).apply {
                if (metrics.tall) {
                    setTextViewTextSize(R.id.clock_hour, TypedValue.COMPLEX_UNIT_SP, metrics.timeSp)
                    setTextViewTextSize(R.id.clock_minute, TypedValue.COMPLEX_UNIT_SP, metrics.timeSp)
                    val openClock = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
                    setOnClickPendingIntent(R.id.clock_hour, openClock)
                    setOnClickPendingIntent(R.id.clock_minute, openClock)
                } else {
                    setTextViewTextSize(R.id.clock_time, TypedValue.COMPLEX_UNIT_SP, metrics.timeSp)
                    setOnClickPendingIntent(R.id.clock_time, WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK))
                }
                setTextViewTextSize(R.id.clock_date, TypedValue.COMPLEX_UNIT_SP, metrics.dateSp)
                setOnClickPendingIntent(R.id.clock_date, WidgetActionActivity.pending(context, id, WidgetActionActivity.CALENDAR))
            }
        }
        manager.updateAppWidget(id, views)
    }
}
