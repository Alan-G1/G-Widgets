package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

/** A clock hosted by the launcher: no timer, service or alarm in the app process. */
class PulseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it, manager.getAppWidgetOptions(it)) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?
    ) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        render(context, manager, id, newOptions ?: manager.getAppWidgetOptions(id))
    }

    private fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(120f, 120f)) { size ->
            PulseViews.live(context, size.width, size.height, id)
        })
    }
}

internal object PulseViews {
    const val UNITS = 240
    enum class Part(val id: Int, val x: Int, val y: Int, val width: Int, val height: Int,
                    val fontSize: Int, val weight: Int) {
        HOUR(R.id.pulse_hour, 6, 58, 128, 124, 90, 700),
        MINUTE(R.id.pulse_minute, 136, 50, 96, 84, 63, 700),
        SECOND(R.id.pulse_second, 140, 136, 88, 54, 37, 500)
    }

    fun side(width: Float, height: Float): Float =
        if (width.isFinite() && height.isFinite() && width > 0 && height > 0) minOf(width, height)
        else 120f

    fun square(views: RemoteViews, side: Float) = views.apply {
        setViewLayoutWidth(android.R.id.background, side, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutHeight(android.R.id.background, side, TypedValue.COMPLEX_UNIT_DIP)
    }

    fun live(context: Context, width: Float, height: Float, id: Int? = null): RemoteViews {
        // The launcher can reject APK fonts even when the XML points at them.
        // Prefer its Google Sans family where installed; the bundled-font variant
        // is experimental until verified in a separate launcher process.
        val layout = if (WidgetTypography.systemHasFont) R.layout.widget_pulse
            else R.layout.widget_pulse_bundled
        val side = side(width, height)
        val unit = side / UNITS
        val dp = TypedValue.COMPLEX_UNIT_DIP
        return square(RemoteViews(context.packageName, layout), side).apply {
            for (part in Part.entries) {
                setViewLayoutWidth(part.id, part.width * unit, dp)
                setViewLayoutHeight(part.id, part.height * unit, dp)
                setViewLayoutMargin(part.id, RemoteViews.MARGIN_LEFT, part.x * unit, dp)
                setViewLayoutMargin(part.id, RemoteViews.MARGIN_TOP, part.y * unit, dp)
                setTextViewTextSize(part.id, dp, part.fontSize * unit)
            }
            if (id != null) {
                val action = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
                setOnClickPendingIntent(android.R.id.background, action)
                setOnClickPendingIntent(R.id.pulse_hour, action)
                setOnClickPendingIntent(R.id.pulse_minute, action)
                setOnClickPendingIntent(R.id.pulse_second, action)
            }
        }
    }

    fun preview(context: Context) = RemoteViews(context.packageName, R.layout.widget_pulse_preview)
}
