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
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Native launcher time updates, including seconds. No app-side recurring work. */
internal object PulseViews {
    const val WEIGHT = 700
    enum class Part(val id: Int, val limit: Int, val sample: String) {
        HOUR(R.id.pulse_hour, 23, "03"),
        MINUTE(R.id.pulse_minute, 59, "40"),
        SECOND(R.id.pulse_second, 59, "27")
    }

    data class Face(val width: Float, val height: Float)
    data class Field(val x: Int, val y: Int, val width: Int, val height: Int, val sizePx: Float)
    data class Geometry(val width: Int, val height: Int, val inkTop: Int, val inkBottom: Int,
        val minuteBottom: Int, val fields: Map<Part, Field>)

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
    /** Reference measurements only: keep the approved alpha09 size search.
     * This Paint must never draw visible glyphs. */
    private fun referencePaint(font: Typeface, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textSize = size
        fontFeatureSettings = "tnum"
    }

    private fun paint(font: Typeface, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = font
        textSize = size
        fontFeatureSettings = "pnum"
    }

    /** Union of actual outlines, with a fixed font size for every two-digit value. */
    internal fun digitEnvelope(paint: Paint, part: Part): Rect {
        val result = Rect()
        for (value in 0..part.limit) {
            val text = value.toString().padStart(2, '0')
            val rect = Rect()
            paint.getTextBounds(text, 0, text.length, rect)
            result.union(rect)
        }
        return result
    }

    private data class FontMetrics(val ink: Float, val advance: Float, val line: Float)
    private fun metrics(font: Typeface, alternatives: List<Typeface>, part: Part): FontMetrics {
        val reference = 100f
        val actual = referencePaint(font, reference)
        val ink = digitEnvelope(actual, part).height().coerceAtLeast(1) / reference
        var advance = 0f
        var line = 0f
        for (family in listOf(font) + alternatives) {
            val p = referencePaint(family, reference)
            line = maxOf(line, (p.descent() - p.ascent()) / reference)
            for (value in 0..part.limit) {
                advance = maxOf(advance, p.measureText(value.toString().padStart(2, '0')) / reference)
            }
        }
        return FontMetrics(ink, advance, line)
    }

    /** The font is never transformed. Solve for a common visible height, then
     * derive both column widths from the natural advances of the widest pairs. */
    const val CONTENT_GROWTH = 1.45f

    /** Keep compact faces exactly as before. Extra width gradually reduces
     * the previous growth, reaching a 15% reduction at a 2.2:1 aspect ratio. */
    internal fun wideScale(face: Face): Float {
        val progress = ((face.width / face.height - 1.5f) / .7f).coerceIn(0f, 1f)
        return 1f - .15f * progress
    }

    /** Keep a hard inset even for the widest possible hour/minute pair.
     * Fields describe maximum widths for fitting; live hour width wraps its
     * actual text and the centered native row follows it automatically. */
    internal fun horizontalInset(width: Int, height: Int): Int =
        (minOf(width, height) * .065f).roundToInt().coerceAtLeast(2)

    internal fun columnGap(width: Int, height: Int): Int =
        (minOf(width, height) * .035f).roundToInt().coerceAtLeast(2)

