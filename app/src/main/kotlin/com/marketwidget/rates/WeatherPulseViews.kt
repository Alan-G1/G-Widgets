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

/** Weather Plus uses a pill sized against the natural temperature glyphs. */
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
    fun geometry(context: Context, width: Float, height: Float, unit: WeatherTemperature, edge: Boolean = false): Geometry {
        val face = PulseViews.face(width, height)
        val w = face.width
        val h = face.height
        val density = context.resources.displayMetrics.density
        val inset = (min(w, h) * .075f).coerceAtLeast(1f)
        val gap = (min(w, h) * .04f).coerceAtLeast(1f)
        val usable = (w - inset * 2 - gap).coerceAtLeast(2f)
        val readingHeight = (h - inset * 2).coerceAtLeast(1f)
        // Match a typical horizontal card at this height before spending
        // extra width on larger type. A narrower host can still fit the row.
        val fittingWidth = min(usable, h * 1.5f - inset * 2 - gap).coerceAtLeast(2f)
        val maxPill = fittingWidth * .42f
        val pad = 4f / density
        val p = paint(context, 100f)
        val samples = unit.layoutSamples
        // Only actual cropped ink occupies the temperature box. Measure
        // every supported value at each candidate size, independent of the
        // current reading.
        fun envelope(): Pair<Float, Float> {
            var widthPx = 0
            var heightPx = 0
            for (value in samples) {
                val bounds = ink(p, value)
                widthPx = maxOf(widthPx, bounds.width())
                heightPx = maxOf(heightPx, bounds.height())
            }
            return widthPx / density to heightPx / density
        }
        val (refW, refH) = envelope()
        val preferred = ink(p, "-16°")
        val preferredWidth = preferred.width().coerceAtLeast(1) / density
        val preferredHeight = preferred.height().coerceAtLeast(1) / density
        var low = 0f
        var high = min(min((fittingWidth - pad).coerceAtLeast(1f) * 100f / refW.coerceAtLeast(1f),
            (readingHeight - pad).coerceAtLeast(1f) * 100f / refH.coerceAtLeast(1f)),
            (fittingWidth - pad).coerceAtLeast(1f) * 100f / (preferredWidth + preferredHeight))
        fun circleDiameter(inkHeight: Float) = if (edge) PulseViews.bandHeight(w, h) else (inkHeight * 1.15f)
            .coerceIn(1f, min(maxPill, readingHeight).coerceAtLeast(1f))

        fun fits(px: Float): Boolean {
            p.textSize = px
            val (maxWidth, maxHeight) = envelope()
            val diameter = circleDiameter(maxHeight)
            return maxOf(maxHeight, diameter) + pad <= readingHeight &&
                maxWidth + pad + diameter <= fittingWidth
        }
        repeat(18) {
            val mid = (low + high) / 2f
            if (fits(mid)) low = mid else high = mid
        }
        p.textSize = low.coerceAtLeast(1f)
        val diameter = circleDiameter(envelope().second)
        return Geometry(inset, gap, diameter, diameter, usable - diameter, diameter * .84f,
            p.textSize / density, (h - diameter) / 2f, readingHeight, inset)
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
              unit: WeatherTemperature = WeatherTemperature.displayUnit(temperature), edge: Boolean = false, id: Int? = null): RemoteViews {
        val g = geometry(context, width, height, unit, edge)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val views = RemoteViews(context.packageName, GlassPresentation.layout(context, R.layout.widget_weather_pulse, id))
        val face = PulseViews.face(width, height)
        val density = context.resources.displayMetrics.density
        val p = paint(context, g.textDp * density)
        // Center the entire visible row for short readings without changing
        // the font, pill, icon or inter-element gap. Keep both outer insets.
        val readingWidth = ((ink(p, temperature).width() + 4f) / density)
            .coerceIn(1f, g.temperatureWidth)
        val rowLeft = ((face.width - g.pillWidth - g.gap - readingWidth) / 2f)
            .coerceAtLeast(g.inset)
        views.setViewLayoutWidth(android.R.id.background, face.width, dp)
        views.setViewLayoutHeight(android.R.id.background, face.height, dp)
        // A launcher can reuse the same layout when switching styles. Always
        // restore the circle and zero icon translation in Plus I.
        views.setViewLayoutWidth(R.id.weather_pulse_pill, if (edge) rowLeft + g.pillWidth else g.pillWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_pill, g.height, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_LEFT, if (edge) 0f else rowLeft, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_TOP, g.pillTop, dp)
        views.setInt(R.id.weather_pulse_pill, "setBackgroundResource",
            if (edge) {
                if (GlassPresentation.hasFrame(context, views, id)) R.drawable.glass_weather_plus_edge
                else R.drawable.weather_plus_edge
            } else R.drawable.weather_plus_icon_background)
        // Center the glyph on the semicircle at the trailing end.
        views.setFloat(R.id.weather_pulse_icon, "setTranslationX", if (edge) rowLeft * density / 2f else 0f)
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

    fun preview(context: Context, width: Float, height: Float, edge: Boolean = false): RemoteViews {
        val unit = WeatherSourceSettings.temperature(context)
        return views(context, width, height, unit.format("-16", null), R.drawable.weather_snow, unit = unit, edge = edge)
    }
}
