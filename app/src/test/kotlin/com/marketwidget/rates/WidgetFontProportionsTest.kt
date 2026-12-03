package com.marketwidget.rates

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetFontProportionsTest {
    @Test fun widgetTextAndDigitMasksNeverStretch() {
        val context = RuntimeEnvironment.getApplication()
        val layouts = listOf(R.layout.widget_clock, R.layout.widget_clock_tall, R.layout.widget_clock_preview,
            R.layout.widget_clock_square, R.layout.widget_weather_square,
            R.layout.widget_analog_numbers, R.layout.widget_analog_square_numbers, R.layout.widget_analog_date,
            R.layout.widget_analog_ticks, R.layout.widget_analog_orbits, R.layout.widget_analog_digit_discs,
            R.layout.widget_analog_preview, R.layout.widget_rates, R.layout.widget_rates_preview,
            R.layout.widget_weather, R.layout.widget_weather_tall, R.layout.widget_weather_preview,
            R.layout.widget_pulse, R.layout.widget_pulse_bundled, R.layout.widget_pulse_preview,
            R.layout.widget_weather_pulse)
        fun visit(view: View) {
            assertEquals(1f, view.scaleX, .0001f)
            assertEquals(1f, view.scaleY, .0001f)
            if (view is TextView) {
                assertEquals(1f, view.textScaleX, .0001f)
                assertFalse("Unexpected forced tabular digits in ${view.id}",
                    view.fontFeatureSettings.orEmpty().contains("tnum"))
                if (view.id in listOf(R.id.pulse_hour, R.id.pulse_minute, R.id.pulse_second))
                    assertEquals("pnum", view.fontFeatureSettings)
            }
            if (view is ImageView && view.id != View.NO_ID) {
                val name = context.resources.getResourceEntryName(view.id)
                if (name.endsWith("_ink") || name.startsWith("disc_") || (view.tag as? String)?.startsWith("w") == true)
                    assertNotEquals(name, ImageView.ScaleType.FIT_XY, view.scaleType)
            }
            if (view is ViewGroup) for (i in 0 until view.childCount) visit(view.getChildAt(i))
        }
        for (layout in layouts) visit(RemoteViews(context.packageName, layout).apply(context, FrameLayout(context)))
    }
}
