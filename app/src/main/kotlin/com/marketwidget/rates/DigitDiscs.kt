package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import java.time.LocalTime

/** Geometry of the approved drawing, measured in fractions of the side of the square. */
internal enum class DigitDisc(val count: Int, val radius: Float, val pitch: Float,
                              val flipper: Int, val first: Int, val second: Int) {
    HOUR_TENS(3, .130f, 51f, R.id.disc_hour_tens, R.id.disc_hour_tens_a, R.id.disc_hour_tens_b),
    HOUR_UNITS(10, .213f, -36f, R.id.disc_hour_units, R.id.disc_hour_units_a, R.id.disc_hour_units_b),
    MINUTE_TENS(6, .314f, 21f, R.id.disc_minute_tens, R.id.disc_minute_tens_a, R.id.disc_minute_tens_b),
    MINUTE_UNITS(10, .395f, 21f, R.id.disc_minute_units, R.id.disc_minute_units_a, R.id.disc_minute_units_b);

    fun active(time: LocalTime): Int = when (this) {
        HOUR_TENS -> time.hour / 10
        HOUR_UNITS -> time.hour % 10
        MINUTE_TENS -> time.minute / 10
        MINUTE_UNITS -> time.minute % 10
    }

    fun angle(digit: Int, active: Int) = (digit - active) * pitch

    fun layer(active: Int): Bitmap {
        // Tint is applied in the host from a Monet resource and follows the current wallpaper.
        val pixels = 288
        val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.translate(pixels / 2f, pixels / 2f)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            textSize = pixels * .067f
        }
        val baseline = -(pen.ascent() + pen.descent()) / 2f
        for (digit in 0 until count) {
            canvas.save()
            canvas.rotate(angle(digit, active))
            canvas.drawText(digit.toString(), pixels * radius, baseline, pen)
            canvas.restore()
        }
        return bitmap
    }
}

/** Share bitmap identities across all exact-size RemoteViews to bound the launcher's bitmap budget. */
internal class DiscFrame(time: LocalTime, previousMinute: LocalTime? = null) {
    private val layers = DigitDisc.entries.map { disc ->
        val active = disc.active(time)
        Layer(disc, active, disc.layer(active), previousMinute != null && disc.active(previousMinute) != active)
    }
    private data class Layer(val disc: DigitDisc, val digit: Int, val bitmap: Bitmap, val turns: Boolean)

    fun apply(views: RemoteViews, side: Float) = with(views) {
        for ((disc, digit, bitmap, turns) in layers) {
            setImageViewBitmap(disc.first, bitmap)
            setImageViewBitmap(disc.second, bitmap)
            // Android's ViewFlipper runs its in-animation on the launcher main thread.
            if (turns) setDisplayedChild(disc.flipper, digit % 2)
        }
        val dp = TypedValue.COMPLEX_UNIT_DIP
        setViewLayoutWidth(R.id.disc_window, side * .388f, dp)
        setViewLayoutHeight(R.id.disc_window, side * .103f, dp)
        setViewLayoutMargin(R.id.disc_window, RemoteViews.MARGIN_END, side * .047f, dp)
        setTextViewTextSize(R.id.disc_hours, dp, side * .073f)
        setTextViewTextSize(R.id.disc_minutes, dp, side * .073f)
    }
}
