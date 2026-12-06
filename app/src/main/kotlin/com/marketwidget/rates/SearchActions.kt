package com.marketwidget.rates

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri

internal object SearchActions {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private fun open(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
    private fun app(activity: Activity, pkg: String) =
        activity.packageManager.getLaunchIntentForPackage(pkg)?.let { open(activity, it) } ?: false
    private fun web(activity: Activity, url: String) = open(activity, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    fun google(activity: Activity) = app(activity, GOOGLE) || web(activity, "https://www.google.com/")
    fun search(activity: Activity) =
        open(activity, Intent(Intent.ACTION_WEB_SEARCH).setPackage(GOOGLE)) ||
        open(activity, Intent(Intent.ACTION_SEARCH).setPackage(GOOGLE)) ||
        web(activity, "https://www.google.com/")
    fun lensPending(context: Context, id: Int): PendingIntent {
        // Resolve on every tap, not when the widget was last rendered.
        val launch = Intent(context, LensActionActivity::class.java)
            .setAction(WidgetActionActivity.SEARCH_LENS)
            .putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        return PendingIntent.getActivity(context, id, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    // Compatibility for PendingIntents from earlier versions.
    fun lens(activity: Activity): Boolean = open(activity, Intent(activity, LensActionActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun ai(activity: Activity, ai: SearchAi) = app(activity, ai.pkg) || web(activity, ai.url)
}
