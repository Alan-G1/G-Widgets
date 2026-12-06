package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.RemoteViews

object WidgetPreviews {
    @JvmStatic fun publish(context: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val manager = AppWidgetManager.getInstance(context)
        val prefs = context.getSharedPreferences("widget_preview_state", Context.MODE_PRIVATE)
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        val language = context.getString(R.string.app_content_language)
        val items = listOf(
            RatesWidgetProvider::class.java to R.layout.widget_rates_preview,
            FocusWidgetProvider::class.java to R.layout.widget_focus_preview,
            ClockWidgetProvider::class.java to R.layout.widget_clock_preview,
            AnalogClockWidgetProvider::class.java to R.layout.widget_analog_preview,
            DiscsWidgetProvider::class.java to R.layout.widget_discs_preview,
            WeatherWidgetProvider::class.java to R.layout.widget_weather_preview,
            SearchClassicProvider::class.java to R.layout.widget_search_classic,
            SearchPlusProvider::class.java to R.layout.widget_search_plus
        )
        items.forEach { (provider, layout) ->
            val key = provider.name
            if (prefs.getLong(key, -1) != version || prefs.getString("$key.language", null) != language) {
                try {
                    if (manager.setWidgetPreview(ComponentName(context, provider),
                            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                            if (provider == DiscsWidgetProvider::class.java)
                                AnalogClockViews.views(context, AnalogFace.DISCS, 120f,
                                    frame = DiscFrame(context, java.time.LocalTime.of(12, 34)))
                            else if (provider == FocusWidgetProvider::class.java)
                                FocusRenderer.build(context, FocusWidgets.fallback, FocusConfig(), sample = true)
                            else RemoteViews(context.packageName, layout))) {
                        prefs.edit().putLong(key, version).putString("$key.language", language).apply()
                    }
                } catch (_: RuntimeException) {
                    // Android 12+ XML preview remains available when the launcher rejects generated previews.
                }
            }
        }
    }
}
