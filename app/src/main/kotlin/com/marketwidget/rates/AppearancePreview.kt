package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews

/** Use the same widget views and local cache, never publish or fetch data for a preview. */
internal object AppearancePreview {
    data class Rendered(val view: View, val background: View, val size: SizeF, val layout: Int)

    fun size(context: Context, target: WidgetAppearance.Target?): SizeF {
        val fallback = when (target?.provider) {
            SearchClassicProvider::class.java.name, SearchPlusProvider::class.java.name -> SearchWidgets.fallback
            RatesWidgetProvider::class.java.name -> SizeF(210f, 300f)
            FocusWidgetProvider::class.java.name -> FocusWidgets.fallback
            DiscsWidgetProvider::class.java.name, AnalogClockWidgetProvider::class.java.name -> SizeF(120f, 120f)
            else -> SizeF(140f, 100f)
        }
        if (target == null) return fallback
        val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(target.id)
        val sizes = AdaptiveWidgetViews.sizes(options, fallback)
        return if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            sizes.maxByOrNull { it.width / it.height } ?: fallback
        else sizes.minByOrNull { it.width / it.height } ?: fallback
    }

    internal fun views(context: Context, target: WidgetAppearance.Target?, size: SizeF): Pair<RemoteViews, Int> {
        val id = target?.id
        return when (target?.provider) {
            SearchClassicProvider::class.java.name -> SearchWidgets.views(context, false, id, size) to android.R.id.background
            SearchPlusProvider::class.java.name -> SearchWidgets.views(context, SearchWidgets.isPlus(context, requireNotNull(id)), id, size) to android.R.id.background
            RatesWidgetProvider::class.java.name ->
                WidgetRenderer.build(context, listOf(size), id) to android.R.id.background
            FocusWidgetProvider::class.java.name -> FocusRenderer.build(context, size,
                FocusWidgets.config(context, requireNotNull(id)), id) to android.R.id.background
            WeatherWidgetProvider::class.java.name -> {
                val options = Bundle().apply {
                    putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(size))
                }
                WeatherWidgets.buildViews(context, requireNotNull(id), options) to android.R.id.background
            }
            DiscsWidgetProvider::class.java.name ->
                AnalogClockViews.views(context, AnalogFace.DISCS, AnalogClockViews.side(size.width, size.height)) to R.id.analog_face
            AnalogClockWidgetProvider::class.java.name -> {
                val face = AnalogClockViews.face(context, requireNotNull(id)).let {
                    if (it.isPulse) AnalogFace.NUMBERS else it
                }
                AnalogClockViews.views(context, face, AnalogClockViews.side(size.width, size.height)) to R.id.analog_face
            }
            else -> {
                when (id?.let { AnalogClockViews.face(context, it) }) {
                    AnalogFace.PULSE_II -> PulseViews.live(context, size.width, size.height, equalDigits = true) to android.R.id.background
                    AnalogFace.PULSE -> PulseViews.live(context, size.width, size.height) to android.R.id.background
                    AnalogFace.DISCS -> AnalogClockViews.views(context, AnalogFace.DISCS,
                        AnalogClockViews.side(size.width, size.height)) to R.id.analog_face
                    else -> {
                        val face = ClassicWidgetViews.face(size)
                        val metrics = WidgetSizing.clock(face.width, face.height, context.resources.configuration.fontScale)
                        val views = ClassicWidgetViews.clock(context, face, metrics)
                        WidgetTypography.apply(context, views, (face.width - 20f).coerceAtLeast(24f),
                            preview = true, imageCount = 3) to android.R.id.background
                    }
                }
            }
        }
    }

    fun create(context: Context, target: WidgetAppearance.Target?, parent: FrameLayout): Rendered {
        val size = size(context, target)
        val (views, backgroundId) = GlassPresentation.materialPreview { views(context, target, size) }
        val root = views.apply(context, parent)
        // The preview is read-only. Pending intents in the reused renderer must not run.
        fun makeInert(view: View) {
            view.setOnClickListener(null)
            view.setOnLongClickListener(null)
            view.isClickable = false
            view.isLongClickable = false
            view.isFocusable = false
            if (view is ViewGroup) {
                view.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                for (i in 0 until view.childCount) makeInert(view.getChildAt(i))
            }
        }
        makeInert(root)
        root.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        return Rendered(root, requireNotNull(root.findViewById<View>(backgroundId)), size, views.layoutId)
    }
}
