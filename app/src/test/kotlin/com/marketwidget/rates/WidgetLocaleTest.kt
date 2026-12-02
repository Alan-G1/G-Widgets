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

    @Test fun clockFacesAndPickerPreviewsInflateWithBundledResources() {
        val context = context("ru-RU")
        assertNotNull(context.resources.getFont(R.font.google_sans))
        for (face in AnalogFace.entries) {
            val root = AnalogClockViews.views(context, face, 120f).apply(context, FrameLayout(context))
            assertNotNull(root.findViewById<View>(R.id.analog_face))
        }
        for (layout in listOf(R.layout.widget_clock_preview, R.layout.widget_weather_preview,
                R.layout.widget_rates_preview, R.layout.widget_analog_preview)) {
            assertNotNull(RemoteViews(context.packageName, layout).apply(context, FrameLayout(context)))
        }
    }
}
