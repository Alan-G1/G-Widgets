package com.marketwidget.rates

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView

/** Let the system composite the actual wallpaper, without reading its file or requesting storage access. */
internal object WallpaperPreviewBackdrop {
    fun install(activity: Activity, root: LinearLayout, preview: View, radius: Float): Boolean {
        val scroll = root.parent as? ScrollView ?: return false
        if (!runCatching { WallpaperManager.getInstance(activity).isWallpaperSupported }.getOrDefault(false))
            return false
        val window = activity.window
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window.setFormat(PixelFormat.TRANSLUCENT)
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = activity.getColor(R.color.settings_surface) }
        val backdrop = object : Drawable() {
            override fun draw(canvas: Canvas) {
                val viewport = RectF(bounds)
                // A ScrollView draws its background in viewport coordinates, not content coordinates.
                val x = root.left + preview.left - scroll.scrollX + viewport.left
                val y = root.top + preview.top - scroll.scrollY + viewport.top
                val hole = RectF(x, y, x + preview.width, y + preview.height)
                val visible = RectF(viewport.left + scroll.paddingLeft, viewport.top + scroll.paddingTop,
                    viewport.right - scroll.paddingRight, viewport.bottom - scroll.paddingBottom)
                canvas.drawPath(mask(viewport, hole, visible, radius), paint)
            }
            override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
            override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter; invalidateSelf() }
            @Deprecated("Deprecated in Android")
            override fun getOpacity() = PixelFormat.TRANSLUCENT
        }
        scroll.background = backdrop
        fun redraw() { backdrop.invalidateSelf(); scroll.invalidate() }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> redraw() }
        preview.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> redraw() }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> redraw() }
        scroll.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> redraw() }
        redraw()
        return true
    }

    /** Opaque settings surface with a rounded opening, clipped to the scroll viewport. */
    internal fun mask(viewport: RectF, hole: RectF, visible: RectF, radius: Float): Path {
        val surface = Path().apply { addRect(viewport, Path.Direction.CW) }
        if (hole.isEmpty || visible.isEmpty) return surface
        val opening = Path().apply { addRoundRect(hole, radius, radius, Path.Direction.CW) }
        opening.op(Path().apply { addRect(visible, Path.Direction.CW) }, Path.Op.INTERSECT)
        surface.op(opening, Path.Op.DIFFERENCE)
        return surface
    }
}