    /** Start at approved alpha09 font sizes; reduce uniformly only when
     * the largest proportional pairs cannot fit with protected insets. */
    internal fun geometry(context: Context, face: Face, font: Typeface): Geometry {
        val approved = alpha09Geometry(context, face, font)
        val families = listOf(font, bold(context.resources.getFont(R.font.google_sans)),
            bold(Typeface.create("google-sans", Typeface.NORMAL)), bold(Typeface.DEFAULT)).distinct()
        val oldHour = approved.fields.getValue(Part.HOUR)
        val oldMinute = approved.fields.getValue(Part.MINUTE)
        val oldSecond = approved.fields.getValue(Part.SECOND)
        val originalGapY = (oldSecond.y - approved.minuteBottom).coerceAtLeast(1)
        val w = approved.width
        val h = approved.height
        val inset = horizontalInset(w, h)
        val gapX = columnGap(w, h)
        val pillPadding = (minOf(w, h) * .018f).roundToInt().coerceAtLeast(1)

        for (percent in 100 downTo 1) {
            val scale = percent / 100f
            val sizes = approved.fields.mapValues { (_, field) -> field.sizePx * scale }
            fun advance(part: Part): Int {
                var widest = 0f
                for (family in families) {
                    val p = paint(family, sizes.getValue(part))
                    for (n in 0..part.limit)
                        widest = maxOf(widest, p.measureText(n.toString().padStart(2, '0')))
                }
                return ceil(widest).toInt().coerceAtLeast(1) + 2
            }
            // Do not preserve redundant width from the tabular reference.
            // Reserve enough for any hour, but let the live TextClock wrap.
            val hourW = advance(Part.HOUR)
            val rightW = maxOf(advance(Part.MINUTE), advance(Part.SECOND) + 2 * pillPadding)
            val totalW = hourW + gapX + rightW
            if (totalW + 2 * inset > w) continue
            val hourInk = digitEnvelope(paint(font, sizes.getValue(Part.HOUR)), Part.HOUR).height()
            val minuteInk = digitEnvelope(paint(font, sizes.getValue(Part.MINUTE)), Part.MINUTE).height()
            val secondPaint = paint(font, sizes.getValue(Part.SECOND))
            val minPillH = ceil(secondPaint.descent() - secondPaint.ascent()).toInt() + 1
            if (hourInk <= 0 || minuteInk <= 0 || hourInk > h) continue
            val gapY = minOf((originalGapY * scale).roundToInt().coerceAtLeast(1),
                hourInk - minuteInk - minPillH)
            if (gapY < 1) continue
            val pillH = hourInk - minuteInk - gapY
            val x = (w - totalW) / 2
            if (x < inset || w - x - totalW < inset) continue
            val rightX = x + hourW + gapX
            val top = (h - hourInk) / 2
            val minuteBottom = top + minuteInk
            fun labelHeight(part: Part, original: Field): Int {
                val p = paint(font, sizes.getValue(part))
                return maxOf(original.height, ceil(p.descent() - p.ascent()).toInt() + 1)
            }
            return Geometry(w, h, top, top + hourInk, minuteBottom, mapOf(
                Part.HOUR to Field(x, oldHour.y, hourW, labelHeight(Part.HOUR, oldHour), sizes.getValue(Part.HOUR)),
                Part.MINUTE to Field(rightX, oldMinute.y, rightW, labelHeight(Part.MINUTE, oldMinute), sizes.getValue(Part.MINUTE)),
                Part.SECOND to Field(rightX, minuteBottom + gapY, rightW, pillH, sizes.getValue(Part.SECOND))))
        }
        // Only degenerate sub-cell allocations can exhaust the search.
        // Retain a protected horizontal inset even there.
        val inner = (w - inset * 2 - gapX).coerceAtLeast(2)
        val leftW = (inner * .60f).toInt().coerceAtLeast(1)
        val rightW = (inner - leftW).coerceAtLeast(1)
        return approved.copy(fields = approved.fields.mapValues { (part, field) ->
            if (part == Part.HOUR) field.copy(x = inset, width = leftW, sizePx = 1f)
            else field.copy(x = inset + leftW + gapX, width = rightW, sizePx = 1f)
        })
    }

