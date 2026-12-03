package com.marketwidget.rates

import kotlin.math.roundToInt

/** Weather is Celsius-only. Keep the singleton type to share the rendering
 * contract and safely interpret the old saved unit preference. */
internal enum class WeatherTemperature {
    CELSIUS;

    companion object {
        const val MIN_C = -99
        const val MAX_C = 99
        fun fromKey(@Suppress("UNUSED_PARAMETER") key: String?): WeatherTemperature = CELSIUS
        fun displayUnit(@Suppress("UNUSED_PARAMETER") value: String): WeatherTemperature = CELSIUS
        fun valid(value: Double): Boolean = value.isFinite() && value in MIN_C.toDouble()..MAX_C.toDouble()
    }

    val layoutSamples: List<String> by lazy {
        (MIN_C..MAX_C).map { "$it°" } + "—°"
    }

    fun format(rawCelsius: String?, legacyCelsius: String?, explicitUnit: Boolean = false): String {
        val c = rawCelsius?.toDoubleOrNull()?.takeIf { valid(it) }
            ?: legacyCelsius?.trim()?.removeSuffix("°")?.toDoubleOrNull()?.takeIf { valid(it) }
        val suffix = if (explicitUnit) "°C" else "°"
        return if (c == null) "—" + suffix else c.roundToInt().toString() + suffix
    }
}
