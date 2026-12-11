package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Native launcher time updates, using the same geometry for live clocks and previews. */
internal object PulseViews {
    const val WEIGHT = 700

    enum class Part(val id: Int, val limit: Int, val sample: String) {
        HOUR(R.id.pulse_hour, 23, "21"),
        MINUTE(R.id.pulse_minute, 59, "19")
    }

    data class Face(val width: Float, val height: Float)
    private data class Geometry(val width: Int, val height: Int, val hourSize: Float,
        val minuteSize: Float, val tileSide: Int, val gap: Int,
        val hourWidth: Int, val rowLeft: Int, val bandWidth: Int, val minuteExtra: Int = 0,
        val minuteLabelExtra: Int = 0)

    fun face(width: Float, height: Float): Face {
        if (!width.isFinite() || !height.isFinite() || width < 24f || height < 16f)
            return Face(140f, 100f)
        // A two-by-two grid allocation need not be physically square. Use a
        // centered square face for near-square/portrait allocations including
        // the observed ~0.70 width/height two-row host. Do not squash content.
        // Cell spans are not exposed by AppWidgetManager; this is a shared
        // aspect-ratio policy, not a claim about the exact number of cells.
        val aspect = width / height
        if (aspect in .65f..1.20f) {
            val side = minOf(width, height)
            return Face(side, side)
        }
        // Preserve the approved horizontal 2x1 and genuinely tall formats.
        return Face(width, height)
    }

    private fun bold(font: Typeface) = Typeface.create(font, WEIGHT, false)

    private fun paint(font: Typeface, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textSize = size
        fontFeatureSettings = "pnum"
    }

    private fun pairs(part: Part) = (0..part.limit).map { it.toString().padStart(2, '0') }

    internal fun digitEnvelope(paint: Paint, part: Part): Rect {
        val result = Rect()
        val bounds = Rect()
        for (pair in pairs(part)) {
            paint.getTextBounds(pair, 0, pair.length, bounds)
            result.union(bounds)
        }
        return result
    }

    internal fun horizontalInset(width: Int, height: Int): Int =
        (minOf(width, height) * .065f).roundToInt().coerceAtLeast(2)

    internal fun columnGap(width: Int, height: Int): Int =
        (minOf(width, height) * .035f).roundToInt().coerceAtLeast(2)

