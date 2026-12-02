package com.marketwidget.rates

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsUiTest {
    @Test fun categoriesHaveEqualMeasuredBounds() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val group = SettingsUi.categoryGroup(activity)
        group.addView(SettingsUi.category(activity, R.string.home_rates, R.string.home_rates_hint,
            R.drawable.ic_category_rates, R.color.widget_icon_usd) {})
        group.addView(SettingsUi.category(activity, R.string.home_weather, R.string.home_weather_hint,
            R.drawable.weather_partly, R.color.widget_icon_gram) {})
        group.addView(SettingsUi.category(activity, R.string.home_clocks, R.string.home_clocks_hint,
            R.drawable.ic_category_clock, R.color.widget_icon_mnt) {})
        for (width in listOf(320, 400)) {
            group.measure(View.MeasureSpec.makeMeasureSpec(SettingsUi.dp(activity, width), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            val first = group.getChildAt(0)
            assertTrue(first.measuredHeight >= SettingsUi.dp(activity, 76))
            assertTrue(first.measuredWidth < group.measuredWidth)
            for (i in 1 until group.childCount) {
                assertEquals(first.measuredHeight, group.getChildAt(i).measuredHeight)
                assertEquals(first.measuredWidth, group.getChildAt(i).measuredWidth)
            }
        }
    }

    @Test fun settingsScrollWithoutVisibleScrollbar() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = SettingsUi.screen(activity)
        val scroll = root.parent as ScrollView
        assertFalse(scroll.isVerticalScrollBarEnabled)
        assertTrue(scroll.clipToPadding)
    }
    @Test fun ratesLayoutKeepsControlsWithoutOldHeaderOrScrollbar() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val scroll = activity.layoutInflater.inflate(R.layout.activity_main, null) as ScrollView
        assertFalse(scroll.isVerticalScrollBarEnabled)
        assertTrue(scroll.clipToPadding)
        assertNotNull(scroll.findViewById<View>(R.id.rates_back))
        assertNotNull(scroll.findViewById<View>(R.id.selection_count))
        assertNotNull(scroll.findViewById<View>(R.id.refresh_now))
        for (instrument in RateInstrument.entries) assertNotNull(scroll.findViewById<View>(instrument.switchId))
        val root = scroll.getChildAt(0) as LinearLayout
        assertEquals(R.id.rates_back, root.getChildAt(0).id)
        assertNotNull(root.getChildAt(1).findViewById<View>(R.id.selection_count))
    }

    @Test fun onlyOpenMeteoIsShownAndModelRemainsSelectable() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        for (allowDefault in listOf(false, true)) {
            val root = LinearLayout(activity)
            val picker = WeatherSourcePicker(activity, root, WeatherSource.DWD_ICON, allowDefault)
            assertEquals(2, root.childCount)
            val provider = root.getChildAt(0) as LinearLayout
            assertFalse(provider.isClickable)
            assertEquals(1, provider.childCount)
            val labels = provider.getChildAt(0) as LinearLayout
            assertEquals("Open-Meteo", (labels.getChildAt(1) as android.widget.TextView).text.toString())
            assertTrue(root.getChildAt(1).isClickable)
            assertEquals(WeatherSource.DWD_ICON, picker.selected())
        }
    }
}
