package com.marketwidget.rates

import kotlin.math.min
import kotlin.math.max

/** Size calculations in dp, with conservative allowances for text, padding and font scale. */
internal object WidgetSizing {
    data class Clock(val tall: Boolean, val timeSp: Float, val dateSp: Float)
    data class Weather(val tall: Boolean, val temperatureSp: Float, val iconDp: Float, val citySp: Float)

    private fun valid(value: Float, fallback: Float) = if (value.isFinite() && value > 0) value else fallback

    fun clock(width: Float, height: Float, fontScale: Float = 1f): Clock {
        val w = valid(width, 140f)
        val h = valid(height, 100f)
        val scale = valid(fontScale, 1f).coerceAtLeast(1f)
        val tall = h >= 170f && h / w >= 1.35f
        val availableW = (w - 20f).coerceAtLeast(24f)
        val availableH = (h - 12f).coerceAtLeast(28f)
        val dateDp = min(availableW / 9.5f, availableH * .15f).coerceIn(9f, 20f)
        // The tall layout reserves room for two independent live TextClocks.
        val timeDp = if (tall) min(availableW / 1.40f, (availableH - dateDp * 1.4f - 4f) / 2.45f)
            else min(availableW / 3.15f, (availableH - dateDp * 1.4f - 2f) / 1.25f)
        return Clock(tall, timeDp.coerceIn(12f, 150f) / scale, dateDp / scale)
    }

    fun weather(width: Float, height: Float, temperature: String, fontScale: Float = 1f): Weather {
        val w = valid(width, 140f)
        val h = valid(height, 100f)
        val scale = valid(fontScale, 1f).coerceAtLeast(1f)
        val tall = h >= 170f && h / w >= 1.35f
        val availableW = (w - 24f).coerceAtLeast(28f)
        val availableH = (h - 24f).coerceAtLeast(28f)
        val cityDp = min(availableW / 10.5f, availableH * .16f).coerceIn(9f, 17f)
        val textFactor = max(1.8f, temperature.length * .65f)
        val readingH = (availableH - cityDp * 1.4f - 3f).coerceAtLeast(12f)
        val temperatureDp = if (tall) min(availableW / textFactor, readingH / 2.30f)
            else min((availableW - 8f) / max(3.0f, textFactor + 1.05f), readingH / 1.30f)
        val size = temperatureDp.coerceIn(12f, 120f)
        return Weather(tall, size / scale, size * 1.05f, cityDp / scale)
    }
}
