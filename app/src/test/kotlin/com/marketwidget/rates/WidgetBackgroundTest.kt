package com.marketwidget.rates

import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.RemoteViews
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetBackgroundTest {
    @Test fun liveLayoutsAndPreviewsUseSameRoundedBackground() {
        val context = RuntimeEnvironment.getApplication()
        val layouts = listOf(
            R.layout.widget_clock, R.layout.widget_clock_tall, R.layout.widget_clock_preview,
            R.layout.widget_clock_square, R.layout.widget_weather_square,
            R.layout.widget_weather, R.layout.widget_weather_tall, R.layout.widget_weather_preview,
            R.layout.widget_rates, R.layout.widget_rates_preview,
            R.layout.widget_focus_compact, R.layout.widget_focus_duo, R.layout.widget_focus_extended, R.layout.widget_focus_preview,
            R.layout.widget_pulse, R.layout.widget_pulse_bundled, R.layout.widget_pulse_preview
        )
        val expected = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        for (layout in layouts) {
            val root = RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
            val background = root.findViewById<android.view.View>(android.R.id.background)
            assertTrue(background.background is GradientDrawable)
            assertEquals(expected, (background.background as GradientDrawable).cornerRadius, .01f)
        }
    }
}
