package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal object RateBadge {
    data class Result(val bitmap: Bitmap, val text: String)

    fun change(current: Double?, reference: Double?): Double? {
        if (current == null || reference == null || !current.isFinite() ||
            !reference.isFinite() || current <= 0 || reference <= 0) return null
        return ((current / reference - 1.0) * 100).takeIf { it.isFinite() }
    }

    fun render(context: Context, change: Double?, maxWidthDp: Float = 66f,
               heightDp: Float = 16f, snug: Boolean = false): Result {
        val density = context.resources.displayMetrics.density
        val width = (maxWidthDp * density).roundToInt().coerceAtLeast(1)
        val height = (heightDp * density).roundToInt().coerceAtLeast(1)
        val roundedZero = change != null && abs(change) < .005
        val color = context.getColor(when {
            change == null || roundedZero -> R.color.widget_text_secondary
            change > 0 -> R.color.rates_badge_up
            else -> R.color.rates_badge_down
        })
        val format = DecimalFormat("0.00", DecimalFormatSymbols.getInstance(Locale.getDefault()))
        val text = when {
            change == null -> "—"
            roundedZero -> format.format(0) + "%"
            else -> (if (change > 0) "+" else "−") + format.format(abs(change)) + "%"
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), 500, false)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, if (snug) 11.5f else 10f, context.resources.displayMetrics)
            textAlign = Paint.Align.CENTER
        }
        val horizontalPadding = (if (snug) 11f else 10f) * density
        val available = (width - if (snug) horizontalPadding else 8 * density).coerceAtLeast(1f)
        // Do not stretch glyphs. Shorten very large numbers rather than clipping.
        val display = if (paint.measureText(text) <= available ||
            (snug && abs(change ?: 0.0) < 9999)) text else if (change != null) {
            val short = if (change > 0) ">+" else "<−"
            if (abs(change) >= 9999) short + "9999%" else
                (if (change > 0) "+" else "−") + DecimalFormat("0", DecimalFormatSymbols.getInstance()).format(abs(change)) + "%"
        } else text
        // At elevated accessibility font scales, fit uniformly within the fixed pill.
        val metrics = paint.fontMetrics
        val fontHeight = metrics.descent - metrics.ascent
        val fit = minOf(1f, available / paint.measureText(display).coerceAtLeast(1f), (height - 2 * density).coerceAtLeast(1f) / fontHeight)
        paint.textSize *= fit
        val pillWidth = (paint.measureText(display) + horizontalPadding).coerceIn(1f, width.toFloat())
        val bitmapWidth = if (snug) kotlin.math.ceil(pillWidth).toInt() else width
        val left = if (snug) 0f else width - pillWidth
        val bitmap = WidgetRaster.bitmap(bitmapWidth, height, context.resources.displayMetrics.densityDpi)
        val canvas = Canvas(bitmap)
        paint.color = Color.argb(35, Color.red(color), Color.green(color), Color.blue(color))
        canvas.drawRoundRect(RectF(left, 0f, bitmapWidth.toFloat(), height.toFloat()), height / 2f, height / 2f, paint)
        paint.color = color
        canvas.drawText(display, left + pillWidth / 2, height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        return Result(bitmap, text)
    }
}
