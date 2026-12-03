package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.min
import kotlin.math.roundToInt

/** Both Pulse faces use the system widget radii. Match the pill to the visible
 * glyph height, not the height of the TextView or the widget. */
internal object WeatherPulseViews {
    data class Geometry(val inset: Float, val gap: Float, val pillWidth: Float,
        val height: Float, val temperatureWidth: Float, val icon: Float, val textDp: Float,
        val pillTop: Float, val readingHeight: Float, val readingTop: Float) {
        val temperatureStart get() = inset + pillWidth + gap
    }

    private fun paint(context: Context, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        textSize = size
        color = Color.WHITE
    }

    private fun ink(paint: Paint, value: String): Rect = Rect().also {
        paint.getTextBounds(value, 0, value.length, it)
    }

    fun geometry(context: Context, width: Float, height: Float, temperature: String): Geometry =
        geometry(context, width, height, WeatherTemperature.displayUnit(temperature))

    /** Fixed size per face and unit, bounded by the longest supported reading.
     * Changing city, temperature or weather condition cannot change this geometry. */
    fun geometry(context: Context, width: Float, height: Float, unit: WeatherTemperature): Geometry {
        val face = PulseViews.face(width, height)
        val w = face.width
        val h = face.height
        val density = context.resources.displayMetrics.density
        val inset = (min(w, h) * .10f).coerceAtLeast(1f)
        val gap = (min(w, h) * .055f).coerceAtLeast(1f)
        val usable = (w - inset * 2 - gap).coerceAtLeast(2f)
        val readingHeight = (h - inset * 2).coerceAtLeast(1f)
        val maxPill = usable * .40f
        val pad = 4f / density
        val p = paint(context, 100f)
        val samples = unit.layoutSamples
        // Determine the widest advance and outline once at a reference size.
        // Include actual glyphs, rather than estimating from character counts.
        val widest = samples.maxByOrNull {
            maxOf(p.measureText(it), ink(p, it).width().toFloat())
        }!!
        val tallest = samples.maxByOrNull { ink(p, it).height() }!!
        val refWidth = maxOf(ink(p, widest).width().toFloat(), p.measureText(widest), 1f)
        val refHeight = ink(p, tallest).height().coerceAtLeast(1).toFloat()
        val preferred = unit.format("-16", null)
        // The approved -16° appearance is an upper bound, not an instruction
        // to enlarge short values. Reserve enough space for every valid value.
        val preferredWidth = maxOf(ink(p, preferred).width().toFloat(), p.measureText(preferred), 1f)
        val preferredHeight = ink(p, preferred).height().coerceAtLeast(1).toFloat()
        var low = 0f
        var high = min(min((usable - pad).coerceAtLeast(1f) * 100f / refWidth,
            (readingHeight - pad).coerceAtLeast(1f) * 100f / refHeight),
            usable * 100f / (preferredWidth + preferredHeight)) * density
        fun fits(px: Float): Boolean {
            p.textSize = px
            // Extra physical pixel room covers hinting and bitmap rounding.
            val inkHeight = maxOf(ink(p, tallest).height().toFloat(), refHeight * px / 100f) / density
            val pill = min(maxPill, inkHeight).coerceAtLeast(1f)
            val needed = maxOf(ink(p, widest).width().toFloat(), p.measureText(widest),
                refWidth * px / 100f) / density + pad
            return inkHeight + pad <= readingHeight && needed + pill <= usable
        }
        repeat(24) {
            val mid = (low + high) / 2f
            if (fits(mid)) low = mid else high = mid
        }
        p.textSize = low.coerceAtLeast(1f)
        val pillHeight = (maxOf(ink(p, tallest).height().toFloat(),
            refHeight * p.textSize / 100f) / density).coerceIn(1f, readingHeight)
        val pill = min(maxPill, pillHeight).coerceAtLeast(1f)
        val reading = usable - pill
        return Geometry(inset, gap, pill, pillHeight, reading, min(pill, pillHeight) * .80f,
            p.textSize / density, (h - pillHeight) / 2f, readingHeight, inset)
    }

    /** Crop to the real outline so its optical center and the pill center coincide.
     * Render directly at screen density, downsampling uniformly only for memory limits. */
    private fun mask(context: Context, value: String, sizeDp: Float, variants: Int): Bitmap {
        val density = context.resources.displayMetrics.density
        var scale = density
        val p = paint(context, sizeDp * scale)
        var bounds = ink(p, value)
        val budget = WidgetRaster.perImage(context, variants, 1)
        while ((bounds.width().coerceAtLeast(1) + 2).toLong() *
            (bounds.height().coerceAtLeast(1) + 2) > budget && scale > .01f) {
            scale = WidgetRaster.fitScale(scale, bounds.width() + 2, bounds.height() + 2, budget) * .97f
            p.textSize = sizeDp * scale
            bounds = ink(p, value)
        }
        val bitmap = WidgetRaster.bitmap(bounds.width() + 2, bounds.height() + 2,
            (160 * scale).roundToInt().coerceAtLeast(1))
        Canvas(bitmap).drawText(value, 1f - bounds.left, 1f - bounds.top, p)
        return bitmap
    }

    fun views(context: Context, width: Float, height: Float, temperature: String,
              icon: Int, variants: Int = 1,
              unit: WeatherTemperature = WeatherTemperature.displayUnit(temperature)): RemoteViews {
        val g = geometry(context, width, height, unit)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val views = RemoteViews(context.packageName, R.layout.widget_weather_pulse)
        val face = PulseViews.face(width, height)
        val density = context.resources.displayMetrics.density
        val p = paint(context, g.textDp * density)
        // Center the entire visible row for short readings without changing
        // the font, pill, icon or inter-element gap. Keep both outer insets.
        val readingWidth = ((maxOf(ink(p, temperature).width().toFloat(),
            p.measureText(temperature)) + 4f) / density).coerceIn(1f, g.temperatureWidth)
        val rowLeft = ((face.width - g.pillWidth - g.gap - readingWidth) / 2f)
            .coerceAtLeast(g.inset)
        views.setViewLayoutWidth(android.R.id.background, face.width, dp)
        views.setViewLayoutHeight(android.R.id.background, face.height, dp)
        views.setViewLayoutWidth(R.id.weather_pulse_pill, g.pillWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_pill, g.height, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_LEFT, rowLeft, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_TOP, g.pillTop, dp)
        views.setViewLayoutWidth(R.id.weather_pulse_icon, g.icon, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_icon, g.icon, dp)
        views.setImageViewResource(R.id.weather_pulse_icon, icon)
        views.setViewLayoutWidth(R.id.weather_pulse_temp_box, readingWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_temp_box, g.readingHeight, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_LEFT, rowLeft + g.pillWidth + g.gap, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_TOP, g.readingTop, dp)
        views.setTextViewText(R.id.weather_pulse_temp, temperature)
        views.setTextViewTextSize(R.id.weather_pulse_temp, dp, g.textDp)
        views.setTextColor(R.id.weather_pulse_temp, Color.TRANSPARENT)
        views.setImageViewBitmap(R.id.weather_pulse_temp_ink, mask(context, temperature, g.textDp, variants))
        views.setViewVisibility(R.id.weather_pulse_temp_ink, android.view.View.VISIBLE)
        return views
    }

    fun preview(context: Context, width: Float, height: Float): RemoteViews {
        val unit = WeatherSourceSettings.temperature(context)
        return views(context, width, height, unit.format("-16", null), R.drawable.weather_snow, unit = unit)
    }
}
