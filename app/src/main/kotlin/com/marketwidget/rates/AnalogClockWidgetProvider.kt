package com.marketwidget.rates

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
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
    DATE("date", R.layout.widget_analog_date, R.string.analog_face_date);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: NUMBERS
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

    fun views(context: Context, face: AnalogFace, side: Float, id: Int? = null, frame: DiscFrame? = null): RemoteViews =
        RemoteViews(context.packageName, face.layout).apply {
            val dp = TypedValue.COMPLEX_UNIT_DIP
            val density = context.resources.displayMetrics.density
            setViewLayoutWidth(R.id.analog_face, side, dp)
            setViewLayoutHeight(R.id.analog_face, side, dp)
            if (id != null) {
                setOnClickPendingIntent(R.id.analog_face,
                    WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK))
            }
            if (face == AnalogFace.NUMBERS || face == AnalogFace.SQUARE_NUMBERS) {
                // Use the same sans-serif-medium as the digital clock and weather.
                val square = face == AnalogFace.SQUARE_NUMBERS
                val textSize = side * if (square) .255f else .21f
                val paint = if (square) Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    this.textSize = textSize * density
                } else null
                val metrics = paint?.fontMetricsInt
                val bounds = Rect()
                paint?.getTextBounds("0", 0, 1, bounds)
                val capHeight = bounds.height()
                val numerals = listOf(
                    Triple("12", R.id.analog_number_12, RemoteViews.MARGIN_TOP),
                    Triple("3", R.id.analog_number_3, RemoteViews.MARGIN_END),
                    Triple("6", R.id.analog_number_6, RemoteViews.MARGIN_BOTTOM),
                    Triple("9", R.id.analog_number_9, RemoteViews.MARGIN_START)
                )
                numerals.forEach { (number, numberId, margin) ->
                    val vertical = margin == RemoteViews.MARGIN_TOP || margin == RemoteViews.MARGIN_BOTTOM
                    setViewLayoutWidth(numberId, side * if (vertical) .40f else .28f, dp)
                    setViewLayoutHeight(numberId, side * .28f, dp)
                    setTextViewTextSize(numberId, dp, textSize)
                    var inset = side * .02f
                    if (paint != null && metrics != null) {
                        // TextView centers the font line. Center the numeral's visible bounds on the dial.
                        paint.getTextBounds(number, 0, number.length, bounds)
                        val shiftY = ((metrics.ascent + metrics.descent) / 2f - bounds.exactCenterY()) / density
                        val heightCorrection = (bounds.height() - capHeight) / (2f * density)
                        when (margin) {
                            RemoteViews.MARGIN_TOP -> inset += shiftY + heightCorrection
                            RemoteViews.MARGIN_BOTTOM -> inset += -shiftY + heightCorrection
                            else -> setViewLayoutMargin(numberId, RemoteViews.MARGIN_TOP, shiftY, dp)
                        }
                    }
                    setViewLayoutMargin(numberId, margin, inset, dp)
                }
            }
            if (face == AnalogFace.ORBITS) setTextViewTextSize(R.id.orbit_time, dp, side * .17f)
            if (face == AnalogFace.DISCS) (frame ?: DiscFrame(context, LocalTime.now())).apply(this, side)
            if (face == AnalogFace.DATE || face == AnalogFace.TICKS) {
                val square = face == AnalogFace.TICKS
                setViewLayoutWidth(R.id.analog_date, side * .25f, dp)
                setViewLayoutHeight(R.id.analog_date, side * .145f, dp)
                setViewLayoutMargin(R.id.analog_date, RemoteViews.MARGIN_END, side * .055f, dp)
                // Fit the full date or day of month inside the shared window proportions.
                setTextViewTextSize(R.id.analog_date, dp, side * if (square) .085f else .10f)
                if (id != null) {
                    setOnClickPendingIntent(R.id.analog_date,
                        WidgetActionActivity.pending(context, id, WidgetActionActivity.CALENDAR))
                }
            }
        }

    fun render(context: Context, manager: AppWidgetManager, id: Int, options: Bundle, frame: DiscFrame? = null) {
        val selected = face(context, id)
        val layers = if (selected == AnalogFace.DISCS) frame ?: DiscFrame(context, LocalTime.now()) else null
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, SizeF(120f, 120f)) { size ->
            views(context, selected, side(size.width, size.height), id, layers)
        })
    }
}

class AnalogClockWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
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
        AnalogClockViews.delete(context, ids)
        DiscUpdates.schedule(context)
        super.onDeleted(context, ids)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val faces = oldIds.map { AnalogClockViews.face(context, it) }
        AnalogClockViews.delete(context, oldIds)
        newIds.zip(faces).forEach { (id, face) -> AnalogClockViews.save(context, id, face) }
        super.onRestored(context, oldIds, newIds)
    }
}
