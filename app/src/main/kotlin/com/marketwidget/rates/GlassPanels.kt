package com.marketwidget.rates

import android.content.Context
import android.content.res.ColorStateList
import android.widget.ImageView
import android.widget.TextView
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Frosted inner surfaces sample the already refracted parent. No new capture or lens. */
internal object GlassPanels {
    private val ids = intArrayOf(R.id.refresh_button, R.id.search_ai, R.id.search_pill_content,
        R.id.focus_extra_1, R.id.focus_extra_2, R.id.focus_period_day, R.id.focus_period_week,
        R.id.focus_period_month, R.id.focus_period_quarter, R.id.focus_period_year,
        R.id.focus_period_next, R.id.focus_period_footer_next, R.id.pulse_minute_pill,
        R.id.weather_pulse_pill, R.id.analog_date, R.id.disc_window)
    internal const val TINT_ALPHA = 64
    internal data class Panel(val id: Int, val rect: RectF, val radius: Float, val tint: Int, val fade: Int)
    private data class Key(val width: Int, val height: Int, val panels: List<Panel>, val soften: Boolean)
    private val cache = java.util.WeakHashMap<Bitmap, LinkedHashMap<Key, Bitmap>>()

    fun collect(context: Context, face: View, width: Int, height: Int, excluded: Set<Int> = emptySet()): List<Panel> {
        if (face.width <= 0 || face.height <= 0) return emptyList()
        val sx = width.toFloat() / face.width
        val sy = height.toFloat() / face.height
        return ids.asIterable().filterNot { it in excluded }.mapNotNull { id ->
            val view = face.findViewById<View>(id) ?: return@mapNotNull null
            var node = view
            var x = 0f; var y = 0f
            while (node !== face) {
                if (node.visibility != View.VISIBLE) return@mapNotNull null
                x += node.left + node.translationX
                y += node.top + node.translationY
                node = node.parent as? View ?: return@mapNotNull null
            }
            if (view.width <= 0 || view.height <= 0) return@mapNotNull null
            val original = view.background ?: return@mapNotNull null
            val inset = Rect()
            val shape = if (original is InsetDrawable) {
                original.getPadding(inset)
                original.drawable as? GradientDrawable
            } else original as? GradientDrawable
            if (shape == null) return@mapNotNull null
            val rect = RectF((x + inset.left) * sx, (y + inset.top) * sy,
                (x + view.width - inset.right) * sx, (y + view.height - inset.bottom) * sy)
            if (!rect.intersect(0f, 0f, width.toFloat(), height.toFloat()) || rect.isEmpty)
                return@mapNotNull null
            val gradient = shape.colors?.size?.let { it > 1 } == true
            val fade = when {
                gradient && id == R.id.pulse_minute_pill -> 1
                gradient && id == R.id.weather_pulse_pill -> -1
                else -> 0
            }
            val color = if (fade != 0) context.getColor(R.color.widget_button_bg)
                else shape.color?.defaultColor ?: return@mapNotNull null
            val radius = when {
                fade == 1 -> context.resources.getDimension(android.R.dimen.system_app_widget_inner_radius) * minOf(sx, sy)
                fade == -1 || shape.shape == GradientDrawable.OVAL -> rect.height() / 2f
                else -> shape.cornerRadius * minOf(sx, sy)
            }.coerceIn(0f, minOf(rect.width(), rect.height()) / 2f)
            Panel(id, rect, radius, color and 0xffffff, fade)
        }
    }

    internal data class Ink(val view: View, val original: Int, val selected: Int)

