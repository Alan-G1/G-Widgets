package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherRestoreTest {
    @Test fun remapsSettingsAndCachedReadingEvenWithOverlappingIds() {
        val context = RuntimeEnvironment.getApplication()
        val ids = intArrayOf(8911, 8912, 8913)
        try {
            for (id in ids) WeatherWidgets.prefs(context, id).edit().clear().commit()
            WeatherWidgets.prefs(context, ids[0]).edit().putString("city", "Berlin")
                .putString("lat", "52.52").putString("lon", "13.405")
                .putString("model_override", "icon_seamless").putString("style", WeatherStyle.PULSE.key)
                .putString("temp_celsius", "4").putLong("updated", 100L).putString("revision", "old").commit()
            WeatherWidgets.prefs(context, ids[1]).edit().putString("city", "Amsterdam")
                .putString("lat", "52.37").putString("lon", "4.89").commit()
            WeatherWidgets.restore(context, intArrayOf(ids[0], ids[1]), intArrayOf(ids[1], ids[2]))
            assertTrue(WeatherWidgets.prefs(context, ids[0]).all.isEmpty())
            assertEquals("Berlin", WeatherWidgets.city(context, ids[1])?.label)
            assertEquals("Amsterdam", WeatherWidgets.city(context, ids[2])?.label)
            val restored = WeatherWidgets.prefs(context, ids[1])
            assertEquals("icon_seamless", restored.getString("model_override", null))
            assertEquals("4", restored.getString("temp_celsius", null))
            assertEquals(100L, restored.getLong("updated", 0))
            assertEquals(WeatherStyle.PULSE, WeatherWidgets.style(context, ids[1]))
            assertNotEquals("old", restored.getString("revision", null))
        } finally { for (id in ids) WeatherWidgets.prefs(context, id).edit().clear().commit() }
    }
}
