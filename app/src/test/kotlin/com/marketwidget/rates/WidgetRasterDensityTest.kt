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
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class WidgetRasterDensityTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun bitmap(root: android.view.View, id: Int): Bitmap =
        (root.findViewById<ImageView>(id).drawable as BitmapDrawable).bitmap

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun weatherCityUsesNativeDensity() {
        val views = RemoteViews(context.packageName, R.layout.widget_weather).apply {
            setTextViewText(R.id.weather_city, "Nizhny Tagil")
            setTextViewTextSize(R.id.weather_city, TypedValue.COMPLEX_UNIT_SP, 20f)
        }
        WidgetTypography.apply(context, views, 220f, imageCount = 2)
        val root = views.apply(context, FrameLayout(context))
        val ink = bitmap(root, R.id.weather_city_ink)
        assertEquals(480, context.resources.displayMetrics.densityDpi)
        assertEquals(context.resources.displayMetrics.densityDpi, ink.density)
        // Compare with actual bundled-font measurement at physical text size,
        // not an arbitrary width threshold or the legacy graphics shadow.
        val label = root.findViewById<android.widget.TextView>(R.id.weather_city)
        val paint = android.text.TextPaint(label.paint).apply {
            typeface = android.graphics.Typeface.create(context.resources.getFont(R.font.google_sans), 500, false)
            isAntiAlias = true
            isSubpixelText = true
        }
        val measured = kotlin.math.ceil(android.text.Layout.getDesiredWidth(label.text, paint)).toInt()
        assertTrue("Native font measurement must be nontrivial: $measured", measured > 100)
        assertEquals((measured + 2).coerceAtMost(660), ink.width)
        val pixels = IntArray(ink.width * ink.height)
        ink.getPixels(pixels, 0, ink.width, 0, 0, ink.width, ink.height)
        assertTrue("Rendered mask must contain visible glyph pixels",
            pixels.any { android.graphics.Color.alpha(it) > 0 })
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
