package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.ColorStateList
import android.widget.RemoteViews

/** Background only. Keep foreground ink and all accent pills unchanged. */
internal object WidgetAppearance {
    private const val DEFAULT = "default_transparency"
    private const val STEP = 5
    internal fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences("widget_appearance", Context.MODE_PRIVATE)
    private fun key(id: Int) = "widget_$id"
    private fun styleKey(id: Int?) = if (id == null) "default_style" else "style_$id"
    private fun blurKey(id: Int?) = if (id == null) "default_blur" else "blur_$id"
    enum class Style { MATERIAL, GLASS }
    fun glassTone(context: Context): GlassPalette.Tone =
        GlassPalette.Tone.entries.firstOrNull { it.name == prefs(context).getString("glass_tone",null) } ?: GlassPalette.Tone.LIGHT
    fun saveGlassTone(context: Context, tone: GlassPalette.Tone) {
        prefs(context).edit().putString("glass_tone",tone.name).apply()
    }
    fun glassTint(context: Context): Int = GlassTint.normalize(prefs(context).getInt("glass_tint", 0))
    fun saveGlassTint(context: Context, percent: Int) {
        prefs(context).edit().putInt("glass_tint", GlassTint.normalize(percent)).apply()
    }
    fun styleOverride(context: Context, id: Int): Style? = prefs(context).getString(styleKey(id), null)?.let { value -> Style.entries.firstOrNull { it.name == value } }
    fun style(context: Context, id: Int? = null): Style = id?.let { styleOverride(context, it) } ?: Style.entries.firstOrNull { it.name == prefs(context).getString(styleKey(null), null) } ?: Style.MATERIAL
    fun isGlass(context: Context, id: Int) = style(context, id) == Style.GLASS
    fun blurOverride(context: Context, id: Int): Int? = prefs(context).let { if (it.contains(blurKey(id))) GlassBlurSettings.normalize(it.getInt(blurKey(id), 4)) else null }
    fun blur(context: Context, id: Int? = null): Int = id?.let { blurOverride(context, it) } ?: GlassBlurSettings.normalize(prefs(context).getInt(blurKey(null), GlassBlurSettings.get(context)))
    fun saveStyle(context: Context, id: Int?, style: Style, blurSteps: Int) { prefs(context).edit().putString(styleKey(id), style.name).putInt(blurKey(id), GlassBlurSettings.normalize(blurSteps)).apply() }
    fun inheritStyle(context: Context, id: Int) { prefs(context).edit().remove(styleKey(id)).remove(blurKey(id)).apply() }
    private val colors = intArrayOf(0,
        R.color.widget_transparency_5,
        R.color.widget_transparency_10,
        R.color.widget_transparency_15,
        R.color.widget_transparency_20,
        R.color.widget_transparency_25,
        R.color.widget_transparency_30,
        R.color.widget_transparency_35,
        R.color.widget_transparency_40,
        R.color.widget_transparency_45,
        R.color.widget_transparency_50,
        R.color.widget_transparency_55,
        R.color.widget_transparency_60,
        R.color.widget_transparency_65,
        R.color.widget_transparency_70,
        R.color.widget_transparency_75,
        R.color.widget_transparency_80,
        R.color.widget_transparency_85,
        R.color.widget_transparency_90,
        R.color.widget_transparency_95,
        R.color.widget_transparency_100
    )

    fun normalize(value: Int): Int = ((value.coerceIn(0, 100) + STEP / 2) / STEP) * STEP
    fun default(context: Context): Int = normalize(prefs(context).getInt(DEFAULT, 0))
    fun override(context: Context, id: Int): Int? = prefs(context).let {
        if (it.contains(key(id))) normalize(it.getInt(key(id), 0)) else null
    }
    fun effective(context: Context, id: Int? = null): Int =
        id?.let { override(context, it) } ?: default(context)

