package com.marketwidget.rates

import android.graphics.Color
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
class GlassPaletteTest {
    private val context get() = RuntimeEnvironment.getApplication()
    @Test fun globalToneIsExplicitAndSurvivesIndividualStyles() {
        val prefs = WidgetAppearance.prefs(context)
        prefs.edit().clear().commit()
        try {
            assertEquals(GlassPalette.Tone.LIGHT,WidgetAppearance.glassTone(context))
            WidgetAppearance.saveGlassTone(context,GlassPalette.Tone.DARK)
            WidgetAppearance.saveStyle(context,51,WidgetAppearance.Style.GLASS,4)
            assertEquals(GlassPalette.Tone.DARK,WidgetAppearance.glassTone(context))
            WidgetAppearance.inheritStyle(context,51)
            assertEquals(GlassPalette.Tone.DARK,WidgetAppearance.glassTone(context))
        } finally { prefs.edit().clear().commit() }
    }

    @Test fun searchVariantsHaveDistinctGlassPanels() {
        assertTrue(SearchWidgets.glassExcluded(SearchStyle.PLUS_I).isEmpty())
        assertEquals(setOf(R.id.search_ai,R.id.search_pill_content),SearchWidgets.glassExcluded(SearchStyle.PLUS_II))
        assertEquals(setOf(R.id.search_pill_content),SearchWidgets.glassExcluded(SearchStyle.PLUS_III))
        assertTrue(SearchWidgets.glassExcluded(SearchStyle.CLASSIC).isEmpty())
    }

    @Test fun paletteUpdatesTextIconsAndRestoresPreview() {
        val root = RemoteViews(context.packageName,R.layout.widget_search_plus).apply(context,FrameLayout(context))
        val label = root.findViewById<TextView>(R.id.search_field)
        val google = root.findViewById<ImageView>(R.id.search_google)
        val original = label.currentTextColor
        val undo = GlassPalette.preview(context,root,GlassPalette.Tone.DARK)
        assertEquals(GlassPalette.primary(context,GlassPalette.Tone.DARK),label.currentTextColor)
        assertEquals(GlassPalette.accent(context,GlassPalette.Tone.DARK),google.imageTintList!!.defaultColor)
        undo()
        assertEquals(original,label.currentTextColor)
    }

    @Test fun discPaletteReapplyRecolorsBothFlipperChildren() {
        val root = RemoteViews(context.packageName,R.layout.glass_widget_analog_digit_discs)
            .apply(context,FrameLayout(context))
        val masks = DigitDisc.entries.flatMap { listOf(it.first,it.second) }
        fun checkTone(tone: GlassPalette.Tone) {
            for (id in masks) assertEquals("Disc mask " + id,GlassPalette.accent(context,tone),
                root.findViewById<ImageView>(id).imageTintList!!.defaultColor)
            assertEquals(GlassPalette.primary(context,tone),
                root.findViewById<ImageView>(R.id.disc_window).imageTintList!!.defaultColor)
        }
        for (tone in listOf(GlassPalette.Tone.DARK,GlassPalette.Tone.LIGHT,GlassPalette.Tone.DARK)) {
            val update = RemoteViews(context.packageName,R.layout.glass_widget_analog_digit_discs)
            GlassPalette.apply(context,update,tone)
            update.reapply(context,root)
            checkTone(tone)
            for (disc in DigitDisc.entries) {
                val flipper = root.findViewById<android.widget.ViewFlipper>(disc.flipper)
                flipper.displayedChild = 1 - flipper.displayedChild
            }
            checkTone(tone)
        }
    }

    @Test fun classicRefreshIsIncludedInFrostedPanels() {
        val root = RemoteViews(context.packageName,R.layout.widget_rates).apply(context,FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(210,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300,View.MeasureSpec.EXACTLY))
        root.layout(0,0,210,300)
        val button = GlassPanels.collect(context,root,210,300).single { it.id == R.id.refresh_button }
        assertTrue(button.radius > 0f)
        assertTrue(button.rect.width() > 0f)
    }
}
