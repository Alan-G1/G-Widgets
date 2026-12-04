package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppearancePreviewTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun weatherPreviewUsesActualStyleAndCachedReadingWithoutChangingPreferences() {
        val id = 9871
        val prefs = WeatherWidgets.prefs(context, id)
        prefs.edit().clear().commit()
        try {
            WeatherWidgets.saveConfig(context, id, WeatherCity("Berlin", 52.52, 13.405), null)
            prefs.edit().putString("temp_celsius", "-12").putInt("weather_code", 0)
                .putLong("updated", System.currentTimeMillis()).commit()
            val target = WidgetAppearance.Target(id, WeatherWidgetProvider::class.java.name,
                R.string.weather_widget_name, "Berlin")
            for (style in WeatherStyle.entries) {
                prefs.edit().putString("style", style.key).commit()
                val before = prefs.all.toMap()
                val preview = AppearancePreview.create(context, target, FrameLayout(context))
                val tempId = if (style == WeatherStyle.PULSE) R.id.weather_pulse_temp else R.id.weather_temp
                val label = preview.view.findViewById<TextView>(tempId)
                assertEquals(WeatherSourceSettings.temperature(context).format("-12", null), label.text.toString())
                assertEquals(android.R.id.background, preview.background.id)
                assertFalse(label.isClickable)
                assertEquals(before, prefs.all)
            }
        } finally { prefs.edit().clear().commit() }
    }

    @Test fun discsPreviewKeepsTheActualDialAndDefaultPreviewUsesClassicClock() {
        val target = WidgetAppearance.Target(9872, DiscsWidgetProvider::class.java.name,
            R.string.discs_widget_name, "Discs")
        val disc = AppearancePreview.create(context, target, FrameLayout(context))
        assertEquals(R.id.analog_face, disc.background.id)
        assertFalse(disc.background.isClickable)
        val (classic, backgroundId) = AppearancePreview.views(context, null, SizeF(140f, 100f))
        val root = classic.apply(context, FrameLayout(context))
        assertEquals(android.R.id.background, backgroundId)
        assertNotNull(root.findViewById<View>(R.id.clock_time))
    }
}
