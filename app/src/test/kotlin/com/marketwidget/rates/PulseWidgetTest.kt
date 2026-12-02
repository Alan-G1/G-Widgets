package com.marketwidget.rates

import android.view.View
import android.graphics.Rect
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextClock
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
        assertTrue(face.width > face.height)
        assertTrue(abs(face.left * 2 + width - root.width) <= 1)
        assertTrue(abs(face.top * 2 + height - root.height) <= 1)
    }

    @Test fun liveFaceFitsEveryTwoDigitValueInShortAndOldHosts() {
        for ((w, h) in listOf(100 to 48, 120 to 60, 120 to 80, 120 to 172, 172 to 80, 232 to 333)) {
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            val height = minOf(h.toFloat(), w * 160f / 240f).roundToInt()
            checkRectangle(root, w, height)
            for (part in PulseViews.Part.entries) {
                val clock = root.findViewById<TextClock>(part.id)
                val limit = if (part == PulseViews.Part.HOUR) 23 else 59
                for (value in 0..limit) {
                    val pair = value.toString().padStart(2, '0')
                    assertTrue("$pair in ${part.name} at ${w}x$h", clock.paint.measureText(pair) <= clock.width)
                }
                assertTrue("${part.name} at ${w}x$h: line=${clock.paint.descent() - clock.paint.ascent()}, height=${clock.height}",
                    clock.paint.descent() - clock.paint.ascent() <= clock.height)
                assertTrue(clock.left >= 0 && clock.right <= w)
                assertTrue(clock.top >= 0 && clock.bottom <= height)
                if (part != PulseViews.Part.SECOND) {
                    val ink = PulseViews.digitEnvelope(clock, part)
                    val targetTop = height * PulseViews.INK_TOP / PulseViews.HEIGHT.toFloat()
                    val targetBottom = height * (if (part == PulseViews.Part.HOUR)
                        PulseViews.INK_BOTTOM else PulseViews.MINUTE_INK_BOTTOM) / PulseViews.HEIGHT.toFloat()
                    fun edge(y: Int) = clock.top + clock.translationY +
                        (clock.baseline + y - clock.pivotY) * clock.scaleY + clock.pivotY
                    assertEquals("${part.name} ink top ${w}x$h", targetTop, edge(ink.top), 2f)
                    assertEquals("${part.name} ink bottom ${w}x$h", targetBottom, edge(ink.bottom), 2f)
                    for (value in 0..limit) {
                        val pair = value.toString().padStart(2, '0')
                        val bounds = Rect()
                        clock.paint.getTextBounds(pair, 0, pair.length, bounds)
                        val tolerance = maxOf(3f, (targetBottom - targetTop) * .10f)
                        assertTrue("$pair: top ink", abs(edge(bounds.top) - targetTop) <= tolerance)
                        assertTrue("$pair: bottom ink", abs(edge(bounds.bottom) - targetBottom) <= tolerance)
                    }
                } else {
                    assertEquals(height * PulseViews.INK_BOTTOM / PulseViews.HEIGHT.toFloat(),
                        clock.bottom.toFloat(), 2f)
                }
            }
        }
    }

    @Test fun liveClocksKeepLeadingZerosAndLauncherSeconds() {
        for (layout in listOf(R.layout.widget_pulse, R.layout.widget_pulse_bundled)) {
            val root = inflate(RemoteViews(context.packageName, layout), 120, 80)
            checkRectangle(root, 120, 80)
            for ((id, twelve, full) in listOf(Triple(R.id.pulse_hour, "hh", "HH"),
                    Triple(R.id.pulse_minute, "mm", "mm"), Triple(R.id.pulse_second, "ss", "ss"))) {
                val clock = root.findViewById<TextClock>(id)
                assertEquals(twelve, clock.format12Hour.toString())
                assertEquals(full, clock.format24Hour.toString())
            }
            assertNotNull(root.findViewById<TextClock>(R.id.pulse_second).background)
            for (part in PulseViews.Part.entries) {
                val clock = root.findViewById<TextClock>(part.id)
                assertTrue("${part.name}: initial layout line fits",
                    clock.paint.descent() - clock.paint.ascent() <= clock.height)
            }
        }
    }

    @Test fun previewHasThreeCompletePairsAtTheLivePositions() {
        val root = inflate(PulseViews.preview(context), 120, 80)
        checkRectangle(root, 120, 80)
        for ((part, text) in PulseViews.Part.entries.zip(listOf("03", "40", "27"))) {
            val pair = root.findViewById<ImageView>(part.id)
            assertNotNull(pair.drawable)
            assertEquals(text, pair.contentDescription)
            assertEquals(part.width / 2, pair.width)
            assertEquals(part.height / 2, pair.height)
            assertEquals(part.x / 2, pair.left)
            assertEquals(part.y / 2, pair.top)
        }
    }

    @Test fun badSizesFallBackToRectangle() {
        assertEquals(PulseViews.Face(120f, 80f), PulseViews.face(Float.NaN, 0f))
    }
}
