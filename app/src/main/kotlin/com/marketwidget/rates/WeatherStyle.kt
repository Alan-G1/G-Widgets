package com.marketwidget.rates

internal enum class WeatherStyle(val key: String, val labelId: Int) {
    CLASSIC("classic", R.string.clock_face_classic),
    // Keep the persisted key for installed widgets; only the display name changes.
    PULSE("pulse", R.string.pulse_widget_name),
    PULSE_II("pulse_ii", R.string.clock_plus_ii);

    companion object {
        fun fromKey(key: String?): WeatherStyle = entries.firstOrNull { it.key == key } ?: CLASSIC
    }
}
