package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import android.widget.RemoteViews
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val DIAL_PIXELS = 300
private const val DIGIT_SIZE = .112f
private const val WINDOW_WIDTH = .44f
private const val WINDOW_HEIGHT = .15f
private const val WINDOW_END_MARGIN = .026f
private val timeDescription = DateTimeFormatter.ofPattern("HH:mm")

/** Geometry of the approved drawing, measured in fractions of the side of the square. */
internal enum class DigitDisc(val count: Int, val radius: Float, val pitch: Float,
                              val flipper: Int, val first: Int, val second: Int) {
    HOUR_TENS(3, .130f, 60f, R.id.disc_hour_tens, R.id.disc_hour_tens_a, R.id.disc_hour_tens_b),
    HOUR_UNITS(10, .213f, -36f, R.id.disc_hour_units, R.id.disc_hour_units_a, R.id.disc_hour_units_b),
    MINUTE_TENS(6, .314f, 24f, R.id.disc_minute_tens, R.id.disc_minute_tens_a, R.id.disc_minute_tens_b),
    MINUTE_UNITS(10, .395f, 21f, R.id.disc_minute_units, R.id.disc_minute_units_a, R.id.disc_minute_units_b);

    fun active(time: LocalTime): Int = when (this) {
        HOUR_TENS -> time.hour / 10
        HOUR_UNITS -> time.hour % 10
        MINUTE_TENS -> time.minute / 10
        MINUTE_UNITS -> time.minute % 10
    }

    fun angle(digit: Int, active: Int) = (digit - active) * pitch
}

/** Natural Google Sans: Medium on the rotating rings, Bold in the time window. */
internal class DiscFrame(context: Context, private val time: LocalTime, previousMinute: LocalTime? = null) {
    companion object {
        const val RING_WEIGHT = 500
        const val READOUT_WEIGHT = 700
    }
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = android.graphics.Typeface.create(context.resources.getFont(R.font.google_sans), RING_WEIGHT, false)
        textAlign = Paint.Align.CENTER
        textSize = DIAL_PIXELS * DIGIT_SIZE
    }
    private val readoutPen = Paint(pen).apply {
        typeface = android.graphics.Typeface.create(context.resources.getFont(R.font.google_sans),
            READOUT_WEIGHT, false)
    }
    private val readoutBaseline = Rect().let { digit ->
        readoutPen.getTextBounds("0", 0, 1, digit)
        -digit.exactCenterY()
    }
    private val baseline = Rect().let { digit ->
        pen.getTextBounds("0", 0, 1, digit)
        -digit.exactCenterY()
    }
    private val layers = DigitDisc.entries.map { disc ->
        val active = disc.active(time)
        Layer(disc, active, drawDisc(disc, active), previousMinute != null && disc.active(previousMinute) != active)
    }
    private data class Layer(val disc: DigitDisc, val digit: Int, val bitmap: Bitmap, val turns: Boolean)

    // Share the same bitmap objects across all launcher sizes and instances in the update.
    private val readout = Bitmap.createBitmap((DIAL_PIXELS * WINDOW_WIDTH).roundToInt(),
        (DIAL_PIXELS * WINDOW_HEIGHT).roundToInt(), Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        val windowStart = 1f - WINDOW_END_MARGIN - WINDOW_WIDTH
        canvas.translate((.5f - windowStart) * DIAL_PIXELS, bitmap.height / 2f)
        for ((disc, digit) in layers) {
            canvas.drawText(digit.toString(), DIAL_PIXELS * disc.radius, readoutBaseline, readoutPen)
        }
    }

    private fun drawDisc(disc: DigitDisc, active: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(DIAL_PIXELS, DIAL_PIXELS, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.translate(DIAL_PIXELS / 2f, DIAL_PIXELS / 2f)
        for (digit in 0 until disc.count) {
            canvas.save()
            canvas.rotate(disc.angle(digit, active))
            canvas.drawText(digit.toString(), DIAL_PIXELS * disc.radius, baseline, pen)
            canvas.restore()
        }
        return bitmap
    }

    fun apply(views: RemoteViews, side: Float) = with(views) {
        for ((disc, digit, bitmap, turns) in layers) {
            setImageViewBitmap(disc.first, bitmap)
            setImageViewBitmap(disc.second, bitmap)
            // Android's ViewFlipper runs its in-animation on the launcher main thread.
            if (turns) setDisplayedChild(disc.flipper, digit % 2)
        }
        val dp = TypedValue.COMPLEX_UNIT_DIP
        setViewLayoutWidth(R.id.disc_window, side * WINDOW_WIDTH, dp)
        setViewLayoutHeight(R.id.disc_window, side * WINDOW_HEIGHT, dp)
        setViewLayoutMargin(R.id.disc_window, RemoteViews.MARGIN_END, side * WINDOW_END_MARGIN, dp)
        setImageViewBitmap(R.id.disc_window, readout)
        setContentDescription(R.id.disc_window, timeDescription.format(time))
    }
}
