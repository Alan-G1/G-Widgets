package com.marketwidget.rates

import kotlin.math.roundToInt

internal enum class WeatherTemperature(val key: String, val labelId: Int) {
    CELSIUS("celsius", R.string.weather_celsius),
    FAHRENHEIT("fahrenheit", R.string.weather_fahrenheit);

    companion object {
        fun fromKey(key: String?): WeatherTemperature =
            entries.firstOrNull { it.key == key } ?: CELSIUS

        // Existing callers that pass a formatted reading need only its unit.
        fun displayUnit(value: String): WeatherTemperature =
            if (value.endsWith("°F")) FAHRENHEIT else CELSIUS
    }

    /** All possible formatted integers in the existing validated Celsius
     * range, plus the no-data placeholder. Layout never uses the current value. */
    val layoutSamples: List<String> by lazy {
        val range = if (this == FAHRENHEIT) -238..212 else -150..100
        val suffix = if (this == FAHRENHEIT) "°F" else "°"
        range.map { "$it$suffix" } + ("—" + suffix)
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
