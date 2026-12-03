package com.marketwidget.rates

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.min

/** The Pulse companion uses the same full host background and seconds-pill palette.
 * Exact-size geometry leaves equal outer insets and never stretches the typeface. */
internal object WeatherPulseViews {
    data class Geometry(val inset: Float, val gap: Float, val pillWidth: Float,
        val height: Float, val temperatureWidth: Float, val icon: Float, val textDp: Float) {
        val temperatureStart get() = inset + pillWidth + gap
    }

    fun geometry(context: Context, width: Float, height: Float, temperature: String): Geometry {
        val face = PulseViews.face(width, height)
        val w = face.width
        val h = face.height
        val inset = (min(w, h) * .10f).coerceAtLeast(1f)
        val gap = (min(w, h) * .055f).coerceAtLeast(1f)
        val usable = (w - inset * 2 - gap).coerceAtLeast(2f)
        val innerHeight = (h - inset * 2).coerceAtLeast(1f)
        val pill = usable * .40f
        val reading = usable - pill
        val density = context.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
            textSize = 100f
        }
        val advance = paint.measureText(temperature).coerceAtLeast(1f)
        val line = (paint.descent() - paint.ascent()).coerceAtLeast(1f)
        // Leave physical pixel rounding room for the raster mask and the glyph advances.
        val available = (reading - 4f / density).coerceAtLeast(1f)
        val vertical = (innerHeight - 4f / density).coerceAtLeast(1f)
        val size = min(available * 100f / advance, vertical * 100f / line)
            .coerceAtLeast(1f)
        return Geometry(inset, gap, pill, innerHeight, reading, min(pill, innerHeight) * .78f, size)
    }

    fun views(context: Context, width: Float, height: Float, temperature: String,
              icon: Int, variants: Int = 1): RemoteViews {
        val g = geometry(context, width, height, temperature)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val views = RemoteViews(context.packageName, R.layout.widget_weather_pulse)
        views.setViewLayoutWidth(R.id.weather_pulse_pill, g.pillWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_pill, g.height, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_LEFT, g.inset, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_TOP, g.inset, dp)
        views.setViewLayoutWidth(R.id.weather_pulse_icon, g.icon, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_icon, g.icon, dp)
        views.setImageViewResource(R.id.weather_pulse_icon, icon)
        views.setViewLayoutWidth(R.id.weather_pulse_temp_box, g.temperatureWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_temp_box, g.height, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_LEFT, g.temperatureStart, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_TOP, g.inset, dp)
        views.setTextViewText(R.id.weather_pulse_temp, temperature)
        views.setTextViewTextSize(R.id.weather_pulse_temp, dp, g.textDp)
        return WidgetTypography.apply(context, views, g.temperatureWidth, variants = variants, imageCount = 1)
    }

    fun preview(context: Context, width: Float, height: Float): RemoteViews =
        views(context, width, height, WeatherSourceSettings.temperature(context).format("-8", null),
            R.drawable.weather_snow)
}
