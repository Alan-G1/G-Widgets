package com.marketwidget.rates

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppearanceSliderCardsTest {
    @Test fun globalCardsRemainVerticalAtAllWidths() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val cards = AppearanceSliderCards(activity, true)
        for (width in listOf(280, 360, 720)) {
            cards.measure(View.MeasureSpec.makeMeasureSpec(SettingsUi.dp(activity, width), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            assertEquals(LinearLayout.VERTICAL, cards.orientation)
            assertEquals(2, cards.childCount)
            assertSame(cards.blurCard, cards.getChildAt(0))
            assertSame(cards.tintCard, cards.getChildAt(1))
            assertEquals(-1, cards.blurCard.layoutParams.width)
            assertEquals(-1, cards.tintCard!!.layoutParams.width)
        }
    }

    @Test fun individualEditorHasOnlyBlur() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val cards = AppearanceSliderCards(activity, false)
        assertEquals(1, cards.childCount)
        assertNull(cards.tintCard)
    }
}
