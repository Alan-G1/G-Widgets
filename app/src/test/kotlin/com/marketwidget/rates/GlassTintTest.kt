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
    @Test fun zeroPreservesOriginalAndToneIsOppositeInk() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        val base = ClockGlassImage.render(source, Rect(0,0,100,100), 24f, 40f, 0)
        assertSame(base, GlassTint.apply(base, 24f, GlassPalette.Tone.LIGHT, 0))
        val darkened = GlassTint.apply(base, 24f, GlassPalette.Tone.LIGHT, 40)
        val lightened = GlassTint.apply(base, 24f, GlassPalette.Tone.DARK, 40)
        assertTrue(Color.red(darkened.getPixel(50,50)) < Color.red(base.getPixel(50,50)))
        assertTrue(Color.red(lightened.getPixel(50,50)) > Color.red(base.getPixel(50,50)))
        for (x in 0 until 100) for (y in listOf(0,1,98,99)) {
            assertEquals(base.getPixel(x,y), darkened.getPixel(x,y))
            assertEquals(base.getPixel(x,y), lightened.getPixel(x,y))
        }
        assertEquals(Color.GRAY, base.getPixel(50,50))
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
