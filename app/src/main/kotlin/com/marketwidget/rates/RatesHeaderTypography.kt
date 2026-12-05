package com.marketwidget.rates

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Rates metadata is drawn at its natural font size, not fitted into a
 * wrap-content ImageView. In particular, a long source line must never
 * be scaled smaller than the update time at the bottom of the widget. */
internal object RatesHeaderTypography {
    private const val TITLE_SP = 14f
    private const val META_SP = 10f

    internal fun render(context: Context, text: String, sizeSp: Float, weight: Int, maxWidth: Int): Bitmap {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.create(context.resources.getFont(R.font.google_sans), weight, false)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, context.resources.displayMetrics)
            color = Color.WHITE
        }
        // Ellipsize only when genuinely out of horizontal space; never alter
        // textSize, textScaleX or the image matrix to squeeze in extra characters.
        val widthLimit = maxWidth.coerceAtLeast(1)
        val visible = TextUtils.ellipsize(text, paint, (widthLimit - 2).coerceAtLeast(1).toFloat(),
            TextUtils.TruncateAt.END).toString()
        // Font-wide top/bottom metrics include distant glyphs unused in this widget.
        // Use the same ink envelope for both metadata lines (Latin/Cyrillic, digits,
        // punctuation and descenders), with a physical-pixel antialiasing margin.
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyzАБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя0123456789•·…:–—/+%₽"
        val envelope = Rect()
        paint.getTextBounds(alphabet, 0, alphabet.length, envelope)
        val actual = Rect()
        paint.getTextBounds(visible, 0, visible.length, actual)
        val top = minOf(envelope.top, actual.top) - 1
        val bottom = maxOf(envelope.bottom, actual.bottom) + 1
        val width = (ceil(paint.measureText(visible)).toInt() + 2).coerceIn(1, widthLimit)
        val height = (bottom - top).coerceAtLeast(1)
        // The canvas and explicit RemoteViews layout dimensions are in the same
        // physical pixels; density scaling must not be applied a second time.
        val bitmap = WidgetRaster.bitmap(width, height, Bitmap.DENSITY_NONE)
        Canvas(bitmap).drawText(visible, 0f, -top.toFloat(), paint)
        return bitmap
    }

    fun apply(context: Context, views: RemoteViews, sizes: List<SizeF>, sources: String, status: String,
              sidePaddingDp: Int): Int {
        val density = context.resources.displayMetrics.density
        val minWidth = sizes.minOfOrNull { it.width } ?: 250f
        val contentWidth = minWidth - 2 * sidePaddingDp
        val headerWidth = ((contentWidth - 32f - 2f) * density).roundToInt().coerceAtLeast(1)
        val footerWidth = (contentWidth * density).roundToInt().coerceAtLeast(1)
        fun line(text: String, labelId: Int, boxId: Int, imageId: Int, sizeSp: Float,
                 weight: Int, maxWidth: Int, extraHeight: Int = 0): Int {
            val bitmap = render(context, text, sizeSp, weight, maxWidth)
            views.setTextViewText(labelId, text)
            views.setTextColor(labelId, Color.TRANSPARENT)
            views.setViewLayoutHeight(boxId, (bitmap.height + extraHeight).toFloat(), TypedValue.COMPLEX_UNIT_PX)
            views.setViewLayoutWidth(imageId, bitmap.width.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            views.setViewLayoutHeight(imageId, bitmap.height.toFloat(), TypedValue.COMPLEX_UNIT_PX)
            views.setImageViewBitmap(imageId, bitmap)
            views.setViewVisibility(imageId, android.view.View.VISIBLE)
            return bitmap.height + extraHeight
        }
        val titleHeight = line(context.getString(R.string.widget_name), R.id.header_title, R.id.header_title_box,
            R.id.header_title_ink, TITLE_SP, 500, headerWidth)
        val sourcesHeight = line(sources, R.id.header_sources, R.id.header_sources_box, R.id.header_sources_ink,
            META_SP, 400, headerWidth)
        line(status, R.id.widget_status, R.id.widget_status_box, R.id.widget_status_ink,
            META_SP, 400, footerWidth, (3f * density).roundToInt())
        return titleHeight + sourcesHeight + density.roundToInt() + 2
    }
}
