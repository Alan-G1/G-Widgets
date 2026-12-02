package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.floor
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

/** The launcher updates the time, including seconds, without app timers or services. */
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
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(120f, 80f)) { size ->
            PulseViews.live(context, size.width, size.height, id)
        })
    }
}

internal object PulseViews {
    const val WIDTH = 240
    const val HEIGHT = 160
    enum class Part(val id: Int, val x: Int, val y: Int, val width: Int, val height: Int,
                    val fontSize: Int, val weight: Int) {
        HOUR(R.id.pulse_hour, 6, 8, 134, 144, 100, 700),
        MINUTE(R.id.pulse_minute, 140, 8, 92, 76, 62, 700),
        SECOND(R.id.pulse_second, 144, 86, 84, 58, 38, 500)
    }

    data class Face(val width: Float, val height: Float) {
        val xScale get() = width / WIDTH
        val yScale get() = height / HEIGHT
        val fontScale get() = minOf(xScale, yScale)
    }

    // Fill the available width; never expand vertically to a square. Existing
    // 2x2 instances retain their launcher cell until removed/re-added as 2x1.
    fun face(width: Float, height: Float): Face {
        if (!width.isFinite() || !height.isFinite() || width <= 0 || height <= 0)
            return Face(120f, 80f)
        return Face(width, minOf(height, width * HEIGHT / WIDTH))
    }

    // Measure the actual bundled font and the possible launcher font fallbacks.
    // The full line metrics, not just the visible digit outline, must fit a TextClock.
    private fun fittedFontSizes(context: Context, face: Face): Map<Part, Float> {
        val density = context.resources.displayMetrics.density
        val families = listOf(context.resources.getFont(R.font.google_sans),
            Typeface.create("google-sans", Typeface.NORMAL), Typeface.DEFAULT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { fontFeatureSettings = "tnum" }
        return Part.entries.associateWith { part ->
            val nominalPx = part.fontSize * face.fontScale * density
            val availableWidth = (floor(part.width * face.xScale * density) - 2f).coerceAtLeast(1f)
            val availableHeight = (floor(part.height * face.yScale * density) - 2f).coerceAtLeast(1f)
            var ratio = 1f
            for (family in families) {
                paint.typeface = Typeface.create(family, part.weight, false)
                paint.textSize = nominalPx
                val lineHeight = paint.descent() - paint.ascent()
                val maxWidth = (0..(if (part == Part.HOUR) 23 else 59)).maxOf {
                    paint.measureText(it.toString().padStart(2, '0'))
                }
                ratio = minOf(ratio, availableHeight / lineHeight.coerceAtLeast(1f),
                    availableWidth / maxWidth.coerceAtLeast(1f))
            }
            // Round down in physical pixels, leaving room for launcher layout rounding.
            floor(nominalPx * ratio).coerceAtLeast(1f) / density
        }
    }

    private fun sized(context: Context, views: RemoteViews, face: Face) = views.apply {
        val sizes = fittedFontSizes(context, face)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        setViewLayoutWidth(android.R.id.background, face.width, dp)
        setViewLayoutHeight(android.R.id.background, face.height, dp)
        for (part in Part.entries) {
            setViewLayoutWidth(part.id, part.width * face.xScale, dp)
            setViewLayoutHeight(part.id, part.height * face.yScale, dp)
            setViewLayoutMargin(part.id, RemoteViews.MARGIN_LEFT, part.x * face.xScale, dp)
            setViewLayoutMargin(part.id, RemoteViews.MARGIN_TOP, part.y * face.yScale, dp)
            setTextViewTextSize(part.id, dp, sizes.getValue(part))
        }
    }

    fun live(context: Context, width: Float, height: Float, id: Int? = null): RemoteViews {
        // RemoteViews may reject bundled font resources in another process.
        // Prefer system Google Sans where installed, request the bundled family elsewhere.
        val layout = if (WidgetTypography.systemHasFont) R.layout.widget_pulse
            else R.layout.widget_pulse_bundled
        return sized(context, RemoteViews(context.packageName, layout), face(width, height)).apply {
            if (id != null) {
                val action = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
                setOnClickPendingIntent(android.R.id.background, action)
                Part.entries.forEach { setOnClickPendingIntent(it.id, action) }
            }
        }
    }

    fun preview(context: Context) = RemoteViews(context.packageName, R.layout.widget_pulse_preview)
}
