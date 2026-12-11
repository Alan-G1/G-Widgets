package com.marketwidget.rates

import android.content.Context
import android.view.View
import android.widget.RemoteViews

/** Material layouts remain unchanged. Glass layouts add only a background image and a hideable foreground. */
internal object GlassPresentation {
    enum class Shape { WIDGET, PILL, CIRCLE, SQUARE }
    private data class Spec(val material: Int, val glass: Int, val background: Int, val shape: Shape)
    private val specs = listOf(
        Spec(R.layout.widget_rates, R.layout.glass_widget_rates, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_focus_compact, R.layout.glass_widget_focus_compact, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_focus_duo, R.layout.glass_widget_focus_duo, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_focus_extended, R.layout.glass_widget_focus_extended, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_clock, R.layout.glass_widget_clock, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_clock_square, R.layout.glass_widget_clock_square, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_clock_tall, R.layout.glass_widget_clock_tall, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_pulse, R.layout.glass_widget_pulse, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_pulse_bundled, R.layout.glass_widget_pulse_bundled, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_weather, R.layout.glass_widget_weather, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_weather_square, R.layout.glass_widget_weather_square, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_weather_tall, R.layout.glass_widget_weather_tall, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_weather_pulse, R.layout.glass_widget_weather_pulse, R.drawable.widget_background, Shape.WIDGET),
        Spec(R.layout.widget_search_classic, R.layout.glass_widget_search_classic, R.drawable.search_background, Shape.PILL),
        Spec(R.layout.widget_search_plus, R.layout.glass_widget_search_plus, R.drawable.search_background, Shape.PILL),
        Spec(R.layout.widget_analog_numbers, R.layout.glass_widget_analog_numbers, R.drawable.analog_dial_numbers, Shape.CIRCLE),
        Spec(R.layout.widget_analog_date, R.layout.glass_widget_analog_date, R.drawable.analog_dial_date, Shape.CIRCLE),
        Spec(R.layout.widget_analog_digit_discs, R.layout.glass_widget_analog_digit_discs, R.drawable.analog_dial_discs, Shape.SQUARE),
        Spec(R.layout.widget_analog_orbits, R.layout.glass_widget_analog_orbits, R.drawable.analog_dial_discs, Shape.SQUARE),
        Spec(R.layout.widget_analog_square_numbers, R.layout.glass_widget_analog_square_numbers, R.drawable.analog_dial_discs, Shape.SQUARE),
        Spec(R.layout.widget_analog_ticks, R.layout.glass_widget_analog_ticks, R.drawable.analog_dial_discs, Shape.SQUARE)
    )
    private val previewOnly = ThreadLocal<Boolean>()
    fun <T> materialPreview(block: () -> T): T {
        val old = previewOnly.get()
        previewOnly.set(true)
        return try { block() } finally { if (old == null) previewOnly.remove() else previewOnly.set(old) }
    }
    fun layout(context: Context, material: Int, id: Int?): Int {
        if (id == null || previewOnly.get() == true || !ClockGlass.active || !WidgetAppearance.isGlass(context, id)) return material
        return specs.firstOrNull { it.material == material }?.glass ?: material
    }
    fun paddingTarget(views: RemoteViews): Int =
        if (specs.any { it.glass == views.layoutId }) R.id.glass_content else android.R.id.background
    fun radius(context: Context, shape: Shape, width: Float, height: Float): Float = when (shape) {
        Shape.WIDGET -> context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        Shape.PILL, Shape.CIRCLE -> minOf(width, height) / 2f
        // The launcher may enforce its own corner clip, even on an analog face.
        // Keep the entire highlighted rim inside that outline.
        Shape.SQUARE -> maxOf(minOf(width, height) * .14f,
            context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) +
                context.resources.displayMetrics.density * 2f).coerceAtMost(minOf(width, height) / 2f)
    }
    // Draw the highlight on the texture's own silhouette. The square's
    // enlarged radius above already avoids clipping by the launcher.
    // An extra inset creates a second visible contour on contrasting wallpaper.
    fun rimInset(context: Context, shape: Shape): Float = 0f

    fun hasFrame(context: Context, views: RemoteViews, id: Int?): Boolean {
        if (id == null || ClockGlass.clearing == id) return false
        val spec = specs.firstOrNull { it.glass == views.layoutId } ?: return false
        val frame = ClockGlass.frames[id] ?: return false
        return frame.steps == WidgetAppearance.blur(context, id) && frame.position.shape == spec.shape
    }

    fun shape(layout: Int): Shape = specs.firstOrNull { it.material == layout || it.glass == layout }?.shape ?: Shape.WIDGET

    private fun innerIds(material: Int): IntArray = when (material) {
        R.layout.widget_rates -> intArrayOf(R.id.refresh_button)
        R.layout.widget_search_classic -> intArrayOf(R.id.search_pill_content)
        R.layout.widget_search_plus -> intArrayOf(R.id.search_ai, R.id.search_pill_content)
        R.layout.widget_focus_duo, R.layout.widget_focus_extended -> intArrayOf(
            R.id.focus_extra_1, R.id.focus_extra_2, R.id.focus_period_day, R.id.focus_period_week,
            R.id.focus_period_month, R.id.focus_period_quarter, R.id.focus_period_year,
            R.id.focus_period_next, R.id.focus_period_footer_next)
        R.layout.widget_pulse, R.layout.widget_pulse_bundled -> intArrayOf(R.id.pulse_minute_pill)
        R.layout.widget_weather_pulse -> intArrayOf(R.id.weather_pulse_pill)
        R.layout.widget_analog_date, R.layout.widget_analog_ticks -> intArrayOf(R.id.analog_date)
        R.layout.widget_analog_digit_discs -> intArrayOf(R.id.disc_window)
        else -> intArrayOf()
    }

    /** Reuse the untouched captured frame; tint only the surface inside its existing rim. */
    private fun tintedFrame(context: Context, frame: ClockGlass.Frame): android.graphics.Bitmap {
        val bounds = frame.position.bounds
        val scale = minOf(frame.bitmap.width.toFloat() / bounds.width().coerceAtLeast(1),
            frame.bitmap.height.toFloat() / bounds.height().coerceAtLeast(1))
        val r = radius(context, frame.position.shape, bounds.width().toFloat(), bounds.height().toFloat()) * scale
        return GlassTint.apply(frame.bitmap, r, WidgetAppearance.glassTone(context), WidgetAppearance.glassTint(context))
    }

    /** Called after all geometry and content actions. One composed background per size. */
    fun finish(context: Context, views: RemoteViews, id: Int?, width: Float, height: Float, variants: Int = 1) {
        if (id == null) return
        val spec = specs.firstOrNull { it.glass == views.layoutId } ?: return
        val ids = innerIds(spec.material)
        if (ids.isEmpty()) {
            if (hasFrame(context,views,id)) GlassPalette.apply(context,views,WidgetAppearance.glassTone(context))
            return
        }
        for (panelId in ids) views.setColorStateList(panelId, "setBackgroundTintList", 0)
        if (spec.material == R.layout.widget_analog_digit_discs) {
            views.setImageViewBitmap(R.id.glass_disc_window, null)
            views.setViewVisibility(R.id.glass_disc_window, View.GONE)
        }
        if (!hasFrame(context, views, id)) {
            if (ClockGlass.clearing != id) runCatching { GlassPanels.restoreInk(context,views,ids) }
            return
        }
        val captured = ClockGlass.frames[id] ?: return
        val frame = tintedFrame(context, captured)
        val face = if (spec.shape == Shape.CIRCLE || spec.shape == Shape.SQUARE) R.id.analog_face else android.R.id.background
        try {
            val excluded = if (spec.material == R.layout.widget_search_plus) SearchWidgets.glassExcluded(SearchWidgets.style(context,id)) else emptySet()
            GlassPanels.apply(context, views, face, frame, width, height, variants, excluded)
        } catch (failure: RuntimeException) {
            // Never blank the widget if a host-specific layout cannot be measured.
            for (panelId in ids) views.setColorStateList(panelId, "setBackgroundTintList", 0)
            if (spec.material == R.layout.widget_analog_digit_discs)
                views.setViewVisibility(R.id.glass_disc_window, View.GONE)
            views.setImageViewBitmap(R.id.glass_texture, frame)
        }
    }

    fun apply(context: Context, views: RemoteViews, backgroundId: Int, id: Int): Boolean {
        val spec = specs.firstOrNull { it.glass == views.layoutId } ?: return false
        val clearing = ClockGlass.clearing == id
        val frame = ClockGlass.frames[id]?.takeIf {
            it.steps == WidgetAppearance.blur(context, id) && it.position.shape == spec.shape
        }
        val bitmap = if (clearing) null else frame?.bitmap
        views.setContentDescription(backgroundId, ClockGlass.marker(id, spec.shape, clearing))
        views.setInt(backgroundId, "setBackgroundResource", if (clearing || bitmap != null) 0 else spec.background)
        views.setColorStateList(backgroundId, "setBackgroundTintList",
            if (clearing || bitmap != null) 0 else WidgetAppearance.colorResource(WidgetAppearance.effective(context, id)))
        views.setViewVisibility(R.id.glass_content, if (clearing) View.INVISIBLE else View.VISIBLE)
        if (bitmap == null || innerIds(spec.material).isEmpty())
            views.setImageViewBitmap(R.id.glass_texture, if (bitmap == null) null else tintedFrame(context, requireNotNull(frame)))
        views.setViewVisibility(R.id.glass_texture, if (bitmap == null) View.GONE else View.VISIBLE)
        if (spec.material == R.layout.widget_pulse || spec.material == R.layout.widget_pulse_bundled) {
            if (AnalogClockViews.face(context, id) == AnalogFace.PULSE_II && bitmap != null)
                views.setInt(R.id.pulse_minute_pill, "setBackgroundResource", R.drawable.glass_clock_plus_square)
        }
        return true
    }
}
