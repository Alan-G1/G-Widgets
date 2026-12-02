package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

/** Adaptive clock with separate time and calendar actions. */
class ClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> render(context, manager, id, manager.getAppWidgetOptions(id)) }
        DiscUpdates.schedule(context)
    }

    override fun onDisabled(context: Context) {
        DiscUpdates.schedule(context)
        super.onDisabled(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        render(context, manager, id, newOptions ?: manager.getAppWidgetOptions(id))
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        AnalogClockViews.delete(context, ids)
        DiscUpdates.schedule(context)
        super.onDeleted(context, ids)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val styles = oldIds.map { AnalogClockViews.face(context, it) }
        AnalogClockViews.delete(context, oldIds)
        newIds.zip(styles).forEach { (id, selected) ->
            if (selected == AnalogFace.DISCS || selected == AnalogFace.PULSE) AnalogClockViews.save(context, id, selected)
            else AnalogClockViews.delete(context, intArrayOf(id))
        }
        super.onRestored(context, oldIds, newIds)
    }

    internal fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        if (AnalogClockViews.face(context, id) == AnalogFace.PULSE) {
            manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(140f, 100f)) { size ->
                PulseViews.live(context, size.width, size.height, id)
            })
            return
        }
        if (AnalogClockViews.face(context, id) == AnalogFace.DISCS) {
            AnalogClockViews.render(context, manager, id, options)
            return
        }
        val fallback = SizeF(140f, 100f)
        val variants = AdaptiveWidgetViews.sizes(options, fallback).size
        val views = AdaptiveWidgetViews.build(options, fallback) { size ->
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
                // TextClock formats names using the launcher locale. For a language without
                // translations use a numeric date when the launcher supplies the time text.
                if (context.resources.configuration.locales[0].language !in setOf("ru", "en") &&
                    !WidgetTypography.needsClockUpdates(context)) {
                    setCharSequence(R.id.clock_date, "setFormat12Hour", "MM/dd")
                    setCharSequence(R.id.clock_date, "setFormat24Hour", "MM/dd")
                }
                setTextViewTextSize(R.id.clock_date, TypedValue.COMPLEX_UNIT_SP, metrics.dateSp)
                setOnClickPendingIntent(R.id.clock_date, WidgetActionActivity.pending(context, id, WidgetActionActivity.CALENDAR))
            }.let { WidgetTypography.apply(context, it, (size.width - 20f).coerceAtLeast(24f),
                variants = variants, imageCount = 3) }
        }
        manager.updateAppWidget(id, views)
    }
}
