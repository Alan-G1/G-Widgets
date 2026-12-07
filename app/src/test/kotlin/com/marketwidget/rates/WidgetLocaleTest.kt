package com.marketwidget.rates

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.LocaleList
import android.view.View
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetLocaleTest {
    private fun context(tag: String): Context {
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return app.createConfigurationContext(config)
    }

    @Test fun englishFallbackAndRussianUseTheSameSavedData() {
        val en = context("en-US")
        val ru = context("ru-RU")
        val de = context("de-DE")
        val prefs = RatesStore.prefs(en)
        prefs.edit().clear().putString("status", "Нет связи · BTC тайм-аут").commit()
        assertTrue(RatesStore.statusText(en).endsWith("BTC timeout"))
        assertTrue(RatesStore.statusText(ru).endsWith("BTC тайм-аут"))
        assertEquals(RatesStore.statusText(en), RatesStore.statusText(de))
        RatesStore.setStatus(ru, QuoteStatus.OFFLINE)
        assertEquals("No network connection", RatesStore.statusText(de))
        assertEquals("Нет подключения к сети", RatesStore.statusText(ru))
        assertEquals("en", de.getString(R.string.app_content_language))
        assertEquals("ru", ru.getString(R.string.app_content_language))
    }

    @Test fun widgetLeavesAccessibleTextBeneathTheFontMask() {
        val context = context("en-US")
        val views = RemoteViews(context.packageName, R.layout.widget_weather)
        views.setTextViewText(R.id.weather_city, "Montreal")
        WidgetTypography.apply(context, views, 160f)
        val root = views.apply(context, FrameLayout(context))
        val label = root.findViewById<TextView>(R.id.weather_city)
        assertEquals("Montreal", label.text.toString())
        assertEquals(Color.TRANSPARENT, label.currentTextColor)
        val image = root.findViewById<ImageView>(R.id.weather_city_ink)
        assertEquals(View.VISIBLE, image.visibility)
        assertNotNull(image.drawable)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, image.importantForAccessibility)
    }

    @Test fun dialInkHasEqualVisibleEdgeInsets() {
        val top = android.graphics.Rect(1, -23, 31, 1)
        val bottom = android.graphics.Rect(-1, -25, 16, 2)
        val (tx, ty) = DialNumerals.origin(DialNumerals.Edge.TOP, 48, 34, 5f, top)
        val (bx, by) = DialNumerals.origin(DialNumerals.Edge.BOTTOM, 48, 34, 5f, bottom)
        assertEquals(5f, ty + top.top, .001f)
        assertEquals(5f, 34f - (by + bottom.bottom), .001f)
        assertEquals(24f, tx + top.exactCenterX(), .001f)
        assertEquals(24f, bx + bottom.exactCenterX(), .001f)
        val (lx, ly) = DialNumerals.origin(DialNumerals.Edge.LEFT, 34, 34, 5f, top)
        val (rx, ry) = DialNumerals.origin(DialNumerals.Edge.RIGHT, 34, 34, 5f, bottom)
        assertEquals(5f, lx + top.left, .001f)
        assertEquals(5f, 34f - (rx + bottom.right), .001f)
        assertEquals(17f, ly + top.exactCenterY(), .001f)
        assertEquals(17f, ry + bottom.exactCenterY(), .001f)
    }

    @Test fun dateWindowsAreBelowTheHandsInWidgetsAndPreview() {
        val context = context("en-US")
        for (layout in listOf(R.layout.widget_analog_date, R.layout.widget_analog_ticks,
                R.layout.widget_analog_preview)) {
            val root = RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
            val face = root.findViewById<FrameLayout>(R.id.analog_face)
            assertTrue(face.indexOfChild(face.findViewById<View>(R.id.analog_date_box)) <
                face.indexOfChild(face.findViewById<View>(R.id.analog_clock)))
            assertNotNull(face.background)
        }
    }

    @Test fun newDiscsUseDedicatedProviderWithoutInvalidatingLegacyKeys() {
        assertEquals(listOf(AnalogFace.PULSE, AnalogFace.PULSE_II, null), AnalogFace.pickerChoices(true))
        assertEquals(listOf(AnalogFace.PULSE, AnalogFace.PULSE_II, null, AnalogFace.DISCS), AnalogFace.pickerChoices(true, legacyDiscs = true))
        assertEquals(5, AnalogFace.pickerChoices(false).size)
        assertFalse(AnalogFace.pickerChoices(false).contains(AnalogFace.DISCS))
        assertFalse(AnalogFace.pickerChoices(false).contains(AnalogFace.PULSE))
        assertEquals(AnalogFace.PULSE, AnalogFace.fromKey("pulse"))
        assertEquals(AnalogFace.DISCS, AnalogFace.fromKey("digit_discs"))
        val context = context("en-US")
        val id = 9876
        AnalogClockViews.save(context, id, AnalogFace.DISCS)
        assertEquals(AnalogFace.DISCS, AnalogClockViews.face(context, id))
        AnalogClockViews.delete(context, intArrayOf(id))
        assertEquals(AnalogFace.NUMBERS, AnalogClockViews.face(context, id))
        AnalogClockViews.save(context, id, AnalogFace.PULSE)
        assertEquals(AnalogFace.PULSE, AnalogClockViews.face(context, id))
        AnalogClockViews.delete(context, intArrayOf(id))
    }

    @Test fun clockStyleNamesAreSharedAcrossLanguages() {
        val expected = mapOf(
            R.string.clock_face_classic to "Classic",
            R.string.analog_face_numbers to "Classic",
            R.string.analog_face_date to "Minimal",
            R.string.analog_face_ticks to "Frame",
            R.string.analog_face_square_numbers to "Index",
            R.string.analog_face_orbits to "Orbit",
            R.string.analog_face_discs to "Discs",
            R.string.pulse_widget_name to "Plus•I"
        )
        for (locale in listOf("en-US", "ru-RU", "de-DE")) {
            for ((id, name) in expected) assertEquals(name, context(locale).getString(id))
        }
    }

    @Test fun clockFacesAndPickerPreviewsInflateWithBundledResources() {
        val context = context("ru-RU")
        assertNotNull(context.resources.getFont(R.font.google_sans))
        for (face in AnalogFace.entries.filter { !it.isPulse }) {
            val root = AnalogClockViews.views(context, face, 120f).apply(context, FrameLayout(context))
            assertNotNull(root.findViewById<View>(R.id.analog_face))
        }
        for (layout in listOf(R.layout.widget_clock_preview, R.layout.widget_weather_preview,
                R.layout.widget_rates_preview, R.layout.widget_analog_preview, R.layout.widget_discs_preview, R.layout.widget_focus_preview)) {
            assertNotNull(RemoteViews(context.packageName, layout).apply(context, FrameLayout(context)))
        }
    }
    @Test fun plusUsesSameNameForClockAndWeatherWithoutChangingStoredKeys() {
        assertEquals(AnalogFace.PULSE, AnalogFace.fromKey("pulse"))
        assertEquals(WeatherStyle.PULSE, WeatherStyle.fromKey("pulse"))
        assertEquals("pulse", WeatherStyle.PULSE.key)
        for (locale in listOf("en-US", "ru-RU", "de-DE")) {
            val ctx = context(locale)
            assertEquals("Plus•I", ctx.getString(R.string.pulse_widget_name))
            assertEquals("Plus•I", ctx.getString(WeatherStyle.PULSE.labelId))
            assertEquals("Classic", ctx.getString(WeatherStyle.CLASSIC.labelId))
        }
    }
}
