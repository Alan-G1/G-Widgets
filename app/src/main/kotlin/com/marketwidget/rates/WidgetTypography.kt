package com.marketwidget.rates

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Launcher processes can refuse APK fonts. Send the glyphs as tinted image masks while
 * keeping the original label for accessibility, layout measurements, and click targets. */
internal object WidgetTypography {
    val systemHasFont by lazy { Typeface.create("google-sans", Typeface.NORMAL) != Typeface.DEFAULT }
    fun needsClockUpdates(context: Context) =
        !systemHasFont && context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun liveIds(context: Context, manager: AppWidgetManager): IntArray {
        val digital = manager.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))
        val analog = manager.getAppWidgetIds(ComponentName(context, AnalogClockWidgetProvider::class.java))
        return digital.filter { AnalogClockViews.face(context, it) !in setOf(AnalogFace.DISCS, AnalogFace.PULSE) }.toIntArray() + analog.filter {
            AnalogClockViews.face(context, it) in listOf(AnalogFace.ORBITS, AnalogFace.DATE, AnalogFace.TICKS)
        }.toIntArray()
    }

    fun apply(context: Context, views: RemoteViews, maxWidthDp: Float = 360f, preview: Boolean = false): RemoteViews {
        val root = views.apply(context, FrameLayout(context))
        val font = context.resources.getFont(R.font.google_sans)
        val locale = Locale.forLanguageTag(context.getString(R.string.app_content_language))
        val drawClock = preview || needsClockUpdates(context)
        val now = Date()
        fun visit(view: View) {
            if (view !is ViewGroup || view.visibility == View.GONE) return
            val label = view.getChildAt(0) as? TextView
            val image = view.getChildAt(1) as? ImageView
            val weight = (image?.tag as? String)?.removePrefix("w")?.toIntOrNull()
            if (label != null && image != null && weight != null) {
                val value = if (label is TextClock) {
                    if (!drawClock) {
                        // Restore live text after a permission change or RemoteViews reapply.
                        views.setViewVisibility(image.id, View.GONE)
                        views.setTextColor(label.id, label.currentTextColor)
                        return
                    }
                    val pattern = if (DateFormat.is24HourFormat(context)) label.format24Hour else label.format12Hour
                    SimpleDateFormat(pattern.toString(), locale).format(now)
                } else label.text.toString()
                val mask = mask(context, label, value, Typeface.create(font, weight, false), maxWidthDp)
                views.setTextColor(label.id, Color.TRANSPARENT)
                views.setImageViewBitmap(image.id, mask)
                views.setViewVisibility(image.id, View.VISIBLE)
                return
            }
            for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        visit(root)
        return views
    }

    private fun mask(context: Context, label: TextView, value: String, font: Typeface, maxWidthDp: Float): Bitmap {
        val density = context.resources.displayMetrics.density
        // Cap raster resolution for launchers that ask for many size variants at once.
        val scale = minOf(density, 1.5f)
        val paint = TextPaint(label.paint).apply {
            typeface = font
            color = Color.WHITE
            textSize = label.textSize * scale / density
        }
        val limit = (maxWidthDp * scale).roundToInt().coerceIn(1, 960)
        val width = (ceil(Layout.getDesiredWidth(value, paint)).toInt() + 2).coerceIn(1, limit)
        val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, width)
            .setIncludePad(label.includeFontPadding).setMaxLines(1)
            .setEllipsize(TextUtils.TruncateAt.END).build()
        return Bitmap.createBitmap(width, layout.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
            it.density = (160 * scale).roundToInt()
            layout.draw(Canvas(it))
        }
    }
}