    /** The exact font-size selection used by the owner-approved alpha09. */
    internal fun alpha09Geometry(context: Context, face: Face, font: Typeface): Geometry {
        val previous = alpha02Geometry(context, face, font)
        val factor = wideScale(face)
        if (factor >= 1f) return previous
        val hour = previous.fields.getValue(Part.HOUR)
        val minute = previous.fields.getValue(Part.MINUTE)
        val second = previous.fields.getValue(Part.SECOND)
        val w = previous.width
        val h = previous.height
        val hourSize = hour.sizePx * factor
        val minuteSize = minute.sizePx * factor
        val secondSize = second.sizePx * factor
        val hourPaint = referencePaint(font, hourSize)
        val hourInk = digitEnvelope(hourPaint, Part.HOUR).height()
        val minuteInk = digitEnvelope(referencePaint(font, minuteSize), Part.MINUTE).height()
        val secondPaint = referencePaint(font, secondSize)
        val hourW = ceil(hour.width * factor).toInt().coerceAtLeast(1)
        val rightW = ceil(maxOf(minute.width, second.width) * factor).toInt().coerceAtLeast(1)
        val gapX = ((minute.x - hour.x - hour.width) * factor).roundToInt().coerceAtLeast(1)
        val totalW = hourW + gapX + rightW
        val minPillH = ceil(secondPaint.descent() - secondPaint.ascent()).toInt() + 1
        val gapY = minOf(((second.y - previous.minuteBottom) * factor).roundToInt().coerceAtLeast(1),
            hourInk - minuteInk - minPillH)
        // Retain the old fitting geometry for degenerate, sub-cell host sizes.
        if (gapY < 1 || totalW > w || hourInk > h) return previous
        val pillH = hourInk - minuteInk - gapY
        val leftBearing = leftInkInset(hourPaint, Part.HOUR, hourW)
        val x = ((w - totalW - leftBearing) / 2f).roundToInt().coerceIn(0, w - totalW)
        val top = (h - hourInk) / 2
        val minuteBottom = top + minuteInk
        val rightX = x + hourW + gapX
        return Geometry(w, h, top, top + hourInk, minuteBottom, mapOf(
            Part.HOUR to Field(x, 0, hourW, maxOf(h, ceil(hour.height * factor).toInt()), hourSize),
            Part.MINUTE to Field(rightX, 0, rightW, maxOf(h, ceil(minute.height * factor).toInt()), minuteSize),
            Part.SECOND to Field(rightX, minuteBottom + gapY, rightW, pillH, secondSize)))
    }

    internal fun alpha02Geometry(context: Context, face: Face, font: Typeface): Geometry {
        val old = alpha19Geometry(context, face, font)
        val hour = old.fields.getValue(Part.HOUR)
        val minute = old.fields.getValue(Part.MINUTE)
        val second = old.fields.getValue(Part.SECOND)
        val w = old.width
        val h = old.height
        val oldColumnGap = minute.x - hour.x - hour.width
        val oldRowGap = second.y - old.minuteBottom
        // Grow natural text sizes and geometry together, never transform a view.
        // Reduce the requested growth only when an unusual host size cannot fit it.
        for (percent in (CONTENT_GROWTH * 100).roundToInt() downTo 101) {
            val factor = percent / 100f
            val hourSize = hour.sizePx * factor
            val minuteSize = minute.sizePx * factor
            val secondSize = second.sizePx * factor
            val hourPaint = referencePaint(font, hourSize)
            val hourInk = digitEnvelope(hourPaint, Part.HOUR).height()
            val minuteInk = digitEnvelope(referencePaint(font, minuteSize), Part.MINUTE).height()
            val hourW = ceil(hour.width * factor).toInt()
            val rightW = ceil(maxOf(minute.width, second.width) * factor).toInt()
            val gapX = (oldColumnGap * factor).roundToInt().coerceAtLeast(1)
            val totalW = hourW + gapX + rightW
            val margin = (w * .035f).roundToInt().coerceAtLeast(1)
            if (totalW + 2 * margin > w || hourInk > h - 4) continue
            val minimumPill = (second.height * factor).roundToInt().coerceAtLeast(3)
            val gapY = minOf((oldRowGap * factor).roundToInt().coerceAtLeast(1),
                hourInk - minuteInk - minimumPill + 2).coerceAtLeast(1)
            val pillH = hourInk - minuteInk - gapY
            val secondPaint = referencePaint(font, secondSize)
            if (pillH < ceil(secondPaint.descent() - secondPaint.ascent()).toInt() + 1 ||
                pillH < minimumPill - 2) continue
            val leftBearing = leftInkInset(hourPaint, Part.HOUR, hourW)
            val x = ((w - totalW - leftBearing) / 2f).roundToInt().coerceAtLeast(margin)
            if (x + totalW > w - margin) continue
            val rightX = x + hourW + gapX
            val top = (h - hourInk) / 2
            val minuteBottom = top + minuteInk
            return Geometry(w, h, top, top + hourInk, minuteBottom, mapOf(
                Part.HOUR to Field(x, 0, hourW, maxOf(h, ceil(hour.height * factor).toInt()), hourSize),
                Part.MINUTE to Field(rightX, 0, rightW, maxOf(h, ceil(minute.height * factor).toInt()), minuteSize),
                Part.SECOND to Field(rightX, minuteBottom + gapY, rightW, pillH, secondSize)))
        }
        return old
    }

