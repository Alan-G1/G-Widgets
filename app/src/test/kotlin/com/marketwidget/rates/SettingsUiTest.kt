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
}
