package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun chartFractions(count: Int, timestamps: List<Long>): List<Float> {
    if (count < 2) return List(count) { .5f }
    val valid = timestamps.size == count && timestamps.zipWithNext().all { (a, b) -> a <= b }
    val span = if (valid) timestamps.last().toDouble() - timestamps.first() else 0.0
    return if (span > 0) timestamps.map { ((it.toDouble() - timestamps.first()) / span).toFloat() }
        else List(count) { it.toFloat() / (count - 1) }
}

internal fun sparkline(context: Context, values: List<Double>, timestamps: List<Long> = emptyList(),
                       widthDp: Float = 100f, heightDp: Float = 26f, budget: Long = Long.MAX_VALUE,
                       grid: Boolean = false, strokeDp: Float = 1.6f): Bitmap {
    val native = context.resources.displayMetrics.density
    val density = WidgetRaster.fitScale(native, (widthDp * native).roundToInt(), (heightDp * native).roundToInt(), budget)
    val width = (widthDp * density).roundToInt().coerceAtLeast(1)
    val height = (heightDp * density).roundToInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        this.density = context.resources.displayMetrics.densityDpi
    }
    if (values.isEmpty()) return bitmap

    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = maxOf(1f, strokeDp * density)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    if (values.size == 1) {
        canvas.drawCircle(width / 2f, height / 2f, maxOf(1.5f, density * 1.8f), paint)
        return bitmap
    }

    val insetX = 2 * density
    val insetY = 1.5f * density
    val plotWidth = maxOf(1f, width - 2 * insetX)
    val plotHeight = maxOf(1f, height - 2 * insetY)
    val low = values.min()
    val high = values.max()
    val range = high - low
    val flat = range <= maxOf(abs(high), 1.0) * 1e-12
    if (grid) {
        val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(45, 255, 255, 255); strokeWidth = maxOf(1f, density * .6f) }
        for (f in listOf(0f, .5f, 1f)) canvas.drawLine(insetX, insetY + f * plotHeight, width - insetX, insetY + f * plotHeight, guide)
    }
    val line = Path()
    val fractions = chartFractions(values.size, timestamps)
    values.forEachIndexed { index, value ->
        val x = insetX + plotWidth * fractions[index]
        val normalized = if (flat) 0.5f else ((value - low) / range).toFloat()
        val y = insetY + (1f - normalized) * plotHeight
        if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
    }

    val baseline = height - insetY
    val fill = Path(line).apply {
        lineTo(insetX + plotWidth, baseline)
        lineTo(insetX, baseline)
        close()
    }
    val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, insetY, 0f, baseline, Color.argb(128, 255, 255, 255),
            Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
    }
    canvas.drawPath(fill, shade)
    paint.style = Paint.Style.STROKE
    canvas.drawPath(line, paint)
    return bitmap
}
