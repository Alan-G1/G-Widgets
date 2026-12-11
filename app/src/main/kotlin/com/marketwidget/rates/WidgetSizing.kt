package com.marketwidget.rates

import kotlin.math.min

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

    fun weather(width: Float, height: Float, temperature: String, fontScale: Float = 1f): Weather =
        weather(width, height, WeatherTemperature.displayUnit(temperature), fontScale)

    fun weather(width: Float, height: Float, unit: WeatherTemperature, fontScale: Float = 1f): Weather {
        val w = valid(width, 140f)
        val h = valid(height, 100f)
        val scale = valid(fontScale, 1f).coerceAtLeast(1f)
        val classic = clock(w, h, fontScale)
        val availableW = (w - 20f).coerceAtLeast(24f)
        val availableH = (h - 12f).coerceAtLeast(28f)
        val cityDp = classic.dateSp * scale
        val target = classic.timeSp * scale
        // Reserve the widest valid two-digit Celsius reading once.
        // Both the icon and the natural text size remain fixed when values change.
        val textFactor = unit.layoutSamples.maxOf { value ->
            value.sumOf { c ->
                when (c) {
                    '°' -> .40
                    '-', '−' -> .48
                    '—' -> 1.0
                    else -> .68
                }
            }
        }.toFloat().coerceAtLeast(1f)
        val readingH = (availableH - cityDp * 1.4f - 3f).coerceAtLeast(12f)
        val maxSize = if (classic.tall) min(availableW / textFactor, readingH / 1.80f)
            else min((availableW - 8f) / (textFactor + .50f), readingH / 1.30f)
        val size = min(target, maxSize).coerceAtLeast(1f)
        val icon = if (classic.tall) min(size * 1.05f, (readingH - size * 1.25f - 2f).coerceAtLeast(1f))
            else min(size * 1.05f, (availableW - 8f - size * textFactor).coerceAtLeast(1f))
        return Weather(classic.tall, size / scale, icon * .92f, classic.dateSp)
    }
}
