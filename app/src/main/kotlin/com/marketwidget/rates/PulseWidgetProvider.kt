package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.roundToInt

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
    internal data class Metrics(val side: Float, val hour: Float, val minute: Float,
        val second: Float, val inset: Float, val gap: Float)

    fun metrics(width: Float, height: Float): Metrics {
        val side = if (width.isFinite() && height.isFinite() && width > 0 && height > 0)
            minOf(width, height) else 120f
        return Metrics(side, side * .83f, side * .40f, side * .235f, side * .055f, side * .035f)
    }

    fun live(context: Context, width: Float, height: Float, id: Int? = null): RemoteViews {
        // The launcher can reject APK fonts even when the XML points at them.
        // Prefer its Google Sans family where installed; the bundled-font variant
        // is experimental until verified in a separate launcher process.
        val layout = if (WidgetTypography.systemHasFont) R.layout.widget_pulse
            else R.layout.widget_pulse_bundled
        return sized(context, layout, metrics(width, height)).apply {
            if (id != null) {
                val action = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
                setOnClickPendingIntent(android.R.id.background, action)
                setOnClickPendingIntent(R.id.pulse_hour, action)
                setOnClickPendingIntent(R.id.pulse_minute, action)
                setOnClickPendingIntent(R.id.pulse_second, action)
            }
        }
    }

    fun preview(context: Context): RemoteViews =
        WidgetTypography.apply(context, sized(context, R.layout.widget_pulse_preview,
            metrics(120f, 120f)), 120f, preview = true)

    private fun sized(context: Context, layout: Int, m: Metrics) =
        RemoteViews(context.packageName, layout).apply {
            val dp = TypedValue.COMPLEX_UNIT_DIP
            setViewLayoutWidth(R.id.pulse_face, m.side, dp)
            setViewLayoutHeight(R.id.pulse_face, m.side, dp)
            val pad = (m.inset * context.resources.displayMetrics.density).roundToInt()
            setViewPadding(R.id.pulse_face, pad, pad, pad, pad)
            setViewLayoutMargin(R.id.pulse_right, RemoteViews.MARGIN_START, m.gap, dp)
            setViewLayoutMargin(R.id.pulse_seconds_box, RemoteViews.MARGIN_TOP, m.gap, dp)
            setTextViewTextSize(R.id.pulse_hour, dp, m.hour)
            setTextViewTextSize(R.id.pulse_minute, dp, m.minute)
            setTextViewTextSize(R.id.pulse_second, dp, m.second)
        }
}