    /** Reference geometry from alpha19, retained for exact comparison of font sizes. */
    internal fun alpha19Geometry(context: Context, face: Face, font: Typeface): Geometry {
        // Equal visible margins are attainable on ordinary landscape cells.
        // On tall or nearly square cells keep a readable, centered composition.
        return if (face.width >= face.height * 1.25f)
            contentGeometry(context, face, font, equalInsets = true)
        else previousGeometry(context, face, font)
    }

    internal fun previousGeometry(context: Context, face: Face, font: Typeface): Geometry {
        // Preserve the exact alpha17 typography at the same width and original
        // content height. Extra height changes only background and vertical position.
        val content = Face(face.width, minOf(face.height, face.width * .55f))
        val old = contentGeometry(context, content, font)
        val fullHeight = (face.height * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(old.height)
        val offset = (fullHeight - old.height) / 2
        return old.copy(height = fullHeight, inkTop = old.inkTop + offset,
            inkBottom = old.inkBottom + offset, minuteBottom = old.minuteBottom + offset,
            fields = old.fields.mapValues { (_, field) -> field.copy(y = field.y + offset) })
    }

    private fun contentGeometry(context: Context, face: Face, font: Typeface, equalInsets: Boolean = false): Geometry {
        val density = context.resources.displayMetrics.density
        val w = (face.width * density).roundToInt().coerceAtLeast(24)
        val h = (face.height * density).roundToInt().coerceAtLeast(16)
        val alternatives = listOf(bold(context.resources.getFont(R.font.google_sans)),
            bold(Typeface.create("google-sans", Typeface.NORMAL)), bold(Typeface.DEFAULT))
        val m = Part.entries.associateWith { metrics(font, alternatives, it) }
        val outer = (w * .045f).roundToInt().coerceAtLeast(2)
        val columnGap = (w * .035f).roundToInt().coerceAtLeast(2)
        val pillPad = (w * .025f).roundToInt().coerceAtLeast(2)
        fun naturalSize(part: Part, targetInk: Float) = targetInk / m.getValue(part).ink
        fun advance(part: Part, size: Float) = ceil(size * m.getValue(part).advance).toInt() + 2
        fun line(part: Part, size: Float) = ceil(size * m.getValue(part).line).toInt() + 4
        fun bounds(part: Part, size: Float) = digitEnvelope(referencePaint(font, size), part)
        // The hour's natural ink determines the actual vertical span. The right
        // column occupies precisely this span: minutes + gap + seconds pill.
        // Keep the alpha18 maximum font size, even if the background is taller.
        val maxTarget = if (equalInsets) (minOf(h.toFloat(), w * .55f).roundToInt() * .84f).roundToInt()
            else (h * .84f).roundToInt()
        var best: Geometry? = null
        var bestError = Float.POSITIVE_INFINITY
        for (target in maxTarget downTo 2) {
            val hourSize = naturalSize(Part.HOUR, target.toFloat())
            val hourInk = bounds(Part.HOUR, hourSize).height()
            val minuteSize = naturalSize(Part.MINUTE, hourInk * .49f)
            val minuteInk = bounds(Part.MINUTE, minuteSize).height()
            val gap = (hourInk * .10f).roundToInt().coerceAtLeast(1)
            val pillH = hourInk - minuteInk - gap
            if (pillH < 4 || hourInk > h - 2 || minuteInk <= 0) continue
            val secondSize = minOf(naturalSize(Part.SECOND, pillH * .66f),
                (pillH - 2f) / m.getValue(Part.SECOND).line)
            if (secondSize <= 0f) continue
            val hourW = advance(Part.HOUR, hourSize)
            val rightW = maxOf(advance(Part.MINUTE, minuteSize),
                advance(Part.SECOND, secondSize) + pillPad * 2)
            val totalW = hourW + columnGap + rightW
            if (totalW + outer * 2 > w) continue
            val leftBearing = if (equalInsets)
                leftInkInset(referencePaint(font, hourSize), Part.HOUR, hourW) else 0f
            val x = if (equalInsets) ((w - totalW - leftBearing) / 2f).roundToInt()
                else (w - totalW) / 2
            if (x < 0 || x + totalW > w) continue
            val top = (h - hourInk) / 2
            val minuteBottom = top + minuteInk
            val rightX = x + hourW + columnGap
            val fields = mapOf(
                Part.HOUR to Field(x, 0, hourW, maxOf(h, line(Part.HOUR, hourSize)), hourSize),
                Part.MINUTE to Field(rightX, 0, rightW, maxOf(h, line(Part.MINUTE, minuteSize)), minuteSize),
                Part.SECOND to Field(rightX, minuteBottom + gap, rightW, pillH, secondSize)
            )
            val candidate = Geometry(w, h, top, top + hourInk, minuteBottom, fields)
            if (!equalInsets) return candidate
            val left = x + leftBearing
            val right = (w - x - totalW).toFloat()
            val bottom = (h - top - hourInk).toFloat()
            val topInset = top.toFloat()
            val error: Float = maxOf(abs(left - topInset), abs(right - topInset),
                abs(left - bottom), abs(right - bottom))
            // Scan largest first: equal errors favor the larger natural text.
            if (error < bestError) {
                best = candidate
                bestError = error
            }
            if (bestError <= 1f) break
        }
        if (best != null) return best
        if (equalInsets) return previousGeometry(context, face, font)
        // The loop above has completed without a fitting candidate.
        // Only pathological, sub-cell host sizes reach this conservative fallback.
        val leftW = (w * .56f).toInt()
        val rightW = (w - leftW - 4).coerceAtLeast(1)
        val pillH = (h / 4).coerceAtLeast(2)
        val top = h / 4
        val bottom = h - top
        return Geometry(w, h, top, bottom, top + 1, mapOf(
            Part.HOUR to Field(1, 0, leftW, h, 1f),
            Part.MINUTE to Field(leftW + 2, 0, rightW, h, 1f),
            Part.SECOND to Field(leftW + 2, bottom - pillH, rightW, pillH, 1f)))
    }

    /** Leftmost visible ink across all centered, fixed-size two-digit values.
     * TextView centers the advance, not the glyph outline. */
    internal fun leftInkInset(paint: Paint, part: Part, fieldWidth: Int): Float {
        var left = Float.POSITIVE_INFINITY
        val rect = Rect()
        for (value in 0..part.limit) {
            val text = value.toString().padStart(2, '0')
            paint.getTextBounds(text, 0, text.length, rect)
            left = minOf(left, (fieldWidth - paint.measureText(text)) / 2f + rect.left)
        }
        return left
    }

    private fun applyGeometry(views: RemoteViews, g: Geometry) = views.apply {
        val px = TypedValue.COMPLEX_UNIT_PX
        setViewLayoutWidth(android.R.id.background, g.width.toFloat(), px)
        setViewLayoutHeight(android.R.id.background, g.height.toFloat(), px)
        val hour = g.fields.getValue(Part.HOUR)
        val minute = g.fields.getValue(Part.MINUTE)
        setViewLayoutWidth(R.id.pulse_right_column, minute.width.toFloat(), px)
        setViewLayoutMargin(R.id.pulse_right_column, RemoteViews.MARGIN_LEFT,
            (minute.x - hour.x - hour.width).toFloat(), px)
        for ((part, field) in g.fields) {
            // Hour is wrap_content in XML, so native TextClock requests layout
            // when the actual two-digit string changes. Do not set its width.
            if (part != Part.HOUR) setViewLayoutWidth(part.id, field.width.toFloat(), px)
            setViewLayoutHeight(part.id, field.height.toFloat(), px)
            setViewLayoutMargin(part.id, RemoteViews.MARGIN_LEFT, 0f, px)
            setViewLayoutMargin(part.id, RemoteViews.MARGIN_TOP, field.y.toFloat(), px)
            setTextViewTextSize(part.id, px, field.sizePx)
        }
    }

    private fun measured(context: Context, views: RemoteViews, g: Geometry): View {
        val root = views.apply(context, FrameLayout(context))
        root.measure(View.MeasureSpec.makeMeasureSpec(g.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(g.height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, g.width, g.height)
        return root
    }

    private fun alignInk(context: Context, views: RemoteViews, g: Geometry) {
        val root = measured(context, views, g)
        for (part in listOf(Part.HOUR, Part.MINUTE)) {
            val label = root.findViewById<TextView>(part.id)
            val ink = digitEnvelope(label.paint, part)
            // The row and right column both start at the face's top.
            views.setFloat(part.id, "setTranslationY",
                (g.inkTop - label.top - label.baseline - ink.top).toFloat())
        }
    }

    fun live(context: Context, width: Float, height: Float, id: Int? = null): RemoteViews {
        val layout = if (WidgetTypography.systemHasFont) R.layout.widget_pulse
            else R.layout.widget_pulse_bundled
        val views = RemoteViews(context.packageName, layout)
        val root = views.apply(context, FrameLayout(context))
        val font = root.findViewById<TextView>(Part.HOUR.id).typeface
        val g = geometry(context, face(width, height), font)
        applyGeometry(views, g)
        alignInk(context, views, g)
        if (id != null) {
            val action = WidgetActionActivity.pending(context, id, WidgetActionActivity.CLOCK)
            views.setOnClickPendingIntent(android.R.id.background, action)
            Part.entries.forEach { views.setOnClickPendingIntent(it.id, action) }
        }
        return views
    }

    /** Generated picker preview uses the same natural metrics and the bundled font.
     * The static XML is a normal untransformed TextView fallback on older hosts. */
    fun preview(context: Context, width: Float = 140f, height: Float = 100f): RemoteViews {
        val font = bold(context.resources.getFont(R.font.google_sans))
        val g = geometry(context, face(width, height), font)
        val views = applyGeometry(RemoteViews(context.packageName, R.layout.widget_pulse_preview), g)
        val image = Bitmap.createBitmap(g.width, g.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val root = measured(context, views, g)
        val row = root.findViewById<View>(R.id.pulse_content)
        val column = root.findViewById<View>(R.id.pulse_right_column)
        for ((part, field) in g.fields) {
            val p = paint(font, field.sizePx).apply {
                color = context.getColor(if (part == Part.SECOND) R.color.widget_button_text
                    else R.color.widget_text_primary)
                textAlign = Paint.Align.CENTER
            }
            // Bounds are independent of text alignment for the vertical axis.
            val ink = digitEnvelope(p, part)
            val baseline = if (part == Part.SECOND)
                field.y + field.height / 2f - ink.exactCenterY()
            else g.inkTop - ink.top.toFloat()
            val label = root.findViewById<TextView>(part.id)
            val center = row.left + (if (part == Part.HOUR) 0 else column.left) +
                label.left + label.width / 2f
            canvas.drawText(part.sample, center, baseline, p)
            views.setTextColor(part.id, Color.TRANSPARENT)
        }
        views.setImageViewBitmap(R.id.pulse_preview_ink, image)
        views.setViewVisibility(R.id.pulse_preview_ink, View.VISIBLE)
        return views
    }
}
