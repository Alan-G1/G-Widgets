package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ClassicWidgetSizeTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun inflate(views: RemoteViews, w: Int, h: Int): View {
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        return root
    }

    @Test fun classicPairMatchesPlusSquareFacesWithAllLabels() {
        for ((w,h) in listOf(100 to 106, 120 to 172, 140 to 140, 150 to 200, 156 to 150)) {
            val size = SizeF(w.toFloat(), h.toFloat())
            val face = ClassicWidgetViews.face(size)
            val side = minOf(w,h)
            assertEquals(SizeF(side.toFloat(), side.toFloat()), face)
            assertEquals(PulseViews.face(size.width, size.height).width, face.width, .01f)
            assertEquals(PulseViews.face(size.width, size.height).height, face.height, .01f)
            val clock = ClassicWidgetViews.clock(context, face, WidgetSizing.clock(face.width, face.height))
            val weather = ClassicWidgetViews.weather(context, face,
                WidgetSizing.weather(face.width, face.height, "-17°")).apply {
                setTextViewText(R.id.weather_temp, "-17°")
                setTextViewText(R.id.weather_city, "Нижний Тагил")
            }
            assertEquals(R.layout.widget_clock_square, clock.layoutId)
            assertEquals(R.layout.widget_weather_square, weather.layoutId)
            for ((views, ids) in listOf(clock to listOf(R.id.clock_time, R.id.clock_date),
                weather to listOf(R.id.weather_temp, R.id.weather_city, R.id.weather_icon))) {
                val root = inflate(views, w, h)
                val bg = root.findViewById<View>(android.R.id.background)
                assertNull(root.background)
                assertNotNull(bg.background)
                assertEquals(side, bg.width)
                assertEquals(side, bg.height)
                assertTrue(abs(bg.left * 2 + side - w) <= 1)
                assertTrue(abs(bg.top * 2 + side - h) <= 1)
                for (id in ids) {
                    val label = bg.findViewById<View>(id)
                    assertNotNull(label)
                    assertEquals(View.VISIBLE, label.visibility)
                    assertTrue(label.width > 0 && label.height > 0)
                    assertEquals(1f, label.scaleX, .001f)
                    assertEquals(1f, label.scaleY, .001f)
                    if (label is TextView) assertEquals(1f, label.textScaleX, .001f)
                }
            }
        }
    }

    @Test fun nonSquareClassicUsesExistingLayoutsAndMetrics() {
        for ((w,h) in listOf(140 to 96, 224 to 100, 100 to 48, 120 to 220)) {
            val size = SizeF(w.toFloat(), h.toFloat())
            val face = ClassicWidgetViews.face(size)
            assertEquals(size, face)
            val c = WidgetSizing.clock(face.width, face.height)
            val weather = WidgetSizing.weather(face.width, face.height, "-17°")
            val clockViews = ClassicWidgetViews.clock(context, face, c)
            val weatherViews = ClassicWidgetViews.weather(context, face, weather)
            assertEquals(if (c.tall) R.layout.widget_clock_tall else R.layout.widget_clock, clockViews.layoutId)
            assertEquals(if (weather.tall) R.layout.widget_weather_tall else R.layout.widget_weather, weatherViews.layoutId)
            for (views in listOf(clockViews, weatherViews)) {
                val root = inflate(views, w, h)
                val bg = root.findViewById<View>(android.R.id.background)
                assertEquals(w, bg.width)
                assertEquals(h, bg.height)
            }
        }
    }
}
