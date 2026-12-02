package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalTime
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class WidgetRasterDensityTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun bitmap(root: android.view.View, id: Int): Bitmap =
        (root.findViewById<ImageView>(id).drawable as BitmapDrawable).bitmap

    @Test fun weatherCityUsesNativeDensity() {
        val views = RemoteViews(context.packageName, R.layout.widget_weather).apply {
            setTextViewText(R.id.weather_city, "Nizhny Tagil")
            setTextViewTextSize(R.id.weather_city, TypedValue.COMPLEX_UNIT_SP, 20f)
        }
        WidgetTypography.apply(context, views, 220f, imageCount = 2)
        val root = views.apply(context, FrameLayout(context))
        assertEquals(context.resources.displayMetrics.densityDpi, bitmap(root, R.id.weather_city_ink).density)
        assertTrue(bitmap(root, R.id.weather_city_ink).width > 100)
    }

    @Test fun discsFollowRequestedSideAndPreserveSharedResolution() {
        val frame = DiscFrame(context, LocalTime.of(21, 57))
        val small = RemoteViews(context.packageName, R.layout.widget_analog_digit_discs)
        val large = RemoteViews(context.packageName, R.layout.widget_analog_digit_discs)
        frame.apply(small, 100f, 180f)
        frame.apply(large, 180f, 180f)
        val smallRoot = small.apply(context, FrameLayout(context))
        val largeRoot = large.apply(context, FrameLayout(context))
        val expected = WidgetRaster.discPixels(180f, context.resources.displayMetrics.density,
            WidgetRaster.budgetPixels(context))
        assertTrue(expected > 300)
        for (root in listOf(smallRoot, largeRoot)) {
            for (disc in DigitDisc.entries) {
                val a = bitmap(root, disc.first)
                val b = bitmap(root, disc.second)
                assertEquals(expected, a.width)
                assertEquals(expected, a.height)
                assertEquals(a.width, b.width)
            }
            assertEquals((expected * .44f).roundToInt(), bitmap(root, R.id.disc_window).width)
        }
    }
}
