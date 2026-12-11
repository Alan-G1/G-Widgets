package com.marketwidget.rates

import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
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
class SearchWidgetsTest {
    private val context get() = RuntimeEnvironment.getApplication()
    @Test fun homeScreenLensShortcutHasExplicitComponentAndExtra() {
        val intent = SearchActions.integratedLensIntent()
        assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
        assertEquals("google://lens", intent.dataString)
        assertEquals("com.google.android.googlequicksearchbox", intent.component?.packageName)
        assertEquals("com.google.android.apps.search.lens.LensExportedActivity", intent.component?.className)
        assertTrue(intent.getBooleanExtra("LensHomescreenShortcut", false))
    }

    @Test fun integratedLensUsesGoogleAppDeepLink() {
        val intent = LensActionActivity.integratedIntent()
        assertEquals(android.content.Intent.ACTION_VIEW, intent.action)
        assertEquals("com.google.android.googlequicksearchbox", intent.`package`)
        assertEquals("googleapp", intent.data?.scheme)
        assertEquals("lens", intent.data?.host)
        assertEquals("KAw", intent.data?.getQueryParameter("lens_data"))
        assertTrue(intent.hasCategory(android.content.Intent.CATEGORY_BROWSABLE))
    }

    @Test fun chooserFollowsIndividualWidgetAppearance() {
        val glassId = 94530
        val materialId = 94531
        val oldStyle = WidgetAppearance.style(context)
        val oldBlur = WidgetAppearance.blur(context)
        try {
            WidgetAppearance.saveStyle(context, null, WidgetAppearance.Style.MATERIAL, 4)
            WidgetAppearance.saveStyle(context, glassId, WidgetAppearance.Style.GLASS, 4)
            assertFalse(SearchChoiceActivity.usesGlass(context, null))
            assertTrue(SearchChoiceActivity.usesGlass(context, glassId))
            WidgetAppearance.saveStyle(context, null, WidgetAppearance.Style.GLASS, 4)
            WidgetAppearance.saveStyle(context, materialId, WidgetAppearance.Style.MATERIAL, 4)
            assertTrue(SearchChoiceActivity.usesGlass(context, null))
            assertFalse(SearchChoiceActivity.usesGlass(context, materialId))
        } finally {
            WidgetAppearance.inheritStyle(context, glassId)
            WidgetAppearance.inheritStyle(context, materialId)
            WidgetAppearance.saveStyle(context, null, oldStyle, oldBlur)
        }
    }

    @Test fun chooserFallbackRemainsTranslucentAndIncreasesContrast() {
        for (tone in GlassPalette.Tone.entries) {
            val blur = SearchChoiceActivity.surfaceColor(tone, true)
            val fallback = SearchChoiceActivity.surfaceColor(tone, false)
            assertTrue(android.graphics.Color.alpha(blur) in 1..254)
            assertTrue(android.graphics.Color.alpha(fallback) in 1..254)
            assertTrue(android.graphics.Color.alpha(fallback) > android.graphics.Color.alpha(blur))
            assertEquals(blur and 0xffffff, fallback and 0xffffff)
        }
    }

    @Test fun allSearchIconsInflateAndDraw() {
        val icons = SearchAi.entries.map { it.icon } + listOf(
            R.drawable.ic_search_google, R.drawable.ic_search_lens, R.drawable.ic_search_magnifier)
        for (id in icons) {
            val drawable = requireNotNull(context.getDrawable(id))
            val bitmap = android.graphics.Bitmap.createBitmap(48, 48, android.graphics.Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, 48, 48)
            drawable.draw(android.graphics.Canvas(bitmap))
            val pixels = IntArray(48 * 48)
            bitmap.getPixels(pixels, 0, 48, 0, 0, 48, 48)
            assertTrue("Empty icon: $id", pixels.any { android.graphics.Color.alpha(it) > 0 })
        }
    }

    @Test fun plusStylesSurviveRestore() {
        val ids = intArrayOf(94510, 94511)
        try {
            for (variant in SearchStyle.entries) {
                SearchWidgets.saveStyle(context, ids[0], variant)
                SearchWidgets.restore(context, intArrayOf(ids[0]), intArrayOf(ids[1]))
                assertEquals(variant, SearchWidgets.style(context, ids[1]))
            }
        } finally { SearchWidgets.delete(context, ids) }
    }

    @Test fun aiSelectionIsPerInstanceAndRestored() {
        val ids = intArrayOf(94501, 94502, 94503)
        try {
            SearchWidgets.save(context, ids[0], SearchAi.ALICE)
            SearchWidgets.save(context, ids[1], SearchAi.GROK)
            SearchWidgets.saveStyle(context, ids[0], SearchStyle.CLASSIC)
            assertFalse(SearchWidgets.isPlus(context, ids[0]))
            assertTrue(SearchWidgets.isPlus(context, ids[1]))
            assertEquals(SearchAi.ALICE, SearchWidgets.selected(context, ids[0]))
            assertEquals(SearchAi.GROK, SearchWidgets.selected(context, ids[1]))
            SearchWidgets.restore(context, intArrayOf(ids[0]), intArrayOf(ids[2]))
            assertFalse(SearchWidgets.isPlus(context, ids[2]))
            assertEquals(SearchAi.ALICE, SearchWidgets.selected(context, ids[2]))
            assertEquals(SearchAi.GEMINI, SearchWidgets.selected(context, ids[0]))
        } finally { SearchWidgets.delete(context, ids) }
    }
    @Test fun bothSearchLayoutsKeepSeparateTargetsAndMatchingPillHeight() {
        for (plus in listOf(false, true)) {
            val root = SearchWidgets.views(context, plus, size = SizeF(300f, 64f)).apply(context, FrameLayout(context))
            root.measure(View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(64, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, 300, 64)
            val google = root.findViewById<ImageView>(R.id.search_google)
            val lens = root.findViewById<ImageView>(R.id.search_lens)
            val field = root.findViewById<View>(R.id.search_field)
            val ai = root.findViewById<ImageView>(R.id.search_ai)
            assertNotNull(google.drawable)
            assertNotNull(lens.drawable)
            assertTrue(field.width > 0)
            if (plus) {
                assertNotNull(ai)
                assertEquals(field.height, ai.height)
                val background = root.findViewById<View>(android.R.id.background)
                assertEquals(background.paddingTop, background.paddingLeft)
                assertEquals(background.paddingTop, background.paddingBottom)
                assertTrue(ai.width > ai.height)
                assertNull(root.findViewById<View>(R.id.search_magnifier))
            } else {
                assertNull(ai)
                assertEquals(14, google.paddingRight)
                assertNotNull(root.findViewById<View>(R.id.search_magnifier))
            }
        }
    }
}
