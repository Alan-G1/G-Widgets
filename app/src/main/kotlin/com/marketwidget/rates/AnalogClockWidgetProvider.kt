package com.marketwidget.rates

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import java.time.LocalTime

internal enum class AnalogFace(val key: String, val layout: Int, val label: Int) {
    TICKS("ticks", R.layout.widget_analog_ticks, R.string.analog_face_ticks),
    SQUARE_NUMBERS("square_numbers", R.layout.widget_analog_square_numbers, R.string.analog_face_square_numbers),
    ORBITS("orbits", R.layout.widget_analog_orbits, R.string.analog_face_orbits),
    DISCS("digit_discs", R.layout.widget_analog_digit_discs, R.string.analog_face_discs),
    NUMBERS("numbers", R.layout.widget_analog_numbers, R.string.analog_face_numbers),
    DATE("date", R.layout.widget_analog_date, R.string.analog_face_date),
    PULSE("pulse", R.layout.widget_pulse, R.string.pulse_widget_name),
    PULSE_II("pulse_ii", R.layout.widget_pulse, R.string.clock_plus_ii);

    val isPulse get() = this == PULSE || this == PULSE_II

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: NUMBERS
        // The null option is the classic digital face. DISCS stays in this enum for
        // compatibility with saved widget IDs, not as an analog picker choice.
        fun pickerChoices(digital: Boolean, legacyDiscs: Boolean = false): List<AnalogFace?> =
            if (digital) if (legacyDiscs) listOf(PULSE, PULSE_II, null, DISCS) else listOf(PULSE, PULSE_II, null)
            else entries.filter { it != DISCS && !it.isPulse }
    }
}

internal object AnalogClockViews {
    private fun prefs(context: Context) =
        context.getSharedPreferences("analog_clock_faces", Context.MODE_PRIVATE)

    fun face(context: Context, id: Int) = AnalogFace.fromKey(prefs(context).getString(id.toString(), null))

    fun save(context: Context, id: Int, face: AnalogFace) =
        prefs(context).edit().putString(id.toString(), face.key).apply()

    fun delete(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { edit.remove(it.toString()) }
        edit.apply()
    }

    fun side(width: Float, height: Float): Float =
        if (width.isFinite() && height.isFinite() && width > 0 && height > 0)
            minOf(width, height, 240f) else 120f

    fun views(context: Context, face: AnalogFace, side: Float, id: Int? = null, frame: DiscFrame? = null,
              rasterSide: Float = side, variants: Int = 1): RemoteViews =
        RemoteViews(context.packageName, GlassPresentation.layout(context, face.layout, id)).apply {
            val dp = TypedValue.COMPLEX_UNIT_DIP
            setViewLayoutWidth(R.id.analog_face, side, dp)
            setViewLayoutHeight(R.id.analog_face, side, dp)
            if (id != null) {
                WidgetAppearance.apply(context, this, R.id.analog_face, id)
                setOnClickPendingIntent(R.id.analog_face,
                    WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK))
            }
            if (face == AnalogFace.NUMBERS || face == AnalogFace.SQUARE_NUMBERS) {
                val square = face == AnalogFace.SQUARE_NUMBERS
                val textSize = side * if (square) .255f else .21f
                DialNumerals.apply(context, this, side, textSize, variants)
            }
            if (face == AnalogFace.ORBITS) setTextViewTextSize(R.id.orbit_time, dp, side * .17f)
            if (face == AnalogFace.DISCS) (frame ?: DiscFrame(context, LocalTime.now())).apply(this, side, rasterSide)
            if (face == AnalogFace.DATE || face == AnalogFace.TICKS) {
                val square = face == AnalogFace.TICKS
                setViewLayoutWidth(R.id.analog_date_box, side * .25f, dp)
                setViewLayoutHeight(R.id.analog_date_box, side * .145f, dp)
                setViewLayoutMargin(R.id.analog_date_box, RemoteViews.MARGIN_END, side * .055f, dp)
                // Fit the full date or day of month inside the shared window proportions.
                setTextViewTextSize(R.id.analog_date, dp, side * if (square) .085f else .10f)
                if (id != null) {
                    setOnClickPendingIntent(R.id.analog_date,
                        WidgetActionActivity.pending(context, id, WidgetActionActivity.CALENDAR))
                }
            }
        }.let { if (face == AnalogFace.DISCS) it else WidgetTypography.apply(context, it, side, preview = id == null, variants = variants, imageCount = 5) }
            .also { GlassPresentation.finish(context, it, id, side, side, variants) }

    fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle,
               frame: DiscFrame? = null, forcedFace: AnalogFace? = null) {
        val selected = (forcedFace ?: face(context, id)).let { if (it.isPulse) AnalogFace.NUMBERS else it }
        val layers = if (selected == AnalogFace.DISCS) frame ?: DiscFrame(context, LocalTime.now()) else null
        val fallback = SizeF(120f, 120f)
        val sizes = AdaptiveWidgetViews.sizes(options, fallback)
        val rasterSide = sizes.maxOf { side(it.width, it.height) }
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, fallback) { size ->
            views(context, selected, side(size.width, size.height), id, layers, rasterSide, sizes.size)
        })
    }
}

class AnalogClockWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCALE_CHANGED -> {
                val manager = AppWidgetManager.getInstance(context)
                WidgetRenderer.updateAll(context)
                WeatherWidgets.ids(context).forEach { WeatherWidgets.render(context, it) }
                for (provider in listOf(ClockWidgetProvider(), this, DiscsWidgetProvider())) {
                    val ids = manager.getAppWidgetIds(android.content.ComponentName(context, provider.javaClass))
                    provider.onUpdate(context, manager, ids)
                }
                WidgetPreviews.publish(context)
            }
            DiscUpdates.RECHECK -> DiscUpdates.recheck(context)
            DiscUpdates.TICK -> DiscUpdates.refresh(context, intent.getLongExtra("due", 0L))
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                DiscUpdates.refresh(context, 0L)
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { AnalogClockViews.render(context, manager, it, manager.getAppWidgetOptions(it)) }
        DiscUpdates.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        AnalogClockViews.render(context, manager, id, newOptions ?: manager.getAppWidgetOptions(id))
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
        val faces = oldIds.map { AnalogClockViews.face(context, it) }
        AnalogClockViews.delete(context, oldIds)
        newIds.zip(faces).forEach { (id, face) -> AnalogClockViews.save(context, id, face) }
        super.onRestored(context, oldIds, newIds)
    }
}
