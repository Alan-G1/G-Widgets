package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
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
class GlassIntegrationTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val layouts = listOf(
        R.layout.widget_rates,
        R.layout.widget_focus_compact,
        R.layout.widget_focus_duo,
        R.layout.widget_focus_extended,
        R.layout.widget_clock,
        R.layout.widget_clock_square,
        R.layout.widget_clock_tall,
        R.layout.widget_pulse,
        R.layout.widget_pulse_bundled,
        R.layout.widget_weather,
        R.layout.widget_weather_square,
        R.layout.widget_weather_tall,
        R.layout.widget_weather_pulse,
        R.layout.widget_search_classic,
        R.layout.widget_search_plus,
        R.layout.widget_analog_numbers,
        R.layout.widget_analog_digit_discs,
        R.layout.widget_analog_date,
        R.layout.widget_analog_orbits,
        R.layout.widget_analog_square_numbers,
        R.layout.widget_analog_ticks
    )
    private fun reset() {
        WidgetAppearance.prefs(context).edit().clear().commit()
        GlassBlurSettings.prefs(context).edit().clear().commit()
        ClockGlass.active = false
        ClockGlass.clearing = null
        ClockGlass.frames.clear()
    }

    @Test fun defaultsAndIndividualStyleSurviveRestore() {
        reset()
        try {
            assertEquals(WidgetAppearance.Style.MATERIAL, WidgetAppearance.style(context, 1))
            assertEquals(4, WidgetAppearance.blur(context, 1))
            WidgetAppearance.saveStyle(context, null, WidgetAppearance.Style.GLASS, 6)
            WidgetAppearance.saveStyle(context, 1, WidgetAppearance.Style.MATERIAL, 2)
            assertEquals(WidgetAppearance.Style.GLASS, WidgetAppearance.style(context, 2))
            assertEquals(6, WidgetAppearance.blur(context, 2))
            WidgetAppearance.restore(context, intArrayOf(1), intArrayOf(3))
            assertEquals(WidgetAppearance.Style.MATERIAL, WidgetAppearance.style(context, 3))
            assertEquals(2, WidgetAppearance.blur(context, 3))
            assertEquals(WidgetAppearance.Style.GLASS, WidgetAppearance.style(context, 1))
            WidgetAppearance.inheritStyle(context, 3)
            assertEquals(6, WidgetAppearance.blur(context, 3))
            assertEquals(WidgetAppearance.Style.GLASS, WidgetAppearance.style(context, 3))
        } finally { reset() }
    }

    @Test fun allFamiliesKeepMaterialFallbackAndHaveCaptureLayers() {
        reset()
        val id = 42
        try {
            WidgetAppearance.saveStyle(context, id, WidgetAppearance.Style.GLASS, 4)
            for (material in layouts) {
                ClockGlass.active = false
                assertEquals(material, GlassPresentation.layout(context, material, id))
                ClockGlass.active = true
                val glass = GlassPresentation.layout(context, material, id)
                assertNotEquals(material, glass)
                assertEquals(material, GlassPresentation.materialPreview { GlassPresentation.layout(context, material, id) })
                val backgroundId = if (material in layouts.takeLast(6)) R.id.analog_face else android.R.id.background
                val views = RemoteViews(context.packageName, glass)
                WidgetAppearance.apply(context, views, backgroundId, id)
                val root = views.apply(context, FrameLayout(context))
                val face = root.findViewById<View>(backgroundId)
                val content = root.findViewById<View>(R.id.glass_content)
                assertNotNull(face.background)
                assertEquals(View.VISIBLE, content.visibility)
                assertEquals(id, ClockGlass.parse(face.contentDescription)?.id)
                assertEquals(View.GONE, root.findViewById<View>(R.id.glass_texture).visibility)
                ClockGlass.clearing = id
                val cleared = RemoteViews(context.packageName, glass)
                WidgetAppearance.apply(context, cleared, backgroundId, id)
                cleared.reapply(context, root)
                assertNull(face.background)
                assertEquals(View.INVISIBLE, content.visibility)
                assertTrue(ClockGlass.parse(face.contentDescription)!!.cleared)
                ClockGlass.clearing = null
                val restored = RemoteViews(context.packageName, glass)
                WidgetAppearance.apply(context, restored, backgroundId, id)
                restored.reapply(context, root)
                assertNotNull(face.background)
                assertEquals(View.VISIBLE, content.visibility)
            }
        } finally { reset() }
    }

    @Test fun grayPillsUseHalfOpacityAndKeepMonetHue() {
        for ((glass, material) in listOf(
            R.color.glass_card_half to R.color.widget_card_surface,
            R.color.glass_tonal_half to R.color.search_tonal_surface
        )) {
            val color = context.getColorStateList(glass).defaultColor
            val original = context.getColor(material)
            assertEquals(original and 0xffffff, color and 0xffffff)
            assertEquals(128, android.graphics.Color.alpha(color))
        }
    }

    @Test fun weatherEdgeFadesToClearOnLeftOnlyInGlass() {
        val glass = context.getDrawable(R.drawable.glass_weather_plus_edge) as android.graphics.drawable.GradientDrawable
        val material = context.getDrawable(R.drawable.weather_plus_edge) as android.graphics.drawable.GradientDrawable
        assertEquals(0, android.graphics.Color.alpha(glass.colors!!.first()))
        assertEquals(255, android.graphics.Color.alpha(glass.colors!!.last()))
        assertEquals(255, android.graphics.Color.alpha(material.colors!!.first()))
    }

    @Test fun squareRimRespectsLauncherRadius() {
        val radius = GlassPresentation.radius(context, GlassPresentation.Shape.SQUARE, 160f, 160f)
        assertTrue(radius >= context.resources.getDimension(android.R.dimen.system_app_widget_background_radius))
        assertEquals(0f, GlassPresentation.rimInset(context, GlassPresentation.Shape.SQUARE), 0f)
        assertEquals(0f, GlassPresentation.rimInset(context, GlassPresentation.Shape.WIDGET), 0f)
    }

    @Test fun glassImageRespectsBudgetAndKeepsClearCenter() {
        val sample = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        sample.eraseColor(android.graphics.Color.BLUE)
        val output = ClockGlassImage.render(sample, Rect(0, 0, 200, 200), 24f, 40f, 0, 10000)
        assertEquals(100, output.width)
        assertEquals(100, output.height)
        assertEquals(android.graphics.Color.BLUE, output.getPixel(50, 50))
        output.recycle()
        sample.recycle()
    }
}
