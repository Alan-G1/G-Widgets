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

    fun geometry(context: Context, width: Float, height: Float, temperature: String): Geometry {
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
        val ref = ink(p, temperature)
        val refWidth = maxOf(ref.width().toFloat(), p.measureText(temperature), 1f)
        val refHeight = ref.height().coerceAtLeast(1).toFloat()
        // Binary search the largest natural size that fits alongside a pill
        // no wider than its visible height, or 40% of the available width.
        var low = 0f
        var high = min((usable - pad).coerceAtLeast(1f) * 100f / refWidth,
            (readingHeight - pad).coerceAtLeast(1f) * 100f / refHeight) * density
        fun fits(px: Float): Boolean {
            p.textSize = px
            val b = ink(p, temperature)
            val inkHeight = b.height() / density
            val pill = min(maxPill, inkHeight).coerceAtLeast(1f)
            val needed = maxOf(b.width().toFloat(), p.measureText(temperature)) / density + pad
            return inkHeight + pad <= readingHeight && needed + pill <= usable
        }
        repeat(24) {
            val mid = (low + high) / 2f
            if (fits(mid)) low = mid else high = mid
        }
        p.textSize = low.coerceAtLeast(1f)
        val pillHeight = (ink(p, temperature).height() / density).coerceIn(1f, readingHeight)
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
              icon: Int, variants: Int = 1): RemoteViews {
        val g = geometry(context, width, height, temperature)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val views = RemoteViews(context.packageName, R.layout.widget_weather_pulse)
        val face = PulseViews.face(width, height)
        views.setViewLayoutWidth(android.R.id.background, face.width, dp)
        views.setViewLayoutHeight(android.R.id.background, face.height, dp)
        views.setViewLayoutWidth(R.id.weather_pulse_pill, g.pillWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_pill, g.height, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_LEFT, g.inset, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_pill, RemoteViews.MARGIN_TOP, g.pillTop, dp)
        views.setViewLayoutWidth(R.id.weather_pulse_icon, g.icon, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_icon, g.icon, dp)
        views.setImageViewResource(R.id.weather_pulse_icon, icon)
        views.setViewLayoutWidth(R.id.weather_pulse_temp_box, g.temperatureWidth, dp)
        views.setViewLayoutHeight(R.id.weather_pulse_temp_box, g.readingHeight, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_LEFT, g.temperatureStart, dp)
        views.setViewLayoutMargin(R.id.weather_pulse_temp_box, RemoteViews.MARGIN_TOP, g.readingTop, dp)
        views.setTextViewText(R.id.weather_pulse_temp, temperature)
        views.setTextViewTextSize(R.id.weather_pulse_temp, dp, g.textDp)
        views.setTextColor(R.id.weather_pulse_temp, Color.TRANSPARENT)
        views.setImageViewBitmap(R.id.weather_pulse_temp_ink, mask(context, temperature, g.textDp, variants))
        views.setViewVisibility(R.id.weather_pulse_temp_ink, android.view.View.VISIBLE)
        return views
    }

    fun preview(context: Context, width: Float, height: Float): RemoteViews =
        views(context, width, height, WeatherSourceSettings.temperature(context).format("-8", null),
            R.drawable.weather_snow)
}
