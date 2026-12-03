package com.marketwidget.rates

import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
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
class WeatherPulseTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun classicRemainsDefaultAndStyleChangePreservesReading() {
        val id = 12345
        val city = WeatherCity("Berlin", 52.52, 13.405)
        val p = WeatherWidgets.prefs(context, id)
        p.edit().clear().commit()
        assertEquals(WeatherStyle.CLASSIC, WeatherWidgets.style(context, id))
        assertEquals(WeatherStyle.CLASSIC, WeatherStyle.fromKey("unknown"))
        assertTrue(WeatherWidgets.saveConfig(context, id, city, null))
        val revision = p.getString("revision", null)
        p.edit().putString("temp_celsius", "-8.2").putLong("updated", 1L).commit()
        assertFalse(WeatherWidgets.saveConfig(context, id, city, null, WeatherStyle.PULSE))
        assertEquals(WeatherStyle.PULSE, WeatherWidgets.style(context, id))
        assertEquals(revision, p.getString("revision", null))
        assertEquals("-8.2", p.getString("temp_celsius", null))
        p.edit().clear().commit()
    }

    @Test fun geometryFitsNegativeFahrenheitAndStaleValues() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        val paint = Paint().apply { typeface = font }
        for ((w,h) in listOf(100 to 48, 140 to 100, 172 to 80, 150 to 200, 320 to 180)) {
            for (value in listOf("-8°", "-25°", "104°F", "-40°F*", "—°F")) {
                val g = WeatherPulseViews.geometry(context, w.toFloat(), h.toFloat(), value)
                assertEquals(w.toFloat() - g.inset, g.temperatureStart + g.temperatureWidth, .01f)
                assertEquals(h.toFloat() - 2*g.inset, g.height, .01f)
                assertTrue(g.icon <= g.pillWidth && g.icon <= g.height)
                paint.textSize = g.textDp
                assertTrue(paint.measureText(value) <= g.temperatureWidth)
                assertTrue(paint.descent() - paint.ascent() <= g.height)
            }
        }
    }

    @Test fun liveLayoutHasNoCityAndUsesNaturalBoldMask() {
        val root = WeatherPulseViews.views(context, 140f, 100f, "-8°", R.drawable.weather_snow)
            .apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(140, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, 140, 100)
        assertNull(root.findViewById<View>(R.id.weather_city))
        val pill = root.findViewById<View>(R.id.weather_pulse_pill)
        val reading = root.findViewById<TextView>(R.id.weather_pulse_temp)
        val box = root.findViewById<View>(R.id.weather_pulse_temp_box)
        val ink = root.findViewById<ImageView>(R.id.weather_pulse_temp_ink)
        assertTrue(pill.right < box.left)
        assertEquals(pill.height, box.height)
        assertEquals("-8°", reading.text.toString())
        assertEquals(1f, reading.textScaleX, .001f)
        assertEquals(View.VISIBLE, ink.visibility)
        assertNotNull(ink.drawable)
    }
}
