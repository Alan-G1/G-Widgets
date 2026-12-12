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
    @Test fun ratesHomeTargetsInstalledWidgetBeforeDefaults() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertEquals(listOf<Int?>(null), RatesSettingsActivity.homeTargets(intArrayOf()))
        val single = RatesSettingsActivity.homeTargets(intArrayOf(147)).single()
        assertEquals(147, single)
        val intent = RatesSettingsActivity.settingsIntent(activity, single)
        assertEquals(147, intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
        assertEquals(listOf<Int?>(147, 161, null),
            RatesSettingsActivity.homeTargets(intArrayOf(161, 147)))
        assertFalse(RatesSettingsActivity.settingsIntent(activity, null)
            .hasExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID))
    }

    @Test fun categoriesHaveEqualMeasuredBounds() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val group = SettingsUi.categoryGroup(activity)
        group.addView(SettingsUi.category(activity, R.string.home_rates, R.string.home_rates_hint,
            R.drawable.ic_category_rates, R.color.widget_icon_usd) {})
        group.addView(SettingsUi.category(activity, R.string.home_weather, R.string.home_weather_hint,
            R.drawable.weather_partly, R.color.widget_icon_gram) {})
        group.addView(SettingsUi.category(activity, R.string.home_clocks, R.string.home_clocks_hint,
            R.drawable.ic_category_clock, R.color.widget_icon_mnt) {})
        group.addView(SettingsUi.category(activity, R.string.appearance_title, R.string.appearance_home_hint,
            R.drawable.ic_category_transparency, R.color.widget_icon_btc) {})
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

    @Test fun transparencySummaryIsCompactWithoutChangingTitle() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = LinearLayout(activity)
        val summary = SettingsUi.preference(activity, root, R.string.appearance_global, "35%", summarySp = 13f) {}
        val labels = (root.getChildAt(0) as LinearLayout).getChildAt(0) as LinearLayout
        val title = labels.getChildAt(0) as android.widget.TextView
        fun sp(value: Float) = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, value, activity.resources.displayMetrics)
        assertEquals(sp(17f), title.textSize, .01f)
        assertEquals(sp(13f), summary.textSize, .01f)
    }

    @Test fun settingsScrollWithoutVisibleScrollbar() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = SettingsUi.screen(activity)
        val scroll = root.parent as ScrollView
        assertFalse(scroll.isVerticalScrollBarEnabled)
        assertTrue(scroll.clipToPadding)
    }
    @Test fun lastSettingsRowScrollsFullyIntoView() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val root = SettingsUi.screen(activity)
        val scroll = root.parent as ScrollView
        repeat(12) {
            root.addView(View(activity), LinearLayout.LayoutParams(-1, SettingsUi.dp(activity, 80)))
        }
        val width = SettingsUi.dp(activity, 320)
        val height = SettingsUi.dp(activity, 400)
        scroll.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        scroll.layout(0, 0, width, height)
        scroll.scrollTo(0, root.height)
        assertTrue(scroll.scrollY > 0)
        val last = root.getChildAt(root.childCount - 1)
        assertTrue(root.top + last.bottom - scroll.scrollY <= scroll.height - scroll.paddingBottom)
        assertEquals(SettingsUi.dp(activity, 8), root.paddingBottom)
    }

    @Test fun ratesLayoutKeepsControlsWithoutOldHeaderOrScrollbar() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val scroll = activity.layoutInflater.inflate(R.layout.activity_main, null) as ScrollView
        assertFalse(scroll.isVerticalScrollBarEnabled)
        assertTrue(scroll.clipToPadding)
        assertNotNull(scroll.findViewById<View>(R.id.selection_count))
        assertNotNull(scroll.findViewById<View>(R.id.refresh_now))
        for (instrument in RateInstrument.entries) assertNotNull(scroll.findViewById<View>(instrument.switchId))
        val root = scroll.getChildAt(0) as LinearLayout
        assertEquals(R.id.rates_scope, root.getChildAt(0).id)
        for (instrument in RateInstrument.entries) {
            val control = scroll.findViewById<CompactRatesSwitch>(instrument.switchId)
            val card = control.parent as LinearLayout
            assertEquals(SettingsUi.dp(activity, 72), card.minimumHeight)
            assertTrue(control.minimumHeight >= SettingsUi.dp(activity, 48))
        }
    }

    @Test fun sharedToolbarStaysOutsideScrollingContent() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val content = SettingsUi.screen(activity, "Appearance")
        val scroll = content.parent as ScrollView
        val shell = scroll.parent as LinearLayout
        assertEquals(2, shell.childCount)
        val header = shell.getChildAt(0) as LinearLayout
        assertEquals("Appearance", (header.getChildAt(1) as android.widget.TextView).text.toString())
        assertEquals(SettingsUi.dp(activity, 48), header.getChildAt(0).layoutParams.width)
        assertSame(scroll, shell.getChildAt(1))
    }

    @Test fun pinnedActionIsOutsideScrollAndBelowIt() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val content = SettingsUi.screen(activity, "Appearance")
        val scroll = content.parent as ScrollView
        val shell = scroll.parent as LinearLayout
        val action = SettingsUi.button(activity, android.R.string.ok) {}
        SettingsUi.pinAction(activity, content, action)
        assertEquals(3, shell.childCount)
        assertSame(scroll, shell.getChildAt(1))
        assertSame(action, (shell.getChildAt(2) as LinearLayout).getChildAt(0))
        assertEquals(1f, (scroll.layoutParams as LinearLayout.LayoutParams).weight, 0f)
    }

    @Test fun ratesSwitchesHaveMaterialTrackOutlineAndPlainThumbs() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        for (night in listOf(android.content.res.Configuration.UI_MODE_NIGHT_NO,
                android.content.res.Configuration.UI_MODE_NIGHT_YES)) {
            val configuration = android.content.res.Configuration(activity.resources.configuration)
            configuration.uiMode = (configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            val themed = android.view.ContextThemeWrapper(activity.createConfigurationContext(configuration), R.style.AppTheme)
            val root = android.view.LayoutInflater.from(themed).inflate(R.layout.activity_main, null)
            for (instrument in RateInstrument.entries) {
                val control = root.findViewById<com.google.android.material.materialswitch.MaterialSwitch>(instrument.switchId)
                assertNull(control.thumbIconDrawable)
                assertNotNull(control.trackDecorationDrawable)
                val on = intArrayOf(android.R.attr.state_enabled, android.R.attr.state_checked)
                val off = intArrayOf(android.R.attr.state_enabled, -android.R.attr.state_checked)
                val track = requireNotNull(control.trackTintList)
                val thumb = requireNotNull(control.thumbTintList)
                val border = requireNotNull(control.trackDecorationTintList)
                assertEquals(themed.getColor(R.color.widget_button_bg), track.getColorForState(on, 0))
                assertEquals(themed.getColor(R.color.widget_button_icon), thumb.getColorForState(on, 0))
                assertEquals(themed.getColor(R.color.rates_switch_outline), border.getColorForState(off, 0))
                assertEquals(android.graphics.Color.TRANSPARENT, border.getColorForState(on, 1))
                assertNotEquals(track.getColorForState(off, 0), border.getColorForState(off, 0))
                control.isChecked = false
                assertFalse(control.isChecked)
                control.performClick()
                assertTrue(control.isChecked)
                control.performClick()
                assertFalse(control.isChecked)
                assertTrue(control.minimumHeight >= SettingsUi.dp(activity, 48))
            }
        }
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
    @Test fun appButtonsShareRoundedDynamicFilledStyle() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val themed = android.view.ContextThemeWrapper(activity, R.style.AppTheme)
        val inflater = android.view.LayoutInflater.from(themed)
        val weather = inflater.inflate(R.layout.activity_weather_config, null)
        val rates = inflater.inflate(R.layout.activity_main, null)
        val buttons = listOf(
            weather.findViewById<android.widget.Button>(R.id.weather_save_source),
            weather.findViewById<android.widget.Button>(R.id.weather_search),
            rates.findViewById<android.widget.Button>(R.id.refresh_now),
            SettingsUi.button(activity, android.R.string.ok) {}
        )
        for (button in buttons) {
            assertTrue(button.background is android.graphics.drawable.RippleDrawable)
            assertFalse(button.isAllCaps)
            assertTrue(button.minimumHeight >= SettingsUi.dp(activity, 56))
            assertEquals(activity.getColor(R.color.settings_on_primary), button.currentTextColor)
            button.isEnabled = false
            assertNotEquals(activity.getColor(R.color.widget_button_text), button.currentTextColor)
        }
    }
}
