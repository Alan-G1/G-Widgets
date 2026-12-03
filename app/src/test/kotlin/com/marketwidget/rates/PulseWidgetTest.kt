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
            checkRectangle(root, face.width.roundToInt(), face.height.roundToInt())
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
            val column = root.findViewById<View>(R.id.pulse_right_column)
            assertTrue(hour.right < column.left)
            assertTrue(hour.textSize > minute.textSize && minute.textSize > second.textSize)
            for (part in PulseViews.Part.entries) {
                val clock = root.findViewById<TextClock>(part.id)
                for (value in 0..part.limit) {
                    val pair = value.toString().padStart(2, '0')
                    val maxWidth = PulseViews.geometry(context, face, hour.typeface).fields.getValue(part).width
                    assertTrue("$pair in ${part.name} at ${w}x$h", clock.paint.measureText(pair) <= maxWidth)
                }
                assertTrue("${part.name} line fits", clock.paint.descent() - clock.paint.ascent() <= clock.height)
            }
        }
    }

    @Test fun proportionalFiguresMakeElevenNarrowerWithoutChangingFontSizeOrSlots() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            fontFeatureSettings = "pnum"
            textSize = 100f
        }
        assertTrue("Google Sans 11 must use less width than 88",
            paint.measureText("11") < paint.measureText("88"))
        for ((w,h) in listOf(120 to 80, 140 to 96, 140 to 140, 172 to 115, 224 to 100)) {
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            val approved = PulseViews.alpha09Geometry(context, face, font)
            val actual = PulseViews.geometry(context, face, font)
            for (part in PulseViews.Part.entries)
                assertTrue("$part must retain at least 85% of alpha09 at ${w}x$h",
                    actual.fields.getValue(part).sizePx >= approved.fields.getValue(part).sizePx * .85f)
            for (views in listOf(PulseViews.live(context, w.toFloat(), h.toFloat()),
                PulseViews.preview(context, w.toFloat(), h.toFloat()))) {
                val root = inflate(views, w, h)
                checkRectangle(root, w, h)
                natural(root)
                for (part in PulseViews.Part.entries) {
                    val label = root.findViewById<TextView>(part.id)
                    assertEquals("pnum", label.fontFeatureSettings)
                    val width = label.width
                    val textSize = label.textSize
                    for (value in 0..part.limit) {
                        val pair = value.toString().padStart(2, '0')
                        val maxWidth = PulseViews.geometry(context, face,
                            root.findViewById<TextView>(R.id.pulse_hour).typeface).fields.getValue(part).width
                        assertTrue("$pair in ${part.name} at ${w}x$h",
                            label.paint.measureText(pair) <= maxWidth)
                        assertEquals(textSize, label.textSize, .001f)
                        assertEquals(width, label.width)
                    }
                }
            }
        }
    }

    @Test fun hourWrapsAndWholeRowKeepsInsetsForEveryHourAndWideMinute() {
        for ((w,h) in listOf(100 to 48, 120 to 80, 140 to 96, 140 to 140, 120 to 172, 224 to 100)) {
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            val face = root.findViewById<View>(android.R.id.background)
            val row = root.findViewById<View>(R.id.pulse_content)
            val column = root.findViewById<View>(R.id.pulse_right_column)
            val hour = root.findViewById<TextClock>(R.id.pulse_hour)
            val minute = root.findViewById<TextClock>(R.id.pulse_minute)
            val second = root.findViewById<TextClock>(R.id.pulse_second)
            val inset = PulseViews.horizontalInset(face.width, face.height)
            val gap = PulseViews.columnGap(face.width, face.height)
            val size = hour.textSize
            minute.text = "58"
            second.text = "59"
            val widths = mutableMapOf<String, Int>()
            for (n in 0..23) {
                val pair = n.toString().padStart(2, '0')
                hour.text = pair
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                widths[pair] = hour.width
                assertTrue("$pair left inset at ${w}x$h", row.left >= inset - 1)
                assertTrue("$pair right inset at ${w}x$h", face.width - row.right >= inset - 1)
                assertTrue(abs(row.left - (face.width - row.right)) <= 1)
                assertEquals(gap, column.left - hour.right)
                assertEquals(column.width, minute.width)
                assertEquals(column.width, second.width)
                assertEquals(size, hour.textSize, .001f)
                assertTrue(hour.paint.measureText(pair) <= hour.width + 1f)
                val ink = Rect()
                hour.paint.getTextBounds(pair, 0, pair.length, ink)
                val actualGap = column.left - (hour.left +
                    (hour.width - hour.paint.measureText(pair)) / 2f + ink.right)
                assertTrue("Visible gap $actualGap for $pair", actualGap in 0f..(gap + size * .20f + 2))
            }
            assertTrue("11 must take less space than 20", widths.getValue("11") < widths.getValue("20"))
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
            val bg = root.findViewById<TextClock>(R.id.pulse_second).background as android.graphics.drawable.GradientDrawable
            assertEquals(context.resources.getDimension(android.R.dimen.system_app_widget_inner_radius),
                bg.cornerRadius, .01f)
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

    @Test fun largerNaturalContentFollowsAlpha19ReferenceWithoutChangingBackground() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        for ((w, h) in listOf(120 to 80, 140 to 96, 172 to 115, 232 to 160, 100 to 48, 120 to 172)) {
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            val before = PulseViews.alpha19Geometry(context, face, font)
            val after = PulseViews.alpha02Geometry(context, face, font)
            val factor = after.fields.getValue(PulseViews.Part.HOUR).sizePx /
                before.fields.getValue(PulseViews.Part.HOUR).sizePx
            assertTrue(factor >= 1f && factor <= PulseViews.CONTENT_GROWTH + .001f)
            // Normal landscape hosts must receive the requested increase, not
            // merely preserve the small alpha19 composition.
            if (w >= 120 && h in (w * .65f).toInt()..(w * .72f).toInt())
                assertEquals("$w x $h growth", 1.45f, factor, .015f)
            for (part in PulseViews.Part.entries) {
                val a = after.fields.getValue(part)
                val b = before.fields.getValue(part)
                assertEquals(b.sizePx * factor, a.sizePx, .01f)
                assertTrue(a.x >= 0 && a.x + a.width <= w)
            }
            assertEquals(face.width.roundToInt(), after.width)
            assertEquals(face.height.roundToInt(), after.height)
            assertTrue(after.inkTop >= 0 && after.inkBottom <= after.height)
        }
    }

    @Test fun wideFacesReduceNaturalTypeTogetherAndKeepCompactGeometry() {
        val font = Typeface.create(context.resources.getFont(R.font.google_sans), 700, false)
        val compact = PulseViews.Face(145f, 100f)
        val compactReference = PulseViews.alpha09Geometry(context, compact, font)
        val compactActual = PulseViews.geometry(context, compact, font)
        for (part in PulseViews.Part.entries)
            assertTrue(compactActual.fields.getValue(part).sizePx >=
                compactReference.fields.getValue(part).sizePx * .85f)
        assertEquals(1f, PulseViews.wideScale(PulseViews.Face(150f, 100f)), .001f)
        assertEquals(.925f, PulseViews.wideScale(PulseViews.Face(185f, 100f)), .001f)
        assertEquals(.85f, PulseViews.wideScale(PulseViews.Face(224f, 100f)), .001f)
        for ((w,h) in listOf(185 to 100, 224 to 100, 300 to 100)) {
            val face = PulseViews.Face(w.toFloat(), h.toFloat())
            val before = PulseViews.alpha02Geometry(context, face, font)
            val after = PulseViews.geometry(context, face, font)
            val factor = PulseViews.wideScale(face)
            assertEquals(before.width, after.width)
            assertEquals(before.height, after.height)
            assertTrue(after.inkBottom - after.inkTop < before.inkBottom - before.inkTop)
            assertTrue(abs(after.inkTop - (h - after.inkBottom)) <= 1)
            assertEquals(after.inkBottom, after.fields.getValue(PulseViews.Part.SECOND).let { it.y + it.height })
            for (part in PulseViews.Part.entries) {
                val field = after.fields.getValue(part)
                assertTrue(field.sizePx <= before.fields.getValue(part).sizePx * factor + .01f)
                assertTrue(field.sizePx >= before.fields.getValue(part).sizePx * factor * .85f)
                assertTrue(field.x >= 0 && field.x + field.width <= w)
            }
            val live = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            checkRectangle(live, w, h)
            natural(live)
            val preview = inflate(PulseViews.preview(context, w.toFloat(), h.toFloat()), w, h)
            checkRectangle(preview, w, h)
            natural(preview)
        }
    }

    @Test fun bothPlusStylesRenderTheSameCenteredSquareInTwoRowHosts() {
        // Host dimensions are in dp, not launcher cells. Include the
        // proportions reported by the owner (approximately 250x357 px).
        for ((w,h) in listOf(120 to 172, 140 to 140, 150 to 200, 156 to 150, 100 to 106)) {
            val side = minOf(w,h)
            assertEquals(PulseViews.Face(side.toFloat(), side.toFloat()),
                PulseViews.face(w.toFloat(), h.toFloat()))
            val candidates = listOf(
                PulseViews.live(context, w.toFloat(), h.toFloat()),
                PulseViews.preview(context, w.toFloat(), h.toFloat()),
                WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), "-17°", R.drawable.weather_sun),
                WeatherPulseViews.preview(context, w.toFloat(), h.toFloat()))
            for (views in candidates) {
                val root = inflate(views, w, h)
                checkRectangle(root, side, side)
                natural(root)
            }
        }
        // Horizontal 2x1 and wider allocations still fill the host.
        for ((w,h) in listOf(140 to 96, 224 to 100, 100 to 48)) {
            for (views in listOf(PulseViews.live(context, w.toFloat(), h.toFloat()),
                WeatherPulseViews.views(context, w.toFloat(), h.toFloat(), "-17°", R.drawable.weather_sun))) {
                val root = inflate(views, w, h)
                checkRectangle(root, w, h)
                natural(root)
            }
        }
    }

    @Test fun badSizesFallBackToRectangle() {
        assertEquals(PulseViews.Face(140f, 100f), PulseViews.face(Float.NaN, 0f))
    }
}
