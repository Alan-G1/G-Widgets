package com.marketwidget.rates

import android.view.View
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

    private fun checkSquare(root: View, expected: Int) {
        val face = root.findViewById<View>(android.R.id.background)
        assertNull(root.background)
        assertNotNull(face.background)
        assertEquals(expected, face.width)
        assertEquals(expected, face.height)
        assertTrue(abs(face.left * 2 + expected - root.width) <= 1)
        assertTrue(abs(face.top * 2 + expected - root.height) <= 1)
    }

    @Test fun liveFaceFitsEveryTwoDigitValueInSquareAndRectangularHosts() {
        for ((w, h) in listOf(100 to 100, 120 to 172, 172 to 120, 232 to 333)) {
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            checkSquare(root, minOf(w, h))
            for (part in PulseViews.Part.entries) {
                val clock = root.findViewById<TextClock>(part.id)
                val limit = if (part == PulseViews.Part.HOUR) 23 else 59
                for (value in 0..limit) {
                    val pair = value.toString().padStart(2, '0')
                    assertTrue("$pair in ${part.name} at ${w}x$h", clock.paint.measureText(pair) <= clock.width)
                }
                assertTrue(clock.paint.descent() - clock.paint.ascent() <= clock.height)
            }
        }
    }

    @Test fun liveClocksKeepLeadingZerosAndLauncherSeconds() {
        for (layout in listOf(R.layout.widget_pulse, R.layout.widget_pulse_bundled)) {
            val root = inflate(RemoteViews(context.packageName, layout), 120, 172)
            checkSquare(root, 120)
            for ((id, twelve, full) in listOf(Triple(R.id.pulse_hour, "hh", "HH"),
                    Triple(R.id.pulse_minute, "mm", "mm"), Triple(R.id.pulse_second, "ss", "ss"))) {
                val clock = root.findViewById<TextClock>(id)
                assertEquals(twelve, clock.format12Hour.toString())
                assertEquals(full, clock.format24Hour.toString())
            }
        }
    }

    @Test fun previewHasThreeCompletePairsAtTheLivePositions() {
        val root = inflate(PulseViews.preview(context), 120, 172)
        checkSquare(root, 120)
        for ((part, text) in PulseViews.Part.entries.zip(listOf("03", "40", "27"))) {
            val pair = root.findViewById<ImageView>(part.id)
            assertNotNull(pair.drawable)
            assertEquals(text, pair.contentDescription)
            assertEquals((part.width / 2f).roundToInt(), pair.width)
            assertEquals((part.x / 2f).roundToInt(), pair.left)
        }
    }
}
