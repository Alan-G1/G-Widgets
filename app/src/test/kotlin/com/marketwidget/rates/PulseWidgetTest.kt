package com.marketwidget.rates

import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PulseWidgetTest {
    @Test fun liveLayoutsUseSystemTimeAndSecondTicker() {
        val context = RuntimeEnvironment.getApplication()
        for (layout in listOf(R.layout.widget_pulse, R.layout.widget_pulse_bundled)) {
            val root = RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
            for ((id, format12, format24) in listOf(
                Triple(R.id.pulse_hour, "hh", "HH"),
                Triple(R.id.pulse_minute, "mm", "mm"),
                Triple(R.id.pulse_second, "ss", "ss")
            )) {
                val clock = root.findViewById<TextClock>(id)
                assertEquals(format12, clock.format12Hour.toString())
                assertEquals(format24, clock.format24Hour.toString())
            }
            assertNotNull(root.findViewById<FrameLayout>(R.id.pulse_seconds_box).background)
        }
    }

    @Test fun previewIsStaticAndUsesSameLayoutIds() {
        val context = RuntimeEnvironment.getApplication()
        val root = RemoteViews(context.packageName, R.layout.widget_pulse_preview)
            .apply(context, FrameLayout(context))
        for ((id, expected) in listOf(R.id.pulse_hour to "03", R.id.pulse_minute to "40",
                R.id.pulse_second to "27")) {
            val text = root.findViewById<TextView>(id)
            assertFalse(text is TextClock)
            assertEquals(expected, text.text.toString())
        }
    }

    @Test fun sizingTracksShortEdgeAndPreservesTypographyHierarchy() {
        val small = PulseViews.metrics(100f, 140f)
        val large = PulseViews.metrics(280f, 200f)
        assertEquals(100f, small.side, .001f)
        assertEquals(200f, large.side, .001f)
        assertEquals(small.hour * 2f, large.hour, .001f)
        assertTrue(small.hour > small.minute && small.minute > small.second)
        assertEquals(120f, PulseViews.metrics(Float.NaN, 0f).side, .001f)
    }
}
