package com.marketwidget.rates

import android.graphics.Rect
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PulseWidgetTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun inflate(views: RemoteViews, width: Int, height: Int): View {
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        return root
    }

    private fun checkRectangle(root: View, width: Int, height: Int) {
        val face = root.findViewById<View>(android.R.id.background)
        assertNull(root.background)
        assertNotNull(face.background)
        assertEquals(width, face.width)
        assertEquals(height, face.height)
        assertTrue(abs(face.left * 2 + width - root.width) <= 1)
        assertTrue(abs(face.top * 2 + height - root.height) <= 1)
    }

    private fun natural(view: View) {
        assertEquals(1f, view.scaleX, .0001f)
        assertEquals(1f, view.scaleY, .0001f)
        if (view is TextView) {
            assertEquals(1f, view.textScaleX, .0001f)
            assertEquals(0f, view.paint.textSkewX, .0001f)
        }
        if (view is ViewGroup) for (i in 0 until view.childCount) natural(view.getChildAt(i))
    }

    @Test fun liveFaceFitsEveryTwoDigitValueWithoutStretching() {
        for ((w, h) in listOf(100 to 48, 120 to 60, 120 to 80, 120 to 172, 172 to 80, 232 to 333)) {
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            checkRectangle(root, w, face.height.roundToInt())
            natural(root)
            val hour = root.findViewById<TextClock>(R.id.pulse_hour)
            val minute = root.findViewById<TextClock>(R.id.pulse_minute)
            val second = root.findViewById<TextClock>(R.id.pulse_second)
            fun edge(clock: TextClock, part: PulseViews.Part, top: Boolean): Float {
                val ink = PulseViews.digitEnvelope(clock.paint, part)
                return clock.top + clock.translationY + clock.baseline + if (top) ink.top else ink.bottom
            }
            val top = edge(hour, PulseViews.Part.HOUR, true)
            val bottom = edge(hour, PulseViews.Part.HOUR, false)
            assertEquals(top, edge(minute, PulseViews.Part.MINUTE, true), 1.5f)
            assertEquals(bottom, second.bottom.toFloat(), 1.5f)
            assertTrue(edge(minute, PulseViews.Part.MINUTE, false) < second.top)
            assertTrue(abs(top - (face.height - bottom)) <= 2f)
            assertTrue(hour.right < minute.left)
            assertTrue(hour.textSize > minute.textSize && minute.textSize > second.textSize)
            for (part in PulseViews.Part.entries) {
                val clock = root.findViewById<TextClock>(part.id)
                for (value in 0..part.limit) {
                    val pair = value.toString().padStart(2, '0')
                    assertTrue("$pair in ${part.name} at ${w}x$h", clock.paint.measureText(pair) <= clock.width)
                }
                assertTrue("${part.name} line fits", clock.paint.descent() - clock.paint.ascent() <= clock.height)
            }
        }
    }

    @Test fun liveClocksKeepLeadingZerosAndLauncherSeconds() {
        for (layout in listOf(R.layout.widget_pulse, R.layout.widget_pulse_bundled)) {
            val root = inflate(RemoteViews(context.packageName, layout), 120, 66)
            natural(root)
            for ((id, twelve, full) in listOf(Triple(R.id.pulse_hour, "hh", "HH"),
                    Triple(R.id.pulse_minute, "mm", "mm"), Triple(R.id.pulse_second, "ss", "ss"))) {
                val clock = root.findViewById<TextClock>(id)
                assertEquals(twelve, clock.format12Hour.toString())
                assertEquals(full, clock.format24Hour.toString())
            }
            assertNotNull(root.findViewById<TextClock>(R.id.pulse_second).background)
        }
        assertEquals(700, PulseViews.WEIGHT)
    }

    @Test fun previewUsesNaturalBundledFontAndThreeCompletePairs() {
        val root = inflate(PulseViews.preview(context, 120f, 80f), 120, 80)
        checkRectangle(root, 120, 80)
        natural(root)
        for (part in PulseViews.Part.entries) {
            assertEquals(part.sample, root.findViewById<TextView>(part.id).text.toString())
        }
        val ink = root.findViewById<ImageView>(R.id.pulse_preview_ink)
        assertNotNull(ink.drawable)
        assertEquals(View.VISIBLE, ink.visibility)
        assertEquals(ImageView.ScaleType.FIT_CENTER, ink.scaleType)
    }

    @Test fun landscapeContentHasEqualOpticalInsetsWithoutLargerType() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        for ((w, h) in listOf(120 to 80, 140 to 96, 172 to 115, 232 to 160)) {
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            val before = PulseViews.previousGeometry(context, face, font)
            val after = PulseViews.geometry(context, face, font)
            val hour = after.fields.getValue(PulseViews.Part.HOUR)
            val second = after.fields.getValue(PulseViews.Part.SECOND)
            val paint = android.graphics.Paint().apply {
                typeface = font
                textSize = hour.sizePx
                fontFeatureSettings = "tnum"
            }
            val left = hour.x + PulseViews.leftInkInset(paint, PulseViews.Part.HOUR, hour.width)
            val right = w - second.x - second.width
            val top = after.inkTop
            val bottom = h - after.inkBottom
            assertEquals("$w x $h horizontal insets", left, right.toFloat(), 2f)
            assertEquals("$w x $h top inset", left, top.toFloat(), 3f)
            assertEquals("$w x $h bottom inset", right.toFloat(), bottom.toFloat(), 3f)
            assertEquals(w, after.width)
            assertEquals(h, after.height)
            for (part in PulseViews.Part.entries)
                assertTrue(after.fields.getValue(part).sizePx <= before.fields.getValue(part).sizePx + .001f)
        }
    }

    @Test fun badSizesFallBackToRectangle() {
        assertEquals(PulseViews.Face(140f, 100f), PulseViews.face(Float.NaN, 0f))
    }
}
