package com.marketwidget.rates

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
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

    @Test fun firstFetchRetryDisappearsAsSoonAsTemperatureArrives() {
        val id = 95301
        val prefs = WeatherWidgets.prefs(context, id)
        try {
            for (style in WeatherStyle.entries) {
                prefs.edit().clear().commit()
                WeatherWidgets.saveConfig(context, id, WeatherCity("Berlin", 52.52, 13.405), null, style)
                val parent = FrameLayout(context)
                fun views() = WeatherWidgets.buildViews(context, id, android.os.Bundle())
                val root = views().apply(context, parent)
                val indicator = root.findViewById<ImageView>(R.id.weather_stale_indicator)
                assertEquals(View.GONE, indicator.visibility)
                prefs.edit().putBoolean("failed", true).commit()
                views().reapply(context, root)
                assertEquals(View.VISIBLE, indicator.visibility)
                assertEquals(context.getString(R.string.weather_retry_first), indicator.contentDescription)
                prefs.edit().putBoolean("failed", false).putString("temp_celsius", "4.0")
                    .putLong("updated", System.currentTimeMillis()).commit()
                views().reapply(context, root)
                assertEquals(View.GONE, indicator.visibility)
            }
        } finally {
            prefs.edit().clear().commit()
        }
    }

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

    @Test fun legacyRevisionMigrationPreservesCacheAndIsIdempotent() {
        val id = 12346
        val p = WeatherWidgets.prefs(context, id)
        p.edit().clear().putString("city", "Berlin").putString("lat", "52.52")
            .putString("lon", "13.405").putString("temp_celsius", "12.5")
            .putLong("updated", 42L).commit()
        val revision = WeatherWidgets.ensureRevision(p)
        assertTrue(revision.isNotBlank())
        assertEquals(revision, WeatherWidgets.ensureRevision(p))
        assertEquals("Berlin", p.getString("city", null))
        assertEquals("12.5", p.getString("temp_celsius", null))
        assertEquals(42L, p.getLong("updated", 0))
        p.edit().remove("revision").commit()
        assertFalse(WeatherWidgets.saveConfig(context, id, WeatherCity("Berlin", 52.52, 13.405), null))
        assertNotNull(p.getString("revision", null))
        assertEquals("12.5", p.getString("temp_celsius", null))
        p.edit().clear().commit()
    }

    @Test fun geometryNeverDependsOnTemperatureAndFitsAllSupportedValues() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = font }
        for ((w,h) in listOf(72 to 48, 100 to 48, 140 to 100, 172 to 80, 150 to 200, 320 to 180)) {
            for (unit in WeatherTemperature.entries) {
                val g = WeatherPulseViews.geometry(context, w.toFloat(), h.toFloat(), unit)
                val face = PulseViews.face(w.toFloat(), h.toFloat())
                assertEquals(face.width - g.inset, g.temperatureStart + g.temperatureWidth, .01f)
                assertEquals(face.height - 2*g.inset, g.readingHeight, .01f)
                assertEquals(face.height, g.pillTop * 2 + g.height, .01f)
                assertTrue(g.height <= g.readingHeight)
                assertEquals(g.pillWidth, g.height, .01f)
                assertTrue(g.icon <= g.pillWidth && g.icon <= g.height)
                paint.textSize = g.textDp
                val ink = Rect()
                for (value in unit.layoutSamples) {
                    paint.getTextBounds(value, 0, value.length, ink)
                    assertTrue("$value fits ${w}x$h", ink.width() + 2 <= g.temperatureWidth)
                    assertTrue("$value height", ink.height() + 2 <= g.readingHeight)
                }
                for (value in listOf(unit.format("-16", null), unit.format("9", null),
                    unit.format("0", null), unit.format(null, null))) {
                    assertEquals(g, WeatherPulseViews.geometry(context, w.toFloat(), h.toFloat(), value))
                }
            }
        }
    }

    @Test fun renderedFontPillAndIconStayFixedWhenReadingChanges() {
        for ((w,h) in listOf(140 to 100, 140 to 140, 224 to 100)) {
            for (unit in WeatherTemperature.entries) {
                var reference: List<Float>? = null
                for (value in listOf(unit.format("-16", null), unit.format("9", null),
                    unit.format("0", null), unit.format("-99", null), unit.format("99", null),
                    unit.format(null, null))) {
                    val root = WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), value,
                        R.drawable.weather_sun, unit = unit).apply(context, FrameLayout(context))
                    root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                    root.layout(0, 0, w, h)
                    val face = root.findViewById<View>(android.R.id.background)
                    val pill = root.findViewById<View>(R.id.weather_pulse_pill)
                    val icon = root.findViewById<View>(R.id.weather_pulse_icon)
                    val label = root.findViewById<TextView>(R.id.weather_pulse_temp)
                    val box = root.findViewById<View>(R.id.weather_pulse_temp_box)
                    val bitmap = (root.findViewById<ImageView>(R.id.weather_pulse_temp_ink)
                        .drawable as BitmapDrawable).bitmap
                    val fixed = listOf(label.textSize, pill.width.toFloat(), pill.height.toFloat(),
                        icon.width.toFloat(), icon.height.toFloat())
                    if (reference == null) reference = fixed else assertEquals(reference, fixed)
                    assertEquals(value, label.text.toString())
                    assertEquals(1f, label.textScaleX, .001f)
                    assertTrue(bitmap.width <= box.width)
                    assertTrue(bitmap.height <= box.height)
                    assertTrue(pill.right < box.left)
                    assertTrue(pill.left > 0 && box.right < face.width)
                    assertTrue(kotlin.math.abs(pill.left - (face.width - box.right)) <= 2)
                }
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
        assertTrue(pill.height < box.height)
        assertTrue(kotlin.math.abs(box.top + box.bottom - pill.top - pill.bottom) <= 2)
        val bitmap = (ink.drawable as BitmapDrawable).bitmap
        assertTrue(bitmap.height - 2 <= pill.height + 1)
        assertEquals(pill.width, pill.height)
        assertEquals(GradientDrawable.OVAL, (pill.background as GradientDrawable).shape)
        assertEquals("-8°", reading.text.toString())
        assertEquals(1f, reading.textScaleX, .001f)
        assertEquals(View.VISIBLE, ink.visibility)
        assertNotNull(ink.drawable)
    }
    @Test fun bothPlusStylesUseTheApprovedWeatherIconProportion() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 140 to 140, 224 to 100)) {
            for (edge in listOf(false, true)) {
                val g = WeatherPulseViews.geometry(context, w.toFloat(), h.toFloat(), WeatherTemperature.CELSIUS, edge)
                assertEquals(g.height * .92f, g.icon, .01f)
                val root = WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), "-7°",
                    R.drawable.weather_cloud, edge = edge).apply(context, FrameLayout(context))
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                val pill = root.findViewById<View>(R.id.weather_pulse_pill)
                val icon = root.findViewById<View>(R.id.weather_pulse_icon)
                assertEquals(g.icon, icon.height.toFloat(), 1f)
                assertEquals(icon.height, icon.width)
                assertEquals(pill.right - pill.height / 2f,
                    pill.left + icon.left + icon.width / 2f + icon.translationX, 1.5f)
            }
        }
    }

    @Test fun reapplyingPlusOneRestoresCircleAndIcon() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 140 to 140, 224 to 100)) {
            val one = WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), "-7°", R.drawable.weather_sun)
            val two = WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), "-7°", R.drawable.weather_sun, edge = true)
            val root = one.apply(context, FrameLayout(context))
            fun layout() {
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
            }
            val pill = root.findViewById<View>(R.id.weather_pulse_pill)
            val icon = root.findViewById<View>(R.id.weather_pulse_icon)
            val temp = root.findViewById<View>(R.id.weather_pulse_temp_box)
            fun snapshot() = listOf(pill.left.toFloat(), pill.width.toFloat(), pill.height.toFloat(),
                icon.left.toFloat(), icon.width.toFloat(), icon.translationX, temp.left.toFloat(), temp.width.toFloat())
            layout()
            val before = snapshot()
            repeat(2) {
                two.reapply(context, root)
                layout()
                assertEquals(0, pill.left)
                assertEquals(GradientDrawable.RECTANGLE, (pill.background as GradientDrawable).shape)
                one.reapply(context, root)
                layout()
                assertEquals(before, snapshot())
                assertEquals(GradientDrawable.OVAL, (pill.background as GradientDrawable).shape)
                assertEquals(0f, icon.translationX, .01f)
            }
        }
    }

    @Test fun growingWidthKeepsTheWeatherAccentAtTheSameSize() {
        val compact = WeatherPulseViews.geometry(context, 144f, 96f, WeatherTemperature.CELSIUS)
        val wide = WeatherPulseViews.geometry(context, 224f, 96f, WeatherTemperature.CELSIUS)
        assertEquals(compact.textDp, wide.textDp, .01f)
        assertEquals(compact.height, wide.height, .01f)
        assertEquals(compact.pillWidth, wide.pillWidth, .01f)
    }

    @Test fun normalCelsiusUsesLargeNaturalInkAtCompactSize() {
        val geometry = WeatherPulseViews.geometry(context, 140f, 96f, WeatherTemperature.CELSIUS)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
            textSize = geometry.textDp
        }
        val bounds = Rect()
        p.getTextBounds("-16°", 0, 4, bounds)
        // The rejected alpha24 had about 25% of the face height in ink.
        // At this reference size the fixed two-digit design must exceed it.
        assertTrue("Temperature too small: ${bounds.height()}", bounds.height() >= 96f * .29f)
    }
}
