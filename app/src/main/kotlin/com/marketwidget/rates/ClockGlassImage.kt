package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal object ClockGlassImage {
    const val LENS_SIZE_DP = 40f

    // Keep the original sampling density for clear glass. Blurred glass uses
    // the existing downsampling and blur passes, preserving its approved look.
    internal fun sampleDivisor(blurSteps: Int): Int =
        if (GlassBlurSettings.normalize(blurSteps) == 0) 1 else 6

    fun captureBounds(widget: Rect, screen: Rect, lensSizePx: Float): Rect {
        val padding = (lensSizePx + 48f).roundToInt()
        return Rect(widget).apply {
            inset(-padding, -padding)
            intersect(screen)
        }
    }

    data class Rim(val radius: Float, val stroke: Float, val inset: Float)
    data class Surface(val bitmap: Bitmap, val rim: Rim)

    fun render(crop: Bitmap, widget: Rect, radiusPx: Float, lensSizePx: Float,
               blurSteps: Int = GlassBlurSettings.DEFAULT_STEPS, maxPixels: Long = Long.MAX_VALUE,
               rimInsetPx: Float = 0f): Bitmap {
        val surface = renderSurface(crop, widget, radiusPx, lensSizePx, blurSteps, maxPixels, rimInsetPx)
        drawRim(surface.bitmap, surface.rim)
        return surface.bitmap
    }

    /** The cached surface contains no rim: it can be tinted without a second screenshot. */
    fun renderSurface(crop: Bitmap, widget: Rect, radiusPx: Float, lensSizePx: Float,
                      blurSteps: Int = GlassBlurSettings.DEFAULT_STEPS, maxPixels: Long = Long.MAX_VALUE,
                      rimInsetPx: Float = 0f): Surface {
        val area = widget.width().toDouble() * widget.height()
        val budgetScale = sqrt((maxPixels.coerceAtLeast(1) / area.coerceAtLeast(1.0)).coerceAtMost(1.0)).toFloat()
        val scale = minOf(1f, 960f / maxOf(widget.width(), widget.height()), budgetScale)
        val width = (widget.width() * scale).roundToInt().coerceAtLeast(1)
        val height = (widget.height() * scale).roundToInt().coerceAtLeast(1)
        val radius = (radiusPx * scale).coerceIn(0f, minOf(width, height) / 2f)
        val divisor = sampleDivisor(blurSteps)
        val clearGlass = divisor == 1
        val reducedWidth = (crop.width * scale / divisor).roundToInt().coerceAtLeast(1)
        val reducedHeight = (crop.height * scale / divisor).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(crop, reducedWidth, reducedHeight, true)
        val sample = scaled.copy(Bitmap.Config.ARGB_8888, true)
        if (scaled !== crop) scaled.recycle()
        val texture = try {
            val pixels = IntArray(reducedWidth * reducedHeight)
            sample.getPixels(pixels, 0, reducedWidth, 0, 0, reducedWidth, reducedHeight)
            val sampleRegion = RectF(
                widget.left.toFloat() * reducedWidth / crop.width,
                widget.top.toFloat() * reducedHeight / crop.height,
                widget.right.toFloat() * reducedWidth / crop.width,
                widget.bottom.toFloat() * reducedHeight / crop.height
            )
            var blurred = suppressEdgeGuides(pixels, reducedWidth, reducedHeight, sampleRegion,
                if (clearGlass) 6 else 1)
            repeat(GlassBlurSettings.normalize(blurSteps)) { blurred = blur(blurred, reducedWidth, reducedHeight) }
            val refracted = refract(blurred, reducedWidth, reducedHeight,
                sampleRegion, width, height, radius, lensSizePx * scale, clearGlass)
            Bitmap.createBitmap(refracted,
                width, height, Bitmap.Config.ARGB_8888)
        } finally {
            sample.recycle()
        }

        try {
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(texture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(bounds, radius, radius, paint)

            val stroke = maxOf(.75f, 1.35f * scale)
            val rimInset = (rimInsetPx * scale).coerceIn(0f, (minOf(width, height) / 2f - stroke).coerceAtLeast(0f))
            return Surface(result, Rim(radius, stroke, stroke / 2 + rimInset))
        } finally {
            texture.recycle()
        }
    }

    /** Keep the original stroke width, geometry and gradient exactly. */
    fun drawRim(bitmap: Bitmap, rim: Rim) {
        val width = bitmap.width
        val height = bitmap.height
        val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
        bounds.inset(rim.inset, rim.inset)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = rim.stroke
        }
        // Give each axis equal weight, even on a wide clock.
        val horizontal = 1f / width
        val vertical = 1f / height
        val gradientScale = 2f / (horizontal * horizontal + vertical * vertical)
        paint.shader = LinearGradient(
            0f, 0f, horizontal * gradientScale, vertical * gradientScale,
            intArrayOf(0xDBFFFFFF.toInt(), 0x0CFFFFFF, 0x0CFFFFFF, 0xBDFFFFFF.toInt()),
            floatArrayOf(0f, .46f, .54f, 1f), Shader.TileMode.CLAMP
        )
        val innerRadius = (rim.radius - rim.inset).coerceAtLeast(0f)
        Canvas(bitmap).drawRoundRect(bounds, innerRadius, innerRadius, paint)
    }

    /** Filter long white resize handles from the wallpaper sample before blurring. */
    private fun suppressEdgeGuides(
        pixels: IntArray, width: Int, height: Int, region: RectF, sampleDensity: Int = 1
    ): IntArray {
        val cleaned = pixels.copyOf()
        val referenceOffset = 5 * sampleDensity
        val searchRadius = 10 * sampleDensity
        for (vertical in listOf(false, true)) {
            val crossSize = if (vertical) width else height
            val alongStart = if (vertical) region.top else region.left
            val alongSize = if (vertical) region.height() else region.width()
            val nearSide = if (vertical) region.left else region.top
            val farSide = if (vertical) region.right else region.bottom
            val first = (alongStart + alongSize * .12f).roundToInt()
            val last = (alongStart + alongSize * .88f).roundToInt()
            val minimumRun = maxOf(5, (alongSize * .13f).roundToInt())
            fun index(cross: Int, along: Int) = if (vertical) along * width + cross else cross * width + along
            fun reference(cross: Int, along: Int): Pair<Int, Int> =
                pixels[index(cross - referenceOffset, along)] to pixels[index(cross + referenceOffset, along)]
            for (side in listOf(nearSide, farSide)) {
                val lower = maxOf(referenceOffset, side.roundToInt() - searchRadius)
                val upper = minOf(crossSize - referenceOffset - 1, side.roundToInt() + searchRadius)
                for (cross in lower..upper) {
                    var runStart = first
                    for (along in first..last) {
                        val color = pixels[index(cross, along)]
                        val (before, after) = reference(cross, along)
                        val red = Color.red(color)
                        val green = Color.green(color)
                        val blue = Color.blue(color)
                        val lowSaturation = maxOf(red, green, blue) - minOf(red, green, blue) <= 75
                        val bright = brightness(color) >= maxOf(brightness(before), brightness(after)) + 15
                        if (lowSaturation && bright && along < last) continue
                        if (along - runStart >= minimumRun) {
                            for (position in runStart until along) {
                                val (left, right) = reference(cross, position)
                                cleaned[index(cross, position)] = blend(left, right, .5f)
                            }
                        }
                        runStart = along + 1
                    }
                }
            }
        }
        return cleaned
    }

    private fun brightness(color: Int): Int =
        (54 * Color.red(color) + 183 * Color.green(color) + 19 * Color.blue(color)) / 256

    private fun refract(
        blurred: IntArray, sampleWidth: Int, sampleHeight: Int,
        region: RectF, width: Int, height: Int, radius: Float, lensSize: Float,
        clearGlass: Boolean
    ): IntArray {
        val halfWidth = width / 2f
        val halfHeight = height / 2f
        val sampleScaleX = region.width() / width
        val sampleScaleY = region.height() / height
        val band = lensSize.coerceIn(1f, minOf(halfWidth, halfHeight).coerceAtLeast(1f))
        val normalRadius = minOf(radius * 1.4f, halfWidth, halfHeight)
        fun sampleAt(x: Float, y: Float): Int {
            val centeredX = x - halfWidth
            val centeredY = y - halfHeight
            val qx = abs(centeredX) - (halfWidth - radius)
            val qy = abs(centeredY) - (halfHeight - radius)
            val outsideX = qx.coerceAtLeast(0f)
            val outsideY = qy.coerceAtLeast(0f)
            val length = sqrt(outsideX * outsideX + outsideY * outsideY)
            val distance = length + minOf(maxOf(qx, qy), 0f) - radius
            val progress = (1f + distance / band).coerceIn(0f, 1f)
            // A circular profile is flat inside and bends light most strongly near the rim.
            val displacement = lensSize * (1f - sqrt((1f - progress * progress).coerceAtLeast(0f)))
            val normalDx = abs(centeredX) - (halfWidth - normalRadius)
            val normalDy = abs(centeredY) - (halfHeight - normalRadius)
            val cornerX = normalDx.coerceAtLeast(0f)
            val cornerY = normalDy.coerceAtLeast(0f)
            val cornerLength = sqrt(cornerX * cornerX + cornerY * cornerY)
            val normalX = if (cornerLength > 0f) cornerX / cornerLength else if (normalDx > normalDy) 1f else 0f
            val normalY = if (cornerLength > 0f) cornerY / cornerLength else if (normalDx > normalDy) 0f else 1f
            val radialLength = sqrt(centeredX * centeredX + centeredY * centeredY).coerceAtLeast(1f)
            val directionX = Math.copySign(normalX, centeredX) + .28f * centeredX / radialLength
            val directionY = Math.copySign(normalY, centeredY) + .28f * centeredY / radialLength
            val directionLength = sqrt(directionX * directionX + directionY * directionY).coerceAtLeast(1f)
            // Inverse texture mapping: sampling toward the center makes
            // the visible wallpaper bend outward toward the glass rim.
            val warpedX = x - directionX * displacement / directionLength
            val warpedY = y - directionY * displacement / directionLength
            val sampleX = region.left + warpedX * sampleScaleX - .5f
            val sampleY = region.top + warpedY * sampleScaleY - .5f
            return bilinear(blurred, sampleWidth, sampleHeight, sampleX, sampleY)
        }
        return IntArray(width * height) { index ->
            val x = index % width + .5f
            val y = index / width + .5f
            // The mapping has its steepest gradient near the rounded rim.
            // Integrate four subpixel samples there, without blurring the
            // central wallpaper or changing the approved lens displacement.
            if (clearGlass) {
                val qx = abs(x - halfWidth) - (halfWidth - radius)
                val qy = abs(y - halfHeight) - (halfHeight - radius)
                val ox = qx.coerceAtLeast(0f)
                val oy = qy.coerceAtLeast(0f)
                val distance = sqrt(ox * ox + oy * oy) + minOf(maxOf(qx, qy), 0f) - radius
                if (distance > -band * .35f) {
                    val top = blend(sampleAt(x - .25f, y - .25f), sampleAt(x + .25f, y - .25f), .5f)
                    val bottom = blend(sampleAt(x - .25f, y + .25f), sampleAt(x + .25f, y + .25f), .5f)
                    blend(top, bottom, .5f)
                } else sampleAt(x, y)
            } else sampleAt(x, y)
        }
    }

    private fun bilinear(pixels: IntArray, width: Int, height: Int, x: Float, y: Float): Int {
        val clippedX = x.coerceIn(0f, width - 1f)
        val clippedY = y.coerceIn(0f, height - 1f)
        val left = clippedX.toInt()
        val top = clippedY.toInt()
        val right = minOf(width - 1, left + 1)
        val bottom = minOf(height - 1, top + 1)
        val fractionX = clippedX - left
        val fractionY = clippedY - top
        val a = pixels[top * width + left]
        val b = pixels[top * width + right]
        val c = pixels[bottom * width + left]
        val d = pixels[bottom * width + right]
        fun channel(shift: Int): Int {
            val first = (a ushr shift and 255) * (1 - fractionX) + (b ushr shift and 255) * fractionX
            val second = (c ushr shift and 255) * (1 - fractionX) + (d ushr shift and 255) * fractionX
            return (first * (1 - fractionY) + second * fractionY).roundToInt()
        }
        return Color.rgb(channel(16), channel(8), channel(0))
    }

    private fun blend(center: Int, rim: Int, weight: Float): Int {
        fun channel(shift: Int): Int {
            val from = center ushr shift and 255
            val to = rim ushr shift and 255
            return (from + (to - from) * weight).roundToInt()
        }
        return Color.rgb(channel(16), channel(8), channel(0))
    }

    private fun blur(input: IntArray, width: Int, height: Int): IntArray =
        IntArray(input.size) { index ->
            val x = index % width
            val y = index / width
            var red = 0
            var green = 0
            var blue = 0
            var count = 0
            for (dy in -2..2) {
                for (dx in -2..2) {
                    val row = (y + dy).coerceIn(0, height - 1)
                    val column = (x + dx).coerceIn(0, width - 1)
                    val color = input[row * width + column]
                    red += Color.red(color)
                    green += Color.green(color)
                    blue += Color.blue(color)
                    count++
                }
            }
            Color.rgb(red / count, green / count, blue / count)
        }
}
