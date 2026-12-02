package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.roundToInt

/** Position the actual Google Sans ink, not the font line, at symmetric dial edges. */
internal object DialNumerals {
    internal enum class Edge { TOP, RIGHT, BOTTOM, LEFT }

    internal fun origin(edge: Edge, width: Int, height: Int, inset: Float, bounds: Rect): Pair<Float, Float> {
        val x = when (edge) {
            Edge.LEFT -> inset - bounds.left
            Edge.RIGHT -> width - inset - bounds.right
            else -> width / 2f - bounds.exactCenterX()
        }
        val y = when (edge) {
            Edge.TOP -> inset - bounds.top
            Edge.BOTTOM -> height - inset - bounds.bottom
            else -> height / 2f - bounds.exactCenterY()
        }
        return x to y
    }

    private data class Numeral(val text: String, val box: Int, val label: Int, val ink: Int, val edge: Edge, val margin: Int)
    private val numerals = listOf(
        Numeral("12", R.id.analog_number_12_box, R.id.analog_number_12, R.id.analog_number_12_ink, Edge.TOP, RemoteViews.MARGIN_TOP),
        Numeral("3", R.id.analog_number_3_box, R.id.analog_number_3, R.id.analog_number_3_ink, Edge.RIGHT, RemoteViews.MARGIN_END),
        Numeral("6", R.id.analog_number_6_box, R.id.analog_number_6, R.id.analog_number_6_ink, Edge.BOTTOM, RemoteViews.MARGIN_BOTTOM),
        Numeral("9", R.id.analog_number_9_box, R.id.analog_number_9, R.id.analog_number_9_ink, Edge.LEFT, RemoteViews.MARGIN_START)
    )

    fun apply(context: Context, views: RemoteViews, side: Float, textSize: Float, variants: Int = 1) {
        val density = context.resources.displayMetrics.density
        val scale = WidgetRaster.fitScale(density,
            (side * .40f * density).roundToInt(), (side * .28f * density).roundToInt(),
            WidgetRaster.perImage(context, variants, 5))
        val dp = TypedValue.COMPLEX_UNIT_DIP
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), 500, false)
            this.textSize = textSize * scale
            color = Color.WHITE
        }
        for (n in numerals) {
            val vertical = n.edge == Edge.TOP || n.edge == Edge.BOTTOM
            val widthDp = side * if (vertical) .40f else .28f
            val heightDp = side * .28f
            val w = (widthDp * scale).roundToInt().coerceAtLeast(1)
            val h = (heightDp * scale).roundToInt().coerceAtLeast(1)
            val bounds = Rect()
            paint.getTextBounds(n.text, 0, n.text.length, bounds)
            val (x, y) = origin(n.edge, w, h, side * .04f * scale, bounds)
            val bitmap = WidgetRaster.bitmap(w, h)
            Canvas(bitmap).drawText(n.text, x, y, paint)
            views.setViewLayoutWidth(n.box, widthDp, dp)
            views.setViewLayoutHeight(n.box, heightDp, dp)
            views.setViewLayoutMargin(n.box, n.margin, side * .02f, dp)
            views.setTextViewTextSize(n.label, dp, textSize)
            views.setTextColor(n.label, Color.TRANSPARENT)
            views.setImageViewBitmap(n.ink, bitmap)
            views.setViewVisibility(n.ink, android.view.View.VISIBLE)
        }
    }
}
