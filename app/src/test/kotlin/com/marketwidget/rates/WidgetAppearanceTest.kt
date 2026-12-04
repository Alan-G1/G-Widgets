package com.marketwidget.rates

import android.content.res.Configuration
import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetAppearanceTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun reset() = context.getSharedPreferences("widget_appearance", 0).edit().clear().commit()

    @Test fun independentOverridesFollowGlobalOnlyWhenUnspecified() {
        reset()
        try {
            assertEquals(0, WidgetAppearance.effective(context, 1))
            WidgetAppearance.saveDefault(context, 40)
            assertEquals(40, WidgetAppearance.effective(context, 1))
            WidgetAppearance.saveOverride(context, 1, 0)
            WidgetAppearance.saveOverride(context, 2, 75)
            WidgetAppearance.saveDefault(context, 55)
            assertEquals(0, WidgetAppearance.effective(context, 1))
            assertEquals(75, WidgetAppearance.effective(context, 2))
            assertEquals(55, WidgetAppearance.effective(context, 3))
            WidgetAppearance.restore(context, intArrayOf(2), intArrayOf(4))
            assertEquals(75, WidgetAppearance.effective(context, 4))
            assertNull(WidgetAppearance.override(context, 2))
            WidgetAppearance.saveOverride(context, 1, null)
            assertEquals(55, WidgetAppearance.effective(context, 1))
            WidgetAppearance.delete(context, intArrayOf(4))
            assertEquals(55, WidgetAppearance.effective(context, 4))
        } finally { reset() }
    }

    @Test fun opacityResourcesPreserveDynamicColorsInBothThemes() {
        for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
            val config = Configuration(context.resources.configuration)
            config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            val themed = context.createConfigurationContext(config)
            val color = themed.getColor(R.color.widget_bg)
            for (p in 5..100 step 5) {
                val tint = WidgetAppearance.tint(themed, p)!!.defaultColor
                assertEquals(color and 0xffffff, tint and 0xffffff)
                assertEquals((255 * (100 - p) / 100f).toDouble(), Color.alpha(tint).toDouble(), 1.0)
            }
        }
        assertNull(WidgetAppearance.tint(context, 0))
    }

    @Test fun remoteViewsTintOnlyBackgroundAndCanRestoreOpaque() {
        reset()
        try {
            val id = 102
            WidgetAppearance.saveOverride(context, id, 50)
            val layout = R.layout.widget_rates
            val original = RemoteViews(context.packageName, layout).apply(context, FrameLayout(context))
            val initialTextColor = original.findViewById<TextView>(R.id.header_title).currentTextColor
            val views = RemoteViews(context.packageName, layout)
            WidgetAppearance.apply(context, views, android.R.id.background, id)
            val rendered = views.apply(context, FrameLayout(context))
            val background = rendered.findViewById<View>(android.R.id.background)
            assertEquals(128, Color.alpha(background.backgroundTintList!!.defaultColor))
            assertEquals(initialTextColor, rendered.findViewById<TextView>(R.id.header_title).currentTextColor)
            WidgetAppearance.saveOverride(context, id, 0)
            val opaque = RemoteViews(context.packageName, layout)
            WidgetAppearance.apply(context, opaque, android.R.id.background, id)
            opaque.reapply(context, rendered)
            assertNull(background.backgroundTintList)
        } finally { reset() }
    }
}
