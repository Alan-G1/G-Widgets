package com.marketwidget.rates

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

internal object WeatherWidgets {
    private const val PERIODIC = "g-weather-periodic"
    const val ACTION_REFRESH = "com.marketwidget.rates.WEATHER_REFRESH"
    val lock = Any()
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
    fun prefs(context: Context, id: Int) = context.getSharedPreferences("g_weather_" + id, Context.MODE_PRIVATE)
    fun city(context: Context, id: Int): WeatherCity? {
        val p = prefs(context, id)
        val label = p.getString("city", null) ?: return null
        val lat = p.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = p.getString("lon", null)?.toDoubleOrNull() ?: return null
        return WeatherCity(label, lat, lon, p.getString("city_name", null) ?: label.substringBefore(',').trim())
    }
    internal fun invalidateReading(edit: android.content.SharedPreferences.Editor) = edit
        .remove("temp").remove("temp_celsius").remove("weather_code").remove("is_day").remove("updated")
        .remove("failed").remove("condition").remove("forecast").remove("retry_after").remove("failure_kind")
        .putString("revision", java.util.UUID.randomUUID().toString())

    // Assign a revision to a configured legacy widget without clearing cached readings.
    internal fun ensureRevision(p: android.content.SharedPreferences): String =
        synchronized(lock) {
            p.getString("revision", null) ?: java.util.UUID.randomUUID().toString().also {
                p.edit().putString("revision", it).apply()
            }
        }

    fun style(context: Context, id: Int): WeatherStyle =
        WeatherStyle.fromKey(prefs(context, id).getString("style", null))

