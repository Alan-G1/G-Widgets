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
    private var tint = 0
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
    // Both styles share one wallpaper sample, independently of the widget's
    // transparency, blur and tint. Reuse it across slider changes.
    private var sampleSource: Bitmap? = null
    private var wallpaperSample: Bitmap? = null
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

    fun update(style: WidgetAppearance.Style, transparency: Int, steps: Int, tone: GlassPalette.Tone,
               tint: Int = WidgetAppearance.glassTint(activity)) {
        this.tone = tone
        this.tint = tint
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
        if (host.width <= 0 || host.height <= 0) return
        val ratio = minOf(1f, 720f / maxOf(host.width, host.height))
        val width = (host.width * ratio).roundToInt().coerceAtLeast(1)
        val height = (host.height * ratio).roundToInt().coerceAtLeast(1)
        val source = ClockGlass.previewWallpaper?.takeUnless { it.isRecycled }
        // The system can show the wallpaper before we have its pixels, but cannot
        // supply those pixels to our blur renderer. Use an explicitly labelled demo
        // in that case, so every slider value can still be previewed.
        val cached = wallpaperSample
        val sample = if (cached != null && !cached.isRecycled &&
            cached.width == width && cached.height == height && sampleSource === source) cached
        else (if (source == null) demoWallpaper(width, height) else {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val zoom = maxOf(width.toFloat()/source.width, height.toFloat()/source.height)
                val x = (width-source.width*zoom)/2f
                val y = (height-source.height*zoom)/2f
                canvas.drawBitmap(source, null, RectF(x,y,x+source.width*zoom,y+source.height*zoom), paint)
            }
        }).also {
            sampleSource = source
            wallpaperSample = it
        }
        backdrop.setImageBitmap(sample)
        backdrop.visibility = View.VISIBLE
        label.text = activity.getString(if (source == null) R.string.glass_preview_demo_until_capture
            else R.string.glass_blur_preview_wallpaper)
        label.visibility = View.VISIBLE

        if (style == WidgetAppearance.Style.MATERIAL) {
            applyBackground(material)
            rendered.background.backgroundTintList = WidgetAppearance.tint(activity, transparency)
            restorePanels()
            return
        }
        if (rendered.background.width <= 0 || rendered.background.height <= 0) return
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
        val glass = ClockGlassImage.renderSurface(sample, region, radius, lens, steps,
            rimInsetPx = GlassPresentation.rimInset(activity, GlassPresentation.shape(rendered.layout)) * widgetScale * ratio)
        rendered.background.backgroundTintList = null
        val tinted = GlassTint.apply(glass.bitmap, glass.rim, tone, tint)
        applyBackground(BitmapDrawable(activity.resources, nestedGlass(tinted)).apply { gravity = android.view.Gravity.FILL; setFilterBitmap(true) })
    }
    fun close() {
        host.removeCallbacks(redraw)
        restorePanels()
        backdrop.setImageDrawable(null)
        wallpaperSample = null
        sampleSource = null
    }

    companion object {
        /** A deterministic, local sample with visible edges at all preview sizes. */
        internal fun demoWallpaper(width: Int, height: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.save()
            canvas.scale(width / 100f, height / 100f)
            canvas.drawColor(0xFF202C40.toInt())
            val colors = intArrayOf(0xFF436C89.toInt(), 0xFF9BC8C6.toInt(),
                0xFFE0DBCC.toInt(), 0xFF7774A3.toInt())
            for (i in colors.indices) {
                val offset = i * 19f
                val path = android.graphics.Path().apply {
                    moveTo(-15f, 20f + offset)
                    cubicTo(24f, -8f + offset, 58f, 74f + offset, 115f, 18f + offset)
                    lineTo(115f, 120f)
                    lineTo(-15f, 120f)
                    close()
                }
                paint.color = colors[i]
                canvas.drawPath(path, paint)
            }
            canvas.restore()
            return bitmap
        }
    }
}
