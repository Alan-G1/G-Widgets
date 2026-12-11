package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassTintTest {
    @Test fun tintReachesRimWithoutChangingOriginalRimOrSilhouette() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        for (radius in listOf(14f, 24f, 50f)) {
            val region = Rect(0,0,100,100)
            val surface = ClockGlassImage.renderSurface(source, region, radius, 40f, 0)
            val base = surface.bitmap
            val zero = GlassTint.apply(base, surface.rim, GlassPalette.Tone.LIGHT, 0)
            val original = ClockGlassImage.render(source, region, radius, 40f, 0)
            assertTrue(original.sameAs(zero))
            assertSame(zero, GlassTint.apply(base, surface.rim, GlassPalette.Tone.DARK, 0))
            val dark = GlassTint.apply(base, surface.rim, GlassPalette.Tone.LIGHT, 60)
            val light = GlassTint.apply(base, surface.rim, GlassPalette.Tone.DARK, 60)
            // Pixel 2 used to belong to the un-tinted strip. Both colors must
            // extend to the surface directly under the rim, not stop short.
            for (p in listOf(2, 3, 10, 50, 97)) {
                assertTrue(Color.red(dark.getPixel(p,50)) < Color.red(zero.getPixel(p,50)))
                assertTrue(Color.red(light.getPixel(p,50)) > Color.red(zero.getPixel(p,50)))
            }
            for (x in 0 until 100) for (y in 0 until 100) {
                assertEquals(Color.alpha(zero.getPixel(x,y)), Color.alpha(dark.getPixel(x,y)))
                assertEquals(Color.alpha(zero.getPixel(x,y)), Color.alpha(light.getPixel(x,y)))
            }
            assertEquals(Color.GRAY, base.getPixel(50,50))
            // The very same rim drawing over a reference tinted surface must
            // match the production output, including antialiased edge pixels.
            val expected = base.copy(Bitmap.Config.ARGB_8888, true)
            android.graphics.Canvas(expected).drawPaint(android.graphics.Paint().apply {
                color = GlassTint.color(GlassPalette.Tone.DARK, 60)
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
            })
            ClockGlassImage.drawRim(expected, surface.rim)
            assertTrue(expected.sameAs(light))
        }
        assertEquals(0, GlassTint.normalize(-10))
        assertEquals(60, GlassTint.normalize(99))
    }

    @Test fun globalSettingDoesNotDependOnWidgetStyleOverrides() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = WidgetAppearance.prefs(context)
        prefs.edit().clear().commit()
        try {
            assertEquals(0, WidgetAppearance.glassTint(context))
            WidgetAppearance.saveGlassTint(context, 23)
            WidgetAppearance.saveStyle(context, 1, WidgetAppearance.Style.GLASS, 0)
            WidgetAppearance.saveStyle(context, 2, WidgetAppearance.Style.GLASS, 10)
            assertEquals(25, WidgetAppearance.glassTint(context))
            WidgetAppearance.inheritStyle(context, 1)
            assertEquals(25, WidgetAppearance.glassTint(context))
        } finally { prefs.edit().clear().commit() }
    }
}