    private fun inkIds(panel: Int): IntArray = when (panel) {
        R.id.pulse_minute_pill -> intArrayOf(R.id.pulse_minute)
        R.id.weather_pulse_pill -> intArrayOf(R.id.weather_pulse_icon)
        R.id.search_ai -> intArrayOf(R.id.search_ai)
        R.id.search_pill_content -> intArrayOf(R.id.search_google,R.id.search_magnifier,R.id.search_field)
        R.id.focus_extra_1 -> intArrayOf(R.id.focus_extra_1_label,R.id.focus_extra_1_price,
            R.id.focus_extra_1_label_ink,R.id.focus_extra_1_price_ink)
        R.id.focus_extra_2 -> intArrayOf(R.id.focus_extra_2_label,R.id.focus_extra_2_price,
            R.id.focus_extra_2_label_ink,R.id.focus_extra_2_price_ink)
        R.id.analog_date -> intArrayOf(R.id.analog_date,R.id.analog_date_ink)
        R.id.disc_window -> intArrayOf(R.id.disc_window)
        else -> intArrayOf(panel)
    }

    private fun inkColor(view: View): Int? = when (view) {
        is TextView -> view.currentTextColor
        is ImageView -> view.imageTintList?.defaultColor
        else -> null
    }?.takeIf { Color.alpha(it) > 0 }

    /** Glass has one consistent light Monet palette, independent of wallpaper brightness. */
    internal fun inks(context: Context, face: View, panels: List<Panel>): List<Ink> {
        val light = context.getColor(android.R.color.system_neutral1_50)
        val accent = context.getColor(android.R.color.system_accent1_100)
        return panels.flatMap { p ->
            inkIds(p.id).asIterable().mapNotNull { id ->
                val v = face.findViewById<View>(id) ?: return@mapNotNull null
                val original = inkColor(v) ?: return@mapNotNull null
                Ink(v, original, if (id == R.id.search_google || id == R.id.search_ai ||
                    id == R.id.search_magnifier || id == R.id.weather_pulse_icon) accent else light)
            }
        }.distinctBy { it.view.id }
    }

    private fun setInk(views: RemoteViews, view: View, color: Int) {
        when (view) {
            is TextView -> views.setTextColor(view.id,color)
            is ImageView -> views.setColorStateList(view.id,"setImageTintList",ColorStateList.valueOf(color))
        }
    }

    fun restoreInk(context: Context, views: RemoteViews, panelIds: IntArray) {
        // Fresh inflation gives the current Material palette, not a recycled host's tint.
        val root = views.apply(context,FrameLayout(context))
        for (id in panelIds.flatMap { inkIds(it).toList() }.distinct()) {
            val view = root.findViewById<View>(id) ?: continue
            val color = inkColor(view) ?: continue
            setInk(views,view,color)
        }
    }

    private fun path(p: Panel): Path {
        val l = if (p.fade == -1) 0f else p.radius
        val r = if (p.fade == 1) 0f else p.radius
        return Path().apply { addRoundRect(p.rect, floatArrayOf(l,l,r,r,r,r,l,l), Path.Direction.CW) }
    }

