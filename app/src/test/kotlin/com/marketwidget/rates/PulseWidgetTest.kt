package com.marketwidget.rates

import android.graphics.drawable.GradientDrawable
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

    @Test fun minuteTileIsSquareAndFitsNaturalDigitsWithPadding() {
        for ((w, h) in listOf(72 to 48, 120 to 80, 140 to 96, 120 to 172, 224 to 96)) {
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            checkRectangle(root, face.width.roundToInt(), face.height.roundToInt())
            natural(root)
            val hour = root.findViewById<TextClock>(R.id.pulse_hour)
            val minute = root.findViewById<TextClock>(R.id.pulse_minute)
            val pill = root.findViewById<View>(R.id.pulse_minute_pill)
            val row = root.findViewById<View>(R.id.pulse_content)
            val column = root.findViewById<View>(R.id.pulse_right_column)
            val ink = PulseViews.digitEnvelope(hour.paint, PulseViews.Part.HOUR)
            assertEquals(pill.width, pill.height)
            val shape = pill.background as GradientDrawable
            assertEquals(GradientDrawable.RECTANGLE, shape.shape)
            assertEquals(8f, shape.cornerRadius, .01f)
            assertTrue(shape.cornerRadius < pill.height / 2f)
            val tileCenter = (pill.top + pill.bottom) / 2f
            assertEquals(tileCenter, hour.baseline + hour.translationY + ink.exactCenterY(), 1f)
            val minuteInk = PulseViews.digitEnvelope(minute.paint, PulseViews.Part.MINUTE)
            val minuteCenter = minute.baseline + minute.translationY + minuteInk.exactCenterY()
            assertEquals(tileCenter, minuteCenter, 1f)
            assertTrue(minuteInk.height() <= pill.height * .75f + 2f)
            assertTrue(minute.textSize < hour.textSize)
            assertEquals("pnum", hour.fontFeatureSettings)
            assertEquals("pnum", minute.fontFeatureSettings)
            val inset = PulseViews.horizontalInset(face.width.roundToInt(), face.height.roundToInt())
            val gap = PulseViews.columnGap(face.width.roundToInt(), face.height.roundToInt())
            for (value in 0..23) {
                hour.text = value.toString().padStart(2, '0')
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
                val left = row.left + hour.left
                val right = row.left + column.right
                assertTrue(left >= inset - 1)
                assertTrue(face.width - right >= inset - 1)
                assertTrue(abs(left - (face.width - right)) <= 1)
                assertEquals(gap, column.left - hour.right)
            }
            for (value in 0..59) {
                assertTrue(minute.paint.measureText(value.toString().padStart(2, '0')) <= pill.width * .85f + 1f)
            }
        }
    }

    @Test fun plusTwoCentersDigitPairAndExtendsMinuteBand() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 120 to 172, 224 to 96)) {
            val root = inflate(PulseViews.live(context, w.toFloat(), h.toFloat(), equalDigits = true), w, h)
            val hour = root.findViewById<TextClock>(R.id.pulse_hour)
            val minute = root.findViewById<TextClock>(R.id.pulse_minute)
            val tile = root.findViewById<View>(R.id.pulse_minute_pill)
            val face = PulseViews.face(w.toFloat(), h.toFloat())
            assertEquals(PulseViews.bandHeight(face.width, face.height).roundToInt(), tile.height)
            val column = root.findViewById<View>(R.id.pulse_right_column)
            val row = root.findViewById<View>(R.id.pulse_content)
            assertEquals(face.width.roundToInt(), row.left + column.left + tile.right)
            val classic = inflate(PulseViews.live(context, w.toFloat(), h.toFloat()), w, h)
            val classicHour = classic.findViewById<TextClock>(R.id.pulse_hour)
            assertEquals(classicHour.width, hour.width)
            assertTrue(hour.textSize <= classicHour.textSize + .01f)
            val classicMinute = classic.findViewById<TextClock>(R.id.pulse_minute)
            val classicColumn = classic.findViewById<View>(R.id.pulse_right_column)
            val classicDistance = classicColumn.left + classicMinute.left + classicMinute.width / 2f -
                (classicHour.left + classicHour.width / 2f)
            val distance = column.left + minute.left + minute.translationX + minute.width / 2f -
                (hour.left + hour.width / 2f)
            assertEquals(classicDistance, distance, .01f)
            assertCenteredDigitEnvelope(root, face.width)
            assertEquals(hour.textSize, minute.textSize, .01f)
            for (value in 0..59) {
                assertTrue(minute.paint.measureText(value.toString().padStart(2, '0')) <= minute.width)
            }
            assertEquals(hour.baseline + hour.translationY, minute.baseline + minute.translationY, 1f)
        }
    }

    private fun assertCenteredDigitEnvelope(root: View, width: Float) {
        val row = root.findViewById<View>(R.id.pulse_content)
        val column = root.findViewById<View>(R.id.pulse_right_column)
        val hour = root.findViewById<TextView>(R.id.pulse_hour)
        val minute = root.findViewById<TextView>(R.id.pulse_minute)
        val hourCenter = row.left + hour.left + hour.width / 2f
        val minuteCenter = row.left + column.left + minute.left + minute.translationX + minute.width / 2f
        fun extent(label: TextView, limit: Int, left: Boolean): Float {
            val bounds = android.graphics.Rect()
            return (0..limit).maxOf { value ->
                val pair = value.toString().padStart(2, '0')
                label.paint.getTextBounds(pair, 0, pair.length, bounds)
                val half = label.paint.measureText(pair) / 2f
                if (left) half - bounds.left else bounds.right - half
            }
        }
        val leftMargin = hourCenter - extent(hour, 23, true)
        val rightMargin = width - minuteCenter - extent(minute, 59, false)
        // Allow glyph raster rounding and differences between the system and
        // bundled font used to compute the conservative layout envelope.
        assertEquals(leftMargin, rightMargin, 3f)
    }

    @Test fun pickerCentersDigitPairAndPreservesSeparation() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 120 to 172, 224 to 96)) {
            fun centers(edge: Boolean): List<Float> {
                val root = inflate(PulseViews.preview(context, w.toFloat(), h.toFloat(), equalDigits = edge), w, h)
                val row = root.findViewById<View>(R.id.pulse_content)
                val column = root.findViewById<View>(R.id.pulse_right_column)
                val hour = root.findViewById<View>(R.id.pulse_hour)
                val minute = root.findViewById<View>(R.id.pulse_minute)
                if (edge) assertCenteredDigitEnvelope(root, PulseViews.face(w.toFloat(), h.toFloat()).width)
                return listOf(row.left + hour.left + hour.width / 2f,
                    row.left + column.left + minute.left + minute.translationX + minute.width / 2f)
            }
            val one = centers(false)
            val two = centers(true)
            assertEquals(one[1] - one[0], two[1] - two[0], .01f)
        }
    }

    private fun assertEdgeCorners(pill: View) {
        val shape = pill.background as GradientDrawable
        val radius = context.resources.getDimension(android.R.dimen.system_app_widget_inner_radius)
        assertTrue(radius > 0f)
        assertEquals(GradientDrawable.RECTANGLE, shape.shape)
        assertArrayEquals(floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius),
            shape.cornerRadii, .01f)
        assertEquals(GradientDrawable.Orientation.LEFT_RIGHT, shape.orientation)
    }

    @Test fun plusTwoUsesCircularSystemInnerCornersAtEveryAspectRatio() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 224 to 96, 300 to 96, 120 to 172, 224 to 150)) {
            for (views in listOf(
                PulseViews.live(context, w.toFloat(), h.toFloat(), equalDigits = true),
                PulseViews.preview(context, w.toFloat(), h.toFloat(), equalDigits = true))) {
                val root = inflate(views, w, h)
                assertEdgeCorners(root.findViewById<View>(R.id.pulse_minute_pill))
            }
        }
    }

    @Test fun reapplyingPlusOneRestoresOriginalClockGeometry() {
        for ((w, h) in listOf(72 to 48, 140 to 96, 120 to 172, 224 to 96)) {
            val one = PulseViews.live(context, w.toFloat(), h.toFloat())
            val two = PulseViews.live(context, w.toFloat(), h.toFloat(), equalDigits = true)
            val root = inflate(one, w, h)
            fun snapshot(): List<Float> = listOf(R.id.pulse_hour, R.id.pulse_minute,
                R.id.pulse_right_column, R.id.pulse_minute_pill).flatMap { id ->
                val view = root.findViewById<View>(id)
                listOf(view.left.toFloat(), view.top.toFloat(), view.width.toFloat(), view.height.toFloat(),
                    (view as? TextView)?.textSize ?: 0f, view.translationX, view.translationY)
            }
            fun layout() {
                root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
                root.layout(0, 0, w, h)
            }
            val before = snapshot()
            repeat(2) {
                two.reapply(context, root)
                layout()
                assertEdgeCorners(root.findViewById<View>(R.id.pulse_minute_pill))
                one.reapply(context, root)
                layout()
                assertEquals(before, snapshot())
                assertEquals(8f, (root.findViewById<View>(R.id.pulse_minute_pill).background as GradientDrawable).cornerRadius, .01f)
            }
        }
    }

    @Test fun addingWidthKeepsClockTypeAtTheSameSize() {
        val compact = inflate(PulseViews.live(context, 145f, 96f), 145, 96)
        val wide = inflate(PulseViews.live(context, 224f, 96f), 224, 96)
        for (part in PulseViews.Part.entries) {
            assertEquals(compact.findViewById<TextClock>(part.id).textSize,
                wide.findViewById<TextClock>(part.id).textSize, .01f)
        }
    }

    @Test fun bothLiveLayoutsUseNativeHoursAndMinutes() {
        for (layout in listOf(R.layout.widget_pulse, R.layout.widget_pulse_bundled)) {
            val root = inflate(RemoteViews(context.packageName, layout), 120, 66)
            val hour = root.findViewById<TextClock>(R.id.pulse_hour)
            val minute = root.findViewById<TextClock>(R.id.pulse_minute)
            assertEquals("hh", hour.format12Hour.toString())
            assertEquals("HH", hour.format24Hour.toString())
            assertEquals("mm", minute.format12Hour.toString())
            assertEquals("mm", minute.format24Hour.toString())
            assertEquals(2, root.findViewById<FrameLayout>(R.id.pulse_right_column).childCount)
        }
    }

    @Test fun previewUsesNaturalBundledFontAndTheMinuteTile() {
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
        assertNotNull(root.findViewById<View>(R.id.pulse_minute_pill).background)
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
