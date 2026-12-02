package com.marketwidget.rates

import kotlin.math.roundToInt

internal enum class WeatherTemperature(val key: String, val labelId: Int) {
    CELSIUS("celsius", R.string.weather_celsius),
    FAHRENHEIT("fahrenheit", R.string.weather_fahrenheit);

    companion object {
        fun fromKey(key: String?): WeatherTemperature =
            entries.firstOrNull { it.key == key } ?: CELSIUS
    }

    /** Preserve legacy Celsius appearance; label Fahrenheit explicitly. */
    fun format(rawCelsius: String?, legacyCelsius: String?, explicitUnit: Boolean = false): String {
        val c = rawCelsius?.toDoubleOrNull()?.takeIf { it.isFinite() && it in -150.0..100.0 }
            ?: legacyCelsius?.trim()?.removeSuffix("°")?.toDoubleOrNull()
                ?.takeIf { it.isFinite() && it in -150.0..100.0 }
        val suffix = if (this == FAHRENHEIT) "°F" else if (explicitUnit) "°C" else "°"
        if (c == null) return "—" + suffix
        val value = if (this == FAHRENHEIT) c * 9.0 / 5.0 + 32.0 else c
        return value.roundToInt().toString() + suffix
    }
}
