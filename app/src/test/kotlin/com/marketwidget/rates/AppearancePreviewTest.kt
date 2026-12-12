package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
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
class AppearancePreviewTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun weatherPreviewUsesActualStyleAndCachedReadingWithoutChangingPreferences() {
        val id = 9871
        val prefs = WeatherWidgets.prefs(context, id)
        prefs.edit().clear().commit()
        try {
            WeatherWidgets.saveConfig(context, id, WeatherCity("Berlin", 52.52, 13.405), null)
            prefs.edit().putString("temp_celsius", "-12").putInt("weather_code", 0)
                .putLong("updated", System.currentTimeMillis()).commit()
            val target = WidgetAppearance.Target(id, WeatherWidgetProvider::class.java.name,
                R.string.weather_widget_name, "Berlin")
            for (style in WeatherStyle.entries) {
                prefs.edit().putString("style", style.key).commit()
                val before = prefs.all.toMap()
                val preview = AppearancePreview.create(context, target, FrameLayout(context))
                val tempId = if (style != WeatherStyle.CLASSIC) R.id.weather_pulse_temp else R.id.weather_temp
                val label = preview.view.findViewById<TextView>(tempId)
                assertEquals(WeatherSourceSettings.temperature(context).format("-12", null), label.text.toString())
                assertEquals(android.R.id.background, preview.background.id)
                assertFalse(label.isClickable)
                assertEquals(before, prefs.all)
            }
        } finally { prefs.edit().clear().commit() }
    }

    @Test fun wallpaperOpeningLeavesOnlyTheRoundedPreviewTransparent() {
        val bitmap = android.graphics.Bitmap.createBitmap(100, 120, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val color = android.graphics.Color.BLUE
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val viewport = android.graphics.RectF(0f, 0f, 100f, 120f)
        val visible = android.graphics.RectF(10f, 20f, 90f, 100f)
        val hole = android.graphics.RectF(10f, 10f, 90f, 80f)
        canvas.drawPath(WallpaperPreviewBackdrop.mask(viewport, hole, visible, 12f), paint)
        assertEquals(color, bitmap.getPixel(50, 5))
        assertEquals(color, bitmap.getPixel(50, 15))
        assertEquals(color, bitmap.getPixel(5, 50))
        assertEquals(color, bitmap.getPixel(50, 90))
        assertEquals(android.graphics.Color.TRANSPARENT, bitmap.getPixel(50, 50))
        bitmap.eraseColor(android.graphics.Color.TRANSPARENT)
        canvas.drawPath(WallpaperPreviewBackdrop.mask(viewport,
            android.graphics.RectF(10f, 30f, 90f, 80f), visible, 12f), paint)
        assertEquals(color, bitmap.getPixel(11, 31))
        assertEquals(android.graphics.Color.TRANSPARENT, bitmap.getPixel(50, 50))
    }

    @Test fun bothStylesKeepTheSameWallpaperBehindThePreview() {
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val host = FrameLayout(activity)
        val label = TextView(activity)
        val rendered = AppearancePreview.create(activity, null, host)
        val material = rendered.background.background
        host.addView(rendered.view, FrameLayout.LayoutParams(140, 100, android.view.Gravity.CENTER))
        activity.setContentView(host)
        host.measure(View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, 240, 200)
        val source = android.graphics.Bitmap.createBitmap(240, 200, android.graphics.Bitmap.Config.ARGB_8888)
            .apply { eraseColor(android.graphics.Color.CYAN) }
        ClockGlass.rememberPreview(9873, source, android.graphics.Rect(0, 0, 240, 200))
        val preview = GlassAppearancePreview(activity, host, rendered, 1f, label, true)
        val backdrop = host.getChildAt(0) as android.widget.ImageView
        fun update(style: WidgetAppearance.Style, transparency: Int) {
            preview.update(style, transparency, 4, GlassPalette.Tone.LIGHT, 0)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(100, java.util.concurrent.TimeUnit.MILLISECONDS)
            assertEquals(View.VISIBLE, backdrop.visibility)
            assertEquals(View.VISIBLE, label.visibility)
        }
        fun bitmap() = (backdrop.drawable as android.graphics.drawable.BitmapDrawable).bitmap
        try {
            update(WidgetAppearance.Style.MATERIAL, 0)
            val wallpaper = bitmap()
            assertEquals(android.graphics.Color.CYAN, wallpaper.getPixel(120, 100))
            assertSame(material, rendered.background.background)
            update(WidgetAppearance.Style.GLASS, 0)
            assertSame(wallpaper, bitmap())
            update(WidgetAppearance.Style.MATERIAL, 100)
            assertSame(wallpaper, bitmap())
            assertSame(material, rendered.background.background)
            assertEquals(WidgetAppearance.tint(activity, 100), rendered.background.backgroundTintList)
        } finally {
            preview.close()
            ClockGlass.clearPreview(intArrayOf(9873))
            source.recycle()
        }
    }

    @Test fun demoWallpaperRespondsToBlurBeforeFirstCapture() {
        val sample = GlassAppearancePreview.demoWallpaper(240, 240)
        val region = android.graphics.Rect(20, 20, 220, 220)
        val clear = ClockGlassImage.render(sample, region, 24f, 40f, 0)
        val blurred = ClockGlassImage.render(sample, region, 24f, 40f, 20)
        try {
            assertFalse(clear.sameAs(blurred))
            assertEquals(clear.width, blurred.width)
            assertEquals(clear.height, blurred.height)
        } finally {
            clear.recycle()
            blurred.recycle()
            sample.recycle()
        }
    }

    @Test fun discsPreviewKeepsTheActualDialAndDefaultPreviewUsesClassicClock() {
        val target = WidgetAppearance.Target(9872, DiscsWidgetProvider::class.java.name,
            R.string.discs_widget_name, "Discs")
        val disc = AppearancePreview.create(context, target, FrameLayout(context))
        assertEquals(R.id.analog_face, disc.background.id)
        assertFalse(disc.background.isClickable)
        val (classic, backgroundId) = AppearancePreview.views(context, null, SizeF(140f, 100f))
        val root = classic.apply(context, FrameLayout(context))
        assertEquals(android.R.id.background, backgroundId)
        assertNotNull(root.findViewById<View>(R.id.clock_time))
    }
}