    private fun geometry(context: Context, face: Face, font: Typeface, equalDigits: Boolean): Geometry {
        val density = context.resources.displayMetrics.density
        val width = (face.width * density).roundToInt()
        val height = (face.height * density).roundToInt()
        val gap = columnGap(width, height)
        val room = (width - 2 * horizontalInset(width, height) - gap).coerceAtLeast(2)
        val tileSide = minOf(height * .37f, room * .44f).roundToInt().coerceAtLeast(1)
        val tileInset = (tileSide * .075f).roundToInt().coerceAtLeast(1)
        val bundled = bold(context.resources.getFont(R.font.google_sans))
        val fonts = listOf(font, bundled)
        fun advanceRatio(part: Part): Float = fonts.maxOf { family ->
            val p = paint(family, 100f)
            pairs(part).maxOf { p.measureText(it) }
        } / 100f
        fun inkRatio(part: Part): Float = fonts.maxOf { family ->
            digitEnvelope(paint(family, 100f), part).height().coerceAtLeast(1)
        } / 100f

        val hourRoom = (room - tileSide - 2).coerceAtLeast(1)
        val hourSize = minOf(height * .34f / inkRatio(Part.HOUR), hourRoom / advanceRatio(Part.HOUR))
        val minuteRoom = (tileSide - 2 * tileInset - 1).coerceAtLeast(1)
        val minuteAdvance = advanceRatio(Part.MINUTE)
        // Both styles use the same centered Plus I footprint. Reserve the widest
        // hour pair so proportional digits cannot move the columns on a clock tick.
        val hourWidth = (ceil(hourSize * advanceRatio(Part.HOUR)).toInt() + 1)
            .coerceIn(1, (room - tileSide).coerceAtLeast(1))
        val rowLeft = ((width - hourWidth - gap - tileSide) / 2).coerceAtLeast(0)
        val bandWidth = (width - rowLeft - hourWidth - gap).coerceAtLeast(1)
        if (equalDigits) {
            // Preserve the approved separation and size the two labels with
            // one shared font size; never fit minutes independently to
            // the old, smaller Plus I tile.
            fun inkExtent(part: Part, left: Boolean): Float = fonts.maxOf { family ->
                val p = paint(family, 100f)
                pairs(part).maxOf { pair ->
                    val bounds = Rect()
                    p.getTextBounds(pair, 0, pair.length, bounds)
                    val half = p.measureText(pair) / 2f
                    if (left) half - bounds.left else bounds.right - half
                }
            } / 100f
            val hourRight = inkExtent(Part.HOUR, false).coerceAtLeast(.01f)
            val minuteLeft = inkExtent(Part.MINUTE, true).coerceAtLeast(.01f)
            val minuteRight = inkExtent(Part.MINUTE, false).coerceAtLeast(.01f)
            val centerDistance = (hourWidth + tileSide) / 2f + gap
            val rightRoom = bandWidth - tileSide / 2f
            // Normally retain the hour size. Only a genuinely insufficient
            // space between the actual glyphs can reduce BOTH sizes together.
            val common = minOf(hourSize,
                (centerDistance - 2f * density).coerceAtLeast(1f) / (hourRight + minuteLeft),
                (rightRoom - density).coerceAtLeast(1f) / minuteRight)
            val labelExtra = ceil((common * minuteAdvance + 2f * density - tileSide) / 2f).toInt().coerceAtLeast(0)
            // The gradient can extend into unused hour-label padding, but
            // never into the visible hour digits.
            val inkExtra = ceil(common * minuteLeft + density - tileSide / 2f).toInt().coerceAtLeast(0)
            val extra = maxOf(minOf(labelExtra, (gap - 1).coerceAtLeast(0)), inkExtra)
            // Center the complete visible digit envelope, not the original
            // Plus I tile footprint. Move both labels together without changing
            // their font size, separation or vertical position.
            val hourLeft = inkExtent(Part.HOUR, true).coerceAtLeast(.01f)
            val hourCenter = rowLeft + hourWidth / 2f
            val minuteCenter = rowLeft + hourWidth + gap + tileSide / 2f
            val inkLeft = hourCenter - common * hourLeft
            val inkRight = minuteCenter + common * minuteRight
            val correction = ((width - inkLeft - inkRight) / 2f).roundToInt()
            val centeredLeft = (rowLeft + correction).coerceAtLeast(0)
            val centeredBand = width - centeredLeft - hourWidth - gap
            return Geometry(width, height, common, common, tileSide, gap, hourWidth,
                centeredLeft, centeredBand, extra, labelExtra)
        }
        val baseMinuteSize = minOf(tileSide * .75f / inkRatio(Part.MINUTE), minuteRoom / minuteAdvance)
        // Increase the minute digits by 1dp while retaining at least 1dp of side padding.
        val minuteSize = minOf(baseMinuteSize + density,
            (tileSide - 2f * density).coerceAtLeast(1f) / minuteAdvance)
        return Geometry(width, height, hourSize, minuteSize, tileSide, gap, hourWidth, rowLeft, bandWidth)
    }

    fun bandHeight(width: Float, height: Float) = minOf(height * .5f, width * .6f)