    /** Two local box-blur passes on a reduced copy of the parent, no displacement. */
    private fun softened(base: Bitmap): Bitmap {
        val w = (base.width / 4).coerceAtLeast(1)
        val h = (base.height / 4).coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(base, w, h, true)
        var pixels = IntArray(w*h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== base) scaled.recycle()
        repeat(2) {
            val src = pixels
            pixels = IntArray(w*h) { i ->
                val x = i % w; val y = i / w
                var red = 0; var green = 0; var blue = 0; var count = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val c = src[(y+dy).coerceIn(0,h-1)*w+(x+dx).coerceIn(0,w-1)]
                    if (Color.alpha(c) > 0) {
                        red += Color.red(c); green += Color.green(c); blue += Color.blue(c); count++
                    }
                }
                if (count == 0) Color.TRANSPARENT else Color.rgb(red/count,green/count,blue/count)
            }
        }
        return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
    }

    @Synchronized fun compose(base: Bitmap, width: Int, height: Int, panels: List<Panel>, soften: Boolean = true): Bitmap {
        val key = Key(width,height,panels,soften)
        val entries = cache.getOrPut(base) { LinkedHashMap() }
        entries[key]?.let { return it }
        val parent = Bitmap.createScaledBitmap(base,width,height,true)
        if (panels.isEmpty()) return parent
        val soft = if (soften) softened(parent) else null
        val result = parent.copy(Bitmap.Config.ARGB_8888,true)
        val canvas = Canvas(result)
        val shader = soft?.let { texture ->
            BitmapShader(texture,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setScale(width.toFloat()/texture.width,height.toFloat()/texture.height) })
            }
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (panel in panels) {
            val rect = panel.rect
            val outline = path(panel)
            val save = canvas.saveLayer(rect,null)
            paint.style = Paint.Style.FILL
            if (shader != null) {
                paint.shader = shader
                paint.alpha = 255
                canvas.drawPath(outline,paint)
                paint.shader = null
            }
            paint.color = (TINT_ALPHA shl 24) or panel.tint
            canvas.drawPath(outline,paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f.coerceAtMost(rect.height()/8f)
            paint.shader = LinearGradient(rect.left,rect.top,rect.right,rect.bottom,
                intArrayOf(0x66ffffff,0x0affffff,0x0affffff,0x55ffffff),
                floatArrayOf(0f,.45f,.55f,1f),Shader.TileMode.CLAMP)
            paint.alpha = 255
            canvas.drawPath(outline,paint)
            paint.style = Paint.Style.FILL
            paint.shader = null
            if (panel.fade != 0) {
                paint.shader = LinearGradient(rect.left,0f,rect.right,0f,
                    if (panel.fade == 1) Color.WHITE else Color.TRANSPARENT,
                    if (panel.fade == 1) Color.TRANSPARENT else Color.WHITE,Shader.TileMode.CLAMP)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                canvas.drawRect(rect,paint)
                paint.xfermode = null
                paint.shader = null
            }
            canvas.restoreToCount(save)
        }
        soft?.recycle()
        if (parent !== base) parent.recycle()
        if (entries.size >= 4) entries.remove(entries.keys.first())
        entries[key] = result
        return result
    }

    /** Disc readout is above spinning digits, so it needs an opaque local patch. */
    fun readout(image: Bitmap, panel: Panel): Bitmap {
        val rect = panel.rect
        val w = rect.width().roundToInt().coerceAtLeast(1)
        val h = rect.height().roundToInt().coerceAtLeast(1)
        val result = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val c = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(image,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setTranslate(-rect.left,-rect.top) })
            }
        }
        c.drawRoundRect(RectF(0f,0f,w.toFloat(),h.toFloat()),panel.radius,panel.radius,paint)
        return result
    }

    fun apply(context: Context, views: RemoteViews, backgroundId: Int, frame: Bitmap,
              widthDp: Float, heightDp: Float, variants: Int, excluded: Set<Int> = emptySet()) {
        val density = context.resources.displayMetrics.density
        val root = views.apply(context, FrameLayout(context))
        val w = (widthDp*density).roundToInt().coerceAtLeast(1)
        val h = (heightDp*density).roundToInt().coerceAtLeast(1)
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY))
        root.layout(0,0,w,h)
        val face = root.findViewById<View>(backgroundId)
        if (face == null) { views.setImageViewBitmap(R.id.glass_texture,frame); return }
        val budget = WidgetRaster.perImage(context,variants,4)
        val scale = sqrt((budget.toDouble()/(frame.width.toDouble()*frame.height)).coerceAtMost(1.0))
        val width = (frame.width*scale).roundToInt().coerceAtLeast(1)
        val height = (frame.height*scale).roundToInt().coerceAtLeast(1)
        val panels = collect(context,face,width,height,excluded)
        val image = compose(frame,width,height,panels)
        views.setImageViewBitmap(R.id.glass_texture,image)
        GlassPalette.apply(context,views,root,WidgetAppearance.glassTone(context))
        for (panelId in excluded) views.setColorStateList(panelId,"setBackgroundTintList",android.R.color.transparent)
        for (p in panels) {
            views.setColorStateList(p.id,"setBackgroundTintList",android.R.color.transparent)
            if (p.id == R.id.disc_window) {
                views.setImageViewBitmap(R.id.glass_disc_window,readout(image,p))
                views.setViewVisibility(R.id.glass_disc_window,View.VISIBLE)
            }
        }
    }
}
