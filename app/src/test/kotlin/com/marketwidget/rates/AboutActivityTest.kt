package com.marketwidget.rates

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AboutActivityTest {
    @Test fun socialCardsAreCompactAndHeaderAndLabelsCentered() {
        val activity = Robolectric.buildActivity(AboutActivity::class.java).setup().get()
        val shell = activity.findViewById<android.widget.FrameLayout>(android.R.id.content).getChildAt(0) as LinearLayout
        val root = (shell.getChildAt(1) as ScrollView).getChildAt(0) as LinearLayout
        val header = root.getChildAt(0) as LinearLayout
        val socials = root.getChildAt(1) as LinearLayout
        val info = root.getChildAt(2) as LinearLayout
        for (i in 1..3) {
            val label = header.getChildAt(i) as TextView
            assertEquals(Gravity.CENTER, label.gravity)
            assertEquals(-1, label.layoutParams.width)
        }
        val width = View.MeasureSpec.makeMeasureSpec(SettingsUi.dp(activity, 320), View.MeasureSpec.EXACTLY)
        val height = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        root.measure(width, height)
        for (i in 0..1) {
            val card = socials.getChildAt(i) as LinearLayout
            assertEquals(SettingsUi.dp(activity, 68), card.minimumHeight)
            assertEquals(Gravity.CENTER, (card.getChildAt(1) as TextView).gravity)
            assertEquals(-1, card.getChildAt(1).layoutParams.width)
            assertTrue(card.isClickable)
            assertEquals(info.getChildAt(0).measuredHeight, card.measuredHeight)
        }
        assertEquals(3, root.childCount)
    }
}
