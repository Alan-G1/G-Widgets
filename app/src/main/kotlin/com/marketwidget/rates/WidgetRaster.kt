package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** ARGB_8888 budget, measured in pixels. Leave 30% of Android's documented
 * 1.5-screen allowance unused for other images and display differences. */
internal object WidgetRaster {
    fun budgetPixels(width: Int, height: Int): Long =
        (width.coerceAtLeast(1).toLong() * height.coerceAtLeast(1) * 1.05).toLong().coerceAtLeast(1)

    fun budgetPixels(context: Context): Long {
        val metrics = context.resources.displayMetrics
        return budgetPixels(metrics.widthPixels, metrics.heightPixels)
    }

    fun perImage(context: Context, variants: Int, images: Int): Long =
        (budgetPixels(context) / variants.coerceAtLeast(1) / images.coerceAtLeast(1)).coerceAtLeast(1)

    /** Never oversample beyond the screen density. Scale uniformly only if necessary. */
    fun fitScale(density: Float, widthPx: Int, heightPx: Int, pixels: Long): Float {
        val area = widthPx.coerceAtLeast(1).toDouble() * heightPx.coerceAtLeast(1)
        return density * sqrt((pixels.coerceAtLeast(1) / area).coerceAtMost(1.0)).toFloat()
    }

    /** Four square rings plus a small readout, reused by both flipper children
     * and all size variants. Reserve a fifth full square for the readout and rounding. */
    fun discPixels(sideDp: Float, density: Float, budget: Long): Int =
        minOf((sideDp * density).roundToInt().coerceAtLeast(1),
            floor(sqrt(budget.coerceAtLeast(1) / 5.0)).toInt().coerceAtLeast(1))

    fun bitmap(width: Int, height: Int, densityDpi: Int = Bitmap.DENSITY_NONE): Bitmap =
        Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .apply { density = densityDpi }
}
