package com.marketwidget.rates

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassPanelsTest {
    @Test fun inkRemainsLightRegardlessOfOriginalPanelTextColor() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val face = android.widget.FrameLayout(context)
        val label = android.widget.TextView(context).apply { id = R.id.search_field; setTextColor(Color.BLACK) }
        face.addView(label)
        val panel = GlassPanels.Panel(R.id.search_pill_content,RectF(0f,0f,100f,40f),20f,0xffffff,0)
        val first = GlassPanels.inks(context,face,listOf(panel)).single().selected
        label.setTextColor(Color.WHITE)
        val second = GlassPanels.inks(context,face,listOf(panel)).single().selected
        assertEquals(context.getColor(android.R.color.system_neutral1_50),first)
        assertEquals(first,second)
    }

    @Test fun initialWallpaperOverlayKeepsTheActualWallpaperVisible() {
        val base = Bitmap.createBitmap(100,60,Bitmap.Config.ARGB_8888)
        val panel = GlassPanels.Panel(R.id.search_pill_content,RectF(10f,10f,90f,50f),15f,0xffffff,0)
        val result = GlassPanels.compose(base,100,60,listOf(panel),soften = false)
        assertEquals(0,Color.alpha(result.getPixel(5,5)))
        assertEquals(GlassPanels.TINT_ALPHA,Color.alpha(result.getPixel(50,30)))
    }

    @Test fun panelOnlyChangesLocalParentPixelsWithoutWarping() {
        val base = Bitmap.createBitmap(200,100,Bitmap.Config.ARGB_8888)
        base.eraseColor(Color.BLUE)
        val panel = GlassPanels.Panel(R.id.search_pill_content,RectF(40f,20f,160f,80f),18f,0xffffff,0)
        val result = GlassPanels.compose(base,200,100,listOf(panel))
        assertEquals(Color.BLUE,result.getPixel(10,50))
        assertEquals(Color.BLUE,base.getPixel(100,50))
        val center = result.getPixel(100,50)
        assertTrue(Color.red(center) in 62..66)
        assertTrue(Color.green(center) in 62..66)
        assertEquals(255,Color.blue(center))
        assertSame(result,GlassPanels.compose(base,200,100,listOf(panel)))
    }

    @Test fun weatherBandFadesTowardItsOpenLeftEdge() {
        val base = Bitmap.createBitmap(100,60,Bitmap.Config.ARGB_8888)
        base.eraseColor(Color.BLUE)
        val panel = GlassPanels.Panel(R.id.weather_pulse_pill,RectF(0f,10f,80f,50f),20f,0xffffff,-1)
        val image = GlassPanels.compose(base,100,60,listOf(panel))
        assertTrue(Color.red(image.getPixel(1,30)) < 8)
        assertTrue(Color.red(image.getPixel(60,30)) > 35)
        assertEquals(Color.BLUE,image.getPixel(90,30))
    }
}