    private fun applyGeometry(views: RemoteViews, g: Geometry, edge: Boolean) = views.apply {
        val px = TypedValue.COMPLEX_UNIT_PX
        setViewLayoutWidth(android.R.id.background, g.width.toFloat(), px)
        setViewLayoutHeight(android.R.id.background, g.height.toFloat(), px)
        // RemoteViews may be reapplied to the existing launcher hierarchy.
        // Set every style-dependent property in BOTH directions.
        val extra = if (edge) g.minuteExtra else 0
        val columnWidth = if (edge) g.bandWidth + extra else g.tileSide
        setViewLayoutWidth(R.id.pulse_content, g.width.toFloat(), px)
        setViewPadding(R.id.pulse_content, g.rowLeft, 0, 0, 0)
        setViewLayoutWidth(Part.HOUR.id, g.hourWidth.toFloat(), px)
        setViewLayoutWidth(R.id.pulse_right_column, columnWidth.toFloat(), px)
        setViewLayoutWidth(R.id.pulse_minute_pill, columnWidth.toFloat(), px)
        // The foreground label and gradient have independent widths.
        val labelExtra = if (edge) g.minuteLabelExtra else 0
        setViewLayoutWidth(Part.MINUTE.id, (g.tileSide + 2 * labelExtra).toFloat(), px)
        setFloat(Part.MINUTE.id, "setTranslationX", (extra - labelExtra).toFloat())
        setViewLayoutHeight(R.id.pulse_minute_pill,
            if (edge) bandHeight(g.width.toFloat(), g.height.toFloat()) else g.tileSide.toFloat(), px)
        setViewLayoutMargin(R.id.pulse_right_column, RemoteViews.MARGIN_LEFT, (g.gap - extra).toFloat(), px)
        setInt(R.id.pulse_minute_pill, "setBackgroundResource",
            if (edge) R.drawable.clock_plus_square else R.drawable.clock_plus_minute_background)
        setTextViewTextSize(Part.HOUR.id, px, g.hourSize)
        setTextViewTextSize(Part.MINUTE.id, px, g.minuteSize)
    }

    private fun measured(context: Context, views: RemoteViews, g: Geometry): View {
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(g.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(g.height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, g.width, g.height)
        return root
    }

    private fun baseline(label: TextView, part: Part, centerY: Float): Float =
        centerY - digitEnvelope(label.paint, part).exactCenterY()

    fun live(context: Context, width: Float, height: Float, id: Int? = null, equalDigits: Boolean = false): RemoteViews {
        val layout = if (WidgetTypography.systemHasFont) R.layout.widget_pulse
            else R.layout.widget_pulse_bundled
        val views = RemoteViews(context.packageName, GlassPresentation.layout(context, layout, id))
        val font = views.apply(context, FrameLayout(context)).findViewById<TextView>(Part.HOUR.id).typeface
        val g = geometry(context, face(width, height), font, equalDigits)
        applyGeometry(views, g, equalDigits)
        val root = measured(context, views, g)
        val pill = root.findViewById<View>(R.id.pulse_minute_pill)
        val centerY = (pill.top + pill.bottom) / 2f
        for (part in Part.entries) {
            val label = root.findViewById<TextView>(part.id)
            views.setFloat(part.id, "setTranslationY", baseline(label, if (equalDigits && g.hourSize == g.minuteSize) Part.HOUR else part, centerY) - label.baseline)
        }
        if (id != null) {
            val action = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
            views.setOnClickPendingIntent(android.R.id.background, action)
            Part.entries.forEach { views.setOnClickPendingIntent(it.id, action) }
        }
        return views
    }

    /** Draw picker digits with the bundled font to match the live proportions. */
    fun preview(context: Context, width: Float = 140f, height: Float = 100f, equalDigits: Boolean = false): RemoteViews {
        val font = bold(context.resources.getFont(R.font.google_sans))
        val g = geometry(context, face(width, height), font, equalDigits)
        val views = applyGeometry(RemoteViews(context.packageName, R.layout.widget_pulse_preview), g, equalDigits)
        val image = Bitmap.createBitmap(g.width, g.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val root = measured(context, views, g)
        val row = root.findViewById<View>(R.id.pulse_content)
        val column = root.findViewById<View>(R.id.pulse_right_column)
        val pill = root.findViewById<View>(R.id.pulse_minute_pill)
        val centerY = (pill.top + pill.bottom) / 2f
        for (part in Part.entries) {
            val label = root.findViewById<TextView>(part.id)
            val p = paint(font, label.textSize).apply {
                color = context.getColor(if (part == Part.MINUTE) R.color.widget_button_text
                    else R.color.widget_text_primary)
                textAlign = Paint.Align.CENTER
            }
            val centerX = row.left + (if (part == Part.MINUTE) column.left else 0) +
                label.left + label.translationX + label.width / 2f
            canvas.drawText(part.sample, centerX, centerY - digitEnvelope(p, if (equalDigits && g.hourSize == g.minuteSize) Part.HOUR else part).exactCenterY(), p)
            views.setTextColor(part.id, Color.TRANSPARENT)
        }
        views.setImageViewBitmap(R.id.pulse_preview_ink, image)
        views.setViewVisibility(R.id.pulse_preview_ink, View.VISIBLE)
        return views
    }
}