    fun saveDefault(context: Context, value: Int) {
        prefs(context).edit().putInt(DEFAULT, normalize(value)).apply()
    }
    fun saveOverride(context: Context, id: Int, value: Int?) {
        val edit = prefs(context).edit()
        if (value == null) edit.remove(key(id)) else edit.putInt(key(id), normalize(value))
        edit.apply()
    }
    fun delete(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        var removedFrame = false
        ids.forEach {
            edit.remove(key(it)).remove(styleKey(it)).remove(blurKey(it))
            if (ClockGlass.frames.remove(it) != null) removedFrame = true
        }
        if (removedFrame) GlassBitmapCache.shared.clear()
        ClockGlass.clearPreview(ids)
        edit.apply()
    }
    fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
        val values = oldIds.map { override(context, it) }
        val styles = oldIds.map { styleOverride(context, it) }
        val blurs = oldIds.map { blurOverride(context, it) }
        val edit = prefs(context).edit()
        oldIds.filter { it !in newIds }.forEach { edit.remove(key(it)).remove(styleKey(it)).remove(blurKey(it)) }
        // Capture geometry belongs to the old instance, never to a remapped ID.
        var removedFrame = false
        (oldIds + newIds).distinct().forEach { if (ClockGlass.frames.remove(it) != null) removedFrame = true }
        if (removedFrame) GlassBitmapCache.shared.clear()
        ClockGlass.clearPreview(oldIds + newIds)
        newIds.zip(styles).forEach { (id, value) -> if (value == null) edit.remove(styleKey(id)) else edit.putString(styleKey(id), value.name) }
        newIds.zip(blurs).forEach { (id, value) -> if (value == null) edit.remove(blurKey(id)) else edit.putInt(blurKey(id), value) }
        newIds.zip(values).forEach { (id, value) ->
            if (value == null) edit.remove(key(id)) else edit.putInt(key(id), value)
        }
        edit.apply()
    }

    fun colorResource(transparency: Int): Int = colors[normalize(transparency) / STEP]
    fun tint(context: Context, transparency: Int): ColorStateList? =
        colorResource(transparency).takeIf { it != 0 }?.let { context.getColorStateList(it) }

    fun apply(context: Context, views: RemoteViews, backgroundId: Int, id: Int) {
        if (GlassPresentation.apply(context, views, backgroundId, id)) return
        // Resource-based RemoteViews tint resolves Monet and night resources on the host.
        // Resource 0 clears an earlier tint when returning to an opaque background.
        views.setColorStateList(backgroundId, "setBackgroundTintList", colorResource(effective(context, id)))
    }

    data class Target(val id: Int, val provider: String, val title: Int, val detail: String)
    private val providers = listOf(
            RatesWidgetProvider::class.java to R.string.widget_name,
            FocusWidgetProvider::class.java to R.string.focus_name,
            ClockWidgetProvider::class.java to R.string.clock_widget_name,
            DiscsWidgetProvider::class.java to R.string.discs_widget_name,
            AnalogClockWidgetProvider::class.java to R.string.analog_clock_name,
            WeatherWidgetProvider::class.java to R.string.weather_widget_name,
            SearchClassicProvider::class.java to R.string.search_classic_name,
            SearchPlusProvider::class.java to R.string.search_name
        )
    fun targets(context: Context): List<Target> {
        val manager = AppWidgetManager.getInstance(context)
        return providers.flatMap { (provider, title) ->
            manager.getAppWidgetIds(ComponentName(context, provider)).sorted().map { id ->
                val detail = when (provider) {
                    RatesWidgetProvider::class.java -> RatesPreferences.visible(context, id).joinToString(" · ") { it.name }
                    FocusWidgetProvider::class.java -> FocusWidgets.config(context, id).primary.pair
                    ClockWidgetProvider::class.java -> when (AnalogClockViews.face(context, id)) {
                        AnalogFace.PULSE_II -> context.getString(R.string.clock_plus_ii)
                        AnalogFace.PULSE -> context.getString(R.string.pulse_widget_name)
                        AnalogFace.DISCS -> context.getString(R.string.analog_face_discs)
                        else -> context.getString(R.string.clock_face_classic)
                    }
                    DiscsWidgetProvider::class.java -> context.getString(R.string.analog_face_discs)
                    AnalogClockWidgetProvider::class.java -> context.getString(AnalogClockViews.face(context, id).label)
                    SearchClassicProvider::class.java -> context.getString(R.string.search_google)
                    SearchPlusProvider::class.java -> if (SearchWidgets.isPlus(context, id)) SearchWidgets.style(context, id).label + " · " + SearchWidgets.selected(context, id).nameFor(context) else SearchStyle.CLASSIC.label
                    else -> listOfNotNull(WeatherWidgets.city(context, id)?.name,
                        context.getString(WeatherWidgets.style(context, id).labelId)).joinToString(" · ")
                }
                Target(id, provider.name, title, detail)
            }
        }
    }

    private fun installed(context: Context, manager: AppWidgetManager): List<Pair<Int, String>> =
        providers.flatMap { (provider, _) ->
            manager.getAppWidgetIds(ComponentName(context, provider)).sorted().map { it to provider.name }
        }

    fun installedIds(context: Context): List<Int> =
        installed(context, AppWidgetManager.getInstance(context)).map { it.first }

    fun glassIds(context: Context): List<Int> = installedIds(context).filter { isGlass(context, it) }

    /** Re-render cached widgets only; an appearance change never schedules network work. */
    fun refresh(context: Context, id: Int? = null, includeOverrides: Boolean = false) {
        val manager = AppWidgetManager.getInstance(context)
        // A single-widget redraw needs only its own provider. Do not construct
        // settings-screen labels (or read unrelated asset/city preferences).
        val selected = if (id == null) installed(context, manager) else {
            val provider = manager.getAppWidgetInfo(id)?.provider
            if (provider != null && provider.packageName == context.packageName) listOf(id to provider.className)
            else emptyList()
        }
        for ((widgetId, provider) in selected) {
            if (id == null && !includeOverrides && override(context, widgetId) != null) continue
            val options = manager.getAppWidgetOptions(widgetId)
            when (provider) {
                RatesWidgetProvider::class.java.name -> WidgetRenderer.update(context, manager, intArrayOf(widgetId))
                FocusWidgetProvider::class.java.name -> FocusWidgets.render(context, widgetId, options)
                ClockWidgetProvider::class.java.name -> ClockWidgetProvider().render(context, manager, widgetId, options)
                DiscsWidgetProvider::class.java.name -> AnalogClockViews.render(context, manager, widgetId, options,
                    forcedFace = AnalogFace.DISCS)
                AnalogClockWidgetProvider::class.java.name -> AnalogClockViews.render(context, manager, widgetId, options)
                WeatherWidgetProvider::class.java.name -> WeatherWidgets.render(context, widgetId, options)
                SearchClassicProvider::class.java.name -> SearchWidgets.render(context, manager, widgetId, false, options)
                SearchPlusProvider::class.java.name -> SearchWidgets.render(context, manager, widgetId, true, options)
            }
        }
    }
}
