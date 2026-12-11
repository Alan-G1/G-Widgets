package com.marketwidget.rates

import android.app.Activity
import android.view.View
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppearanceStyleCardsTest {
    @Test fun selectionIsExclusiveAndNotifiesOnlyOnChange() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val changes = mutableListOf<WidgetAppearance.Style>()
        val cards = AppearanceStyleCards(activity, WidgetAppearance.Style.GLASS) { changes += it }
        assertEquals(2, cards.childCount)
        val material = cards.getChildAt(0)
        val glass = cards.getChildAt(1)
        assertFalse(material.isSelected)
        assertTrue(glass.isSelected)
        assertTrue(glass.createAccessibilityNodeInfo().isChecked)
        material.performClick()
        assertTrue(material.isSelected)
        assertFalse(glass.isSelected)
        assertEquals(listOf(WidgetAppearance.Style.MATERIAL), changes)
        material.performClick()
        assertEquals(1, changes.size)
        cards.select(WidgetAppearance.Style.GLASS)
        assertTrue(glass.isSelected)
        assertFalse(material.isSelected)
        assertEquals(1, changes.size)
        assertTrue(material.minimumHeight >= SettingsUi.dp(activity, 48))
    }
}
