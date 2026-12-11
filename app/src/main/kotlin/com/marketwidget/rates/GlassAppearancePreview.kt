package com.marketwidget.rates

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.roundToInt

/** Preview uses the actual widget's foreground, with the same renderer as the launcher. */
internal class GlassAppearancePreview(
    private val activity: Activity,
    private val host: FrameLayout,
    private val rendered: AppearancePreview.Rendered,
    private val widgetScale: Float,
    private val label: TextView,
    private val showsWallpaper: Boolean,
    private val excludedPanels: Set<Int> = emptySet()
) {
    private val material = rendered.background.background
    private val padding = intArrayOf(rendered.background.paddingLeft, rendered.background.paddingTop,
        rendered.background.paddingRight, rendered.background.paddingBottom)
    private data class SavedPanel(val view: View, val background: android.graphics.drawable.Drawable?,
        val tint: android.content.res.ColorStateList?, val padding: IntArray)
    private var savedPanels = emptyList<SavedPanel>()
    private var restoreInk: (() -> Unit)? = null
    private var tone = GlassPalette.Tone.LIGHT
    private fun restorePanels() {
        for (panel in savedPanels) {
            panel.view.background = panel.background
            panel.view.backgroundTintList = panel.tint
            panel.view.setPadding(panel.padding[0],panel.padding[1],panel.padding[2],panel.padding[3])
        }
        savedPanels = emptyList()
        restoreInk?.invoke()
        restoreInk = null
    }
    private fun nestedGlass(base: Bitmap, soften: Boolean = true): Bitmap {
        restorePanels()
        val panels = GlassPanels.collect(activity,rendered.background,base.width,base.height,excludedPanels)
        val image = GlassPanels.compose(base,base.width,base.height,panels,soften)
        restoreInk = GlassPalette.preview(activity,rendered.background,tone)
        savedPanels = (panels.map { it.id } + excludedPanels).distinct().mapNotNull { id ->
            val view = rendered.background.findViewById<View>(id) ?: return@mapNotNull null
            val saved = SavedPanel(view,view.background,view.backgroundTintList,
                intArrayOf(view.paddingLeft,view.paddingTop,view.paddingRight,view.paddingBottom))
            val panel = panels.firstOrNull { it.id == id }
            if (panel != null && id == R.id.disc_window && soften) {
                view.backgroundTintList = null
                view.background = BitmapDrawable(activity.resources,GlassPanels.readout(image,panel)).apply {
                    gravity = android.view.Gravity.FILL
                    setFilterBitmap(true)
                }
            } else view.backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
            view.setPadding(saved.padding[0],saved.padding[1],saved.padding[2],saved.padding[3])
            saved
        }
        return image
    }

    private val backdrop = ImageView(activity).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = View.GONE
    }
    private var style = WidgetAppearance.Style.MATERIAL
    private var transparency = 0
    private var steps = GlassBlurSettings.DEFAULT_STEPS
    private val redraw = Runnable { draw() }

    init {
        host.addView(backdrop, 0, FrameLayout.LayoutParams(-1, -1))
        host.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r-l != or-ol || b-t != ob-ot) schedule()
        }
    }

    fun update(style: WidgetAppearance.Style, transparency: Int, steps: Int, tone: GlassPalette.Tone) {
        this.tone = tone
        this.style = style
        this.transparency = transparency
        this.steps = steps
        schedule()
    }
    private fun schedule() {
        host.removeCallbacks(redraw)
        host.postDelayed(redraw, 50L)
    }
    private fun applyBackground(drawable: android.graphics.drawable.Drawable?) {
        rendered.background.background = drawable
        rendered.background.setPadding(padding[0], padding[1], padding[2], padding[3])
    }
    private fun draw() {
        if (style == WidgetAppearance.Style.MATERIAL) {
            backdrop.visibility = View.GONE
            backdrop.setImageDrawable(null)
            label.visibility = View.GONE
            applyBackground(material)
            rendered.background.backgroundTintList = WidgetAppearance.tint(activity, transparency)
            restorePanels()
            return
        }
        if (host.width <= 0 || host.height <= 0 || rendered.background.width <= 0 || rendered.background.height <= 0) return
        val ratio = minOf(1f, 720f / maxOf(host.width, host.height))
        val width = (host.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (host.height * ratio).roundToInt().coerceAtLeast(1)
        val source = ClockGlass.previewWallpaper?.takeUnless { it.isRecycled }
        if (source == null) {
            // FLAG_SHOW_WALLPAPER already composites the current wallpaper in the
            // rounded opening. Android does not expose its pixels on a fresh install.
            // A translucent outline is honest until a real background is captured.
            backdrop.visibility = View.GONE
            backdrop.setImageDrawable(null)
            val w = (rendered.background.width * widgetScale * ratio).roundToInt().coerceAtLeast(1)
            val h = (rendered.background.height * widgetScale * ratio).roundToInt().coerceAtLeast(1)
            val shape = GlassPresentation.shape(rendered.layout)
            val radius = (GlassPresentation.radius(activity,shape,rendered.background.width.toFloat(),
                rendered.background.height.toFloat()) * widgetScale * ratio).coerceIn(0f,minOf(w,h)/2f)
            val layer = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            val canvas = Canvas(layer)
            val rect = RectF(0f,0f,w.toFloat(),h.toFloat())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (activity.getColor(R.color.widget_bg) and 0xffffff) or (51 shl 24)
            }
            canvas.drawRoundRect(rect,radius,radius,paint)
            rect.inset(.75f,.75f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.shader = android.graphics.LinearGradient(0f,0f,w.toFloat(),h.toFloat(),
                intArrayOf(0xDBFFFFFF.toInt(),0x0CFFFFFF,0x0CFFFFFF,0xBDFFFFFF.toInt()),
                floatArrayOf(0f,.46f,.54f,1f),android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect,(radius-.75f).coerceAtLeast(0f),(radius-.75f).coerceAtLeast(0f),paint)
            rendered.background.backgroundTintList = null
            applyBackground(BitmapDrawable(activity.resources,nestedGlass(layer,soften = false)).apply {
                gravity = android.view.Gravity.FILL; setFilterBitmap(true)
            })
            label.text = activity.getString(if (showsWallpaper) R.string.glass_preview_waiting_wallpaper else R.string.glass_preview_waiting_neutral)
            label.visibility = View.VISIBLE
            return
        }
        val sample = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sample)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val zoom = maxOf(width.toFloat()/source.width, height.toFloat()/source.height)
        val x = (width-source.width*zoom)/2f
        val y = (height-source.height*zoom)/2f
        canvas.drawBitmap(source, null, RectF(x,y,x+source.width*zoom,y+source.height*zoom), paint)
        val hostPos = IntArray(2); val widgetPos = IntArray(2)
        host.getLocationOnScreen(hostPos); rendered.background.getLocationOnScreen(widgetPos)
        val left = ((widgetPos[0]-hostPos[0])*ratio).roundToInt().coerceIn(0,width-1)
        val top = ((widgetPos[1]-hostPos[1])*ratio).roundToInt().coerceIn(0,height-1)
        val right = (left+rendered.background.width*widgetScale*ratio).roundToInt().coerceIn(left+1,width)
        val bottom = (top+rendered.background.height*widgetScale*ratio).roundToInt().coerceIn(top+1,height)
        val region = Rect(left,top,right,bottom)
        val radius = GlassPresentation.radius(activity, GlassPresentation.shape(rendered.layout),
            rendered.background.width.toFloat(), rendered.background.height.toFloat()) * widgetScale * ratio
        val lens = ClockGlassImage.LENS_SIZE_DP * activity.resources.displayMetrics.density * widgetScale * ratio
        val glass = ClockGlassImage.render(sample, region, radius, lens, steps,
            rimInsetPx = GlassPresentation.rimInset(activity, GlassPresentation.shape(rendered.layout)) * widgetScale * ratio)
        backdrop.setImageBitmap(sample)
        backdrop.visibility = View.VISIBLE
        label.text = activity.getString(R.string.glass_blur_preview_wallpaper)
        label.visibility = View.VISIBLE
        rendered.background.backgroundTintList = null
        applyBackground(BitmapDrawable(activity.resources, nestedGlass(glass)).apply { gravity = android.view.Gravity.FILL; setFilterBitmap(true) })
    }
    fun close() { host.removeCallbacks(redraw); restorePanels(); backdrop.setImageDrawable(null) }
}