    fun saveConfig(context: Context, id: Int, city: WeatherCity, source: WeatherSource?,
                   style: WeatherStyle = style(context, id)): Boolean = synchronized(lock) {
        val oldCity = city(context, id)
        val oldSource = WeatherSourceSettings.effective(context, id)
        val effective = source ?: WeatherSourceSettings.default(context)
        val p = prefs(context, id)
        val edit = p.edit().putString("city", city.label).putString("city_name", city.name)
            .putString("lat", city.latitude.toString()).putString("lon", city.longitude.toString())
            .putString("style", style.key)
        if (source == null) edit.remove("model_override") else edit.putString("model_override", source.apiModel)
        val changed = oldCity != city || oldSource != effective
        if (changed) invalidateReading(edit)
        else if (p.getString("revision", null) == null) edit.putString("revision", java.util.UUID.randomUUID().toString())
        val needsFetch = changed || p.getLong("updated", 0L) == 0L
        edit.apply()
        needsFetch
    }
    /** Snapshot before writing to support overlapping old/new IDs. Old workers
     * must not publish into a restored instance: each destination gets a new revision. */
    fun restore(context: Context, oldIds: IntArray, newIds: IntArray) = synchronized(lock) {
        val mappings = oldIds.zip(newIds)
        val snapshots = mappings.map { (old, _) -> prefs(context, old).all.toMap() }
        val destinationIds = mappings.map { it.second }.toSet()
        mappings.map { it.first }.filterNot { it in destinationIds }.distinct().forEach {
            prefs(context, it).edit().clear().apply()
        }
        mappings.zip(snapshots).forEach { (mapping, snapshot) ->
            val editor = prefs(context, mapping.second).edit().clear()
            for ((key, value) in snapshot) {
                when (value) {
                    is String -> editor.putString(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
            if (snapshot.isNotEmpty()) editor.putString("revision", java.util.UUID.randomUUID().toString())
            editor.apply()
        }
    }

    fun render(context: Context, id: Int, options: Bundle? = null) = synchronized(lock) {
        AppWidgetManager.getInstance(context).updateAppWidget(id, buildViews(context, id, options))
    }

    /** The appearance editor uses the same cached weather rendering without publishing. */
    internal fun buildViews(context: Context, id: Int, options: Bundle? = null): RemoteViews = synchronized(lock) {
        val p = prefs(context, id)
        val city = city(context, id)
        val time = p.getLong("updated", 0L)
        val stale = WeatherRefreshPolicy.stale(time, System.currentTimeMillis())
        val firstFetchFailed = city != null && time == 0L && p.getBoolean("failed", false)
        val code = p.getInt("weather_code", WeatherApi.legacyCode(p.getString("condition", null)))
        val kind = WeatherApi.iconKind(code, p.getBoolean("is_day", true))
        val icon = when (kind) {
            "sun" -> R.drawable.weather_sun
            "moon" -> R.drawable.weather_moon
            "partly" -> R.drawable.weather_partly
            "partly_night" -> R.drawable.weather_partly_night
            "cloud" -> R.drawable.weather_cloud
            "fog" -> R.drawable.weather_fog
            "drizzle" -> R.drawable.weather_drizzle
            "rain" -> R.drawable.weather_rain
            "snow" -> R.drawable.weather_snow
            "sleet" -> R.drawable.weather_sleet
            "thunder" -> R.drawable.weather_thunder
            else -> R.drawable.weather_unknown
        }
        val unit = WeatherSourceSettings.temperature(context)
        val raw = p.getString("temp_celsius", null)
        val legacy = p.getString("temp", null)
        val temperature = unit.format(raw, legacy)
        val accessibleTemperature = unit.format(raw, legacy, explicitUnit = true)
        // A separate indicator avoids shrinking the temperature or icon.
        val displayed = temperature
        val manager = AppWidgetManager.getInstance(context)
        val fallback = SizeF(140f, 100f)
        val hostOptions = options ?: manager.getAppWidgetOptions(id)
        val variants = AdaptiveWidgetViews.sizes(hostOptions, fallback).size
        val selectedStyle = style(context, id)
        AdaptiveWidgetViews.build(hostOptions, fallback) { size ->
            if (selectedStyle != WeatherStyle.CLASSIC) {
                val pulse = WeatherPulseViews.views(context, size.width, size.height, displayed, icon, variants, unit, edge = selectedStyle == WeatherStyle.PULSE_II, id = id)
                val configure = Intent(context, WeatherConfigActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                pulse.setOnClickPendingIntent(R.id.weather_pulse_pill, PendingIntent.getActivity(context, id, configure,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                val openWeather = WidgetActionActivity.pending(context, id, WidgetActionActivity.WEATHER)
                pulse.setOnClickPendingIntent(R.id.weather_pulse_temp_box, openWeather)
                pulse.setOnClickPendingIntent(R.id.weather_pulse_temp, openWeather)
                val condition = context.getString(WeatherApi.weatherDescription(code))
                val reading = if (stale) context.getString(R.string.widget_stale_reading, accessibleTemperature)
                    else accessibleTemperature
                pulse.setContentDescription(R.id.weather_pulse_pill, context.getString(R.string.weather_pulse_configure,
                    city?.name ?: context.getString(R.string.weather_choose_city), condition))
                pulse.setContentDescription(R.id.weather_pulse_temp, context.getString(R.string.weather_reading_description,
                    condition, reading, context.getString(R.string.widget_action_weather)))
                applyFreshnessIndicator(context, pulse, id, stale, firstFetchFailed)
                WidgetAppearance.apply(context, pulse, android.R.id.background, id)
                GlassPresentation.finish(context, pulse, id, size.width, size.height, variants)
                return@build pulse
            }
            val face = ClassicWidgetViews.face(size)
            val metrics = WidgetSizing.weather(face.width, face.height, unit, context.resources.configuration.fontScale)
            val views = ClassicWidgetViews.weather(context, face, metrics, id)
            views.setTextViewText(R.id.weather_city, city?.name ?: context.getString(R.string.weather_choose_city))
            views.setTextViewText(R.id.weather_temp, displayed)
            views.setImageViewResource(R.id.weather_icon, icon)
            val condition = context.getString(WeatherApi.weatherDescription(code))
            val reading = if (stale) context.getString(R.string.widget_stale_reading, accessibleTemperature)
                else accessibleTemperature
            views.setContentDescription(R.id.weather_icon, condition)
            views.setContentDescription(R.id.weather_reading, context.getString(R.string.weather_reading_description,
                condition, reading, context.getString(R.string.widget_action_weather)))
            val configure = Intent(context, WeatherConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            views.setOnClickPendingIntent(R.id.weather_city, PendingIntent.getActivity(context, id, configure,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val openWeather = WidgetActionActivity.pending(context, id, WidgetActionActivity.WEATHER)
            views.setOnClickPendingIntent(R.id.weather_reading, openWeather)
            views.setOnClickPendingIntent(R.id.weather_icon, openWeather)
            views.setOnClickPendingIntent(R.id.weather_temp, openWeather)
            applyFreshnessIndicator(context, views, id, stale, firstFetchFailed)
            WidgetAppearance.apply(context, views, android.R.id.background, id)
            WidgetTypography.apply(context, views, (face.width - 20f).coerceAtLeast(24f),
                variants = variants, imageCount = 2).also {
                GlassPresentation.finish(context,it,id,size.width,size.height,variants)
            }
        }
    }
    private fun applyFreshnessIndicator(context: Context, views: RemoteViews, id: Int, stale: Boolean, firstFetchFailed: Boolean) {
        views.setViewVisibility(R.id.weather_stale_indicator,
            if (stale || firstFetchFailed) android.view.View.VISIBLE else android.view.View.GONE)
        views.setImageViewResource(R.id.weather_stale_indicator,
            if (firstFetchFailed) R.drawable.ic_refresh else R.drawable.weather_stale_clock)
        views.setContentDescription(R.id.weather_stale_indicator,
            context.getString(if (firstFetchFailed) R.string.weather_retry_first else R.string.weather_stale_refresh))
        val intent = Intent(context, WeatherWidgetProvider::class.java).setAction(ACTION_REFRESH)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        views.setOnClickPendingIntent(R.id.weather_stale_indicator, PendingIntent.getBroadcast(context, id, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun due(context: Context, id: Int): Boolean {
        if (city(context, id) == null) return false
        val p = prefs(context, id)
        return WeatherRefreshPolicy.due(p.getLong("updated", 0), p.getBoolean("failed", false),
            p.getLong("retry_after", 0), System.currentTimeMillis())
    }

    fun refreshIfDue(context: Context, id: Int) {
        if (id in ids(context) && due(context, id)) refresh(context)
    }

    fun refreshIfAnyDue(context: Context, ids: IntArray) {
        if (ids.any { due(context, it) }) refresh(context)
    }

    private fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun schedule(context: Context) {
        if (ids(context).isEmpty()) return
        val request = PeriodicWorkRequestBuilder<WeatherWorker>(30, TimeUnit.MINUTES)
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WeatherRefreshPolicy.RETRY_DELAY, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
    fun refresh(context: Context, replace: Boolean = false) {
        if (ids(context).isEmpty()) return
        val request = OneTimeWorkRequestBuilder<WeatherWorker>()
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WeatherRefreshPolicy.RETRY_DELAY, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("g-weather-manual", if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }
    fun manualRefresh(context: Context, id: Int = AppWidgetManager.INVALID_APPWIDGET_ID) {
        val active = ids(context)
        if (active.isEmpty()) return
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID && (id !in active || city(context, id) == null)) return
        val request = OneTimeWorkRequestBuilder<WeatherWorker>()
            .setInputData(Data.Builder().putBoolean(WeatherWorker.INPUT_MANUAL, true)
                .putInt(WeatherWorker.INPUT_MANUAL_WIDGET, id).build())
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, WeatherRefreshPolicy.RETRY_DELAY, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("g-weather-user-$id", ExistingWorkPolicy.REPLACE, request)
    }
    fun cancelManual(context: Context, id: Int) {
        WorkManager.getInstance(context).cancelUniqueWork("g-weather-user-$id")
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork("g-weather-manual")
        cancelManual(context, AppWidgetManager.INVALID_APPWIDGET_ID)
    }
}

class WeatherWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { WeatherWidgets.render(context, it) }
        WeatherWidgets.schedule(context)
        WeatherWidgets.refreshIfAnyDue(context, ids)
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        // Render only the cache: dragging a resize handle must not call the weather API.
        WeatherWidgets.render(context, id, newOptions ?: manager.getAppWidgetOptions(id))
    }
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == WeatherWidgets.ACTION_REFRESH) {
            WeatherWidgets.manualRefresh(context, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID))
        } else if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val ids = WeatherWidgets.ids(context)
            if (ids.isNotEmpty()) onUpdate(context, AppWidgetManager.getInstance(context), ids)
        }
    }
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetTapApp.restore(context, oldIds, newIds)
        WidgetAppearance.restore(context, oldIds, newIds)
        WeatherWidgets.restore(context, oldIds, newIds)
        val manager = AppWidgetManager.getInstance(context)
        for (id in newIds) {
            manager.updateAppWidgetOptions(id, Bundle().apply {
                putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true)
            })
        }
        super.onRestored(context, oldIds, newIds)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetTapApp.delete(context, ids)
        WidgetAppearance.delete(context, ids)
        synchronized(WeatherWidgets.lock) { ids.forEach { WeatherWidgets.prefs(context, it).edit().clear().apply() } }
        ids.forEach { WeatherWidgets.cancelManual(context, it) }
        super.onDeleted(context, ids)
    }
    override fun onDisabled(context: Context) {
        WeatherWidgets.cancel(context)
        super.onDisabled(context)
    }
}
