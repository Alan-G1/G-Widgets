package com.marketwidget.rates

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.widget.Toast

/**
 * User-initiated widget shortcuts. An explicit, immutable activity PendingIntent
 * keeps routing internal and lets the current app availability determine the fallback.
 * No alarm or calendar data permissions are necessary.
 */
class WidgetActionActivity : Activity() {
    companion object {
        const val CLOCK = "com.marketwidget.rates.OPEN_CLOCK"
        const val CALENDAR = "com.marketwidget.rates.OPEN_CALENDAR"
        const val WEATHER = "com.marketwidget.rates.OPEN_WEATHER"
        const val SEARCH_GOOGLE = "com.marketwidget.rates.SEARCH_GOOGLE"
        const val SEARCH_FIELD = "com.marketwidget.rates.SEARCH_FIELD"
        const val SEARCH_LENS = "com.marketwidget.rates.SEARCH_LENS"
        const val SEARCH_AI = "com.marketwidget.rates.SEARCH_AI"

        internal fun pending(context: Context, widgetId: Int, action: String): PendingIntent {
            if (action == CLOCK || action == WEATHER) {
                val component = WidgetTapApp.read(context, widgetId)
                if (component != null) {
                    val intent = Intent.makeMainActivity(component)
                    if (intent.resolveActivityInfo(context.packageManager, 0)?.exported == true)
                        return PendingIntent.getActivity(context, widgetId, intent,
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                }
            }
            val target = if (action == SEARCH_FIELD) SearchChoiceActivity::class.java else WidgetActionActivity::class.java
            val launch = Intent(context, target)
                .setAction(action)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            // Empty manifest affinity keeps the settings task untouched.
            // Action differentiates clock/calendar/weather; requestCode differentiates instances.
            return PendingIntent.getActivity(context, widgetId, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val opened = when (intent.action) {
                CLOCK -> openPackage("com.google.android.deskclock") ||
                    openPackage("com.android.deskclock") ||
                    open(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                CALENDAR -> openCalendar()
                WEATHER -> openWeather()
                SEARCH_GOOGLE -> SearchActions.google(this)
                SEARCH_FIELD -> open(Intent(this, SearchChoiceActivity::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                        intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID))) // Existing widget shortcuts.
                SEARCH_LENS -> SearchActions.lens(this)
                SEARCH_AI -> SearchActions.ai(this, SearchWidgets.selected(this, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)))
                else -> false
            }
            if (!opened) Toast.makeText(this, R.string.widget_action_unavailable, Toast.LENGTH_SHORT).show()
        } finally {
            // Theme.NoDisplay requires finishing before the activity becomes visible.
            finish()
        }
    }

    private fun openCalendar(): Boolean {
        val today = CalendarContract.CONTENT_URI.buildUpon()
            .appendPath("time").appendPath(System.currentTimeMillis().toString()).build()
        return open(Intent(Intent.ACTION_VIEW, today)) ||
            open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))
    }

    private fun openWeather(): Boolean {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        WeatherWidgets.refreshIfDue(this, id)
        if (openPackage("com.google.android.apps.weather")) return true
        // Android has no public universal weather-app action. Use the widget's
        // configured city for the web fallback, without reading device location.
        val city = WeatherWidgets.city(this, id)
        if (city == null && id in WeatherWidgets.ids(this)) {
            return open(Intent(this, WeatherConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }
        val query = listOfNotNull(getString(R.string.weather_query), city?.label).joinToString(" ")
        val url = Uri.parse("https://www.google.com/search").buildUpon()
            .appendQueryParameter("q", query).build()
        return open(Intent(Intent.ACTION_VIEW, url))
    }

    private fun openPackage(name: String): Boolean {
        val launch = packageManager.getLaunchIntentForPackage(name) ?: return false
        return open(launch)
    }

    private fun open(target: Intent): Boolean = try {
        startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
