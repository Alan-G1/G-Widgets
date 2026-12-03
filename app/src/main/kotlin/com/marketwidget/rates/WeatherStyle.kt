package com.marketwidget.rates

internal enum class WeatherStyle(val key: String, val label: String) {
    CLASSIC("classic", "Classic"),
    PULSE("pulse", "Pulse");

    companion object {
        fun fromKey(key: String?): WeatherStyle = entries.firstOrNull { it.key == key } ?: CLASSIC
    }
}
