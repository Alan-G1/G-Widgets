package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF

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
        WidgetTapApp.delete(context, ids)
        WidgetAppearance.delete(context, ids)
        AnalogClockViews.delete(context, ids)
        DiscUpdates.schedule(context)
        super.onDeleted(context, ids)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetTapApp.restore(context, oldIds, newIds)
        WidgetAppearance.restore(context, oldIds, newIds)
        val styles = oldIds.map { AnalogClockViews.face(context, it) }
        AnalogClockViews.delete(context, oldIds)
        newIds.zip(styles).forEach { (id, selected) ->
            if (selected == AnalogFace.DISCS || selected.isPulse) AnalogClockViews.save(context, id, selected)
            else AnalogClockViews.delete(context, intArrayOf(id))
        }
        super.onRestored(context, oldIds, newIds)
    }

    internal fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val style = AnalogClockViews.face(context, id)
        if (style.isPulse) {
            manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(140f, 100f)) { size ->
                PulseViews.live(context, size.width, size.height, id, equalDigits = style == AnalogFace.PULSE_II).also {
                    WidgetAppearance.apply(context, it, android.R.id.background, id)
                    GlassPresentation.finish(context, it, id, size.width, size.height,
                        AdaptiveWidgetViews.sizes(options, SizeF(140f, 100f)).size)
                }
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
            val face = ClassicWidgetViews.face(size)
            val metrics = WidgetSizing.clock(face.width, face.height, context.resources.configuration.fontScale)
            ClassicWidgetViews.clock(context, face, metrics, id).apply {
                setOnClickPendingIntent(android.R.id.background, WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK))
                if (metrics.tall) {
                    val openClock = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
                    setOnClickPendingIntent(R.id.clock_hour, openClock)
                    setOnClickPendingIntent(R.id.clock_minute, openClock)
                } else {
                    setOnClickPendingIntent(R.id.clock_time, WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK))
                }
                // TextClock formats names using the launcher locale. For a language without
                // translations use a numeric date when the launcher supplies the time text.
                if (context.resources.configuration.locales[0].language !in setOf("ru", "en") &&
                    !WidgetTypography.needsClockUpdates(context)) {
                    setCharSequence(R.id.clock_date, "setFormat12Hour", "MM/dd")
                    setCharSequence(R.id.clock_date, "setFormat24Hour", "MM/dd")
                }
                setOnClickPendingIntent(R.id.clock_date, WidgetActionActivity.pending(context, id, WidgetActionActivity.CALENDAR))
            }.let {
                WidgetAppearance.apply(context, it, android.R.id.background, id)
                WidgetTypography.apply(context, it, (face.width - 20f).coerceAtLeast(24f),
                variants = variants, imageCount = 3).also { rendered ->
                    GlassPresentation.finish(context, rendered, id, size.width, size.height, variants)
                } }
        }
        manager.updateAppWidget(id, views)
    }
}
