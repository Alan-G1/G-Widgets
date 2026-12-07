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
    fun youtube(activity: Activity): Boolean {
        val url = "https://www.youtube.com/results?search_query="
        return open(activity, Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.google.android.youtube")) || web(activity, url)
    }

    fun browser(activity: Activity) =
        open(activity, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER)) ||
        web(activity, "https://www.google.com/")

    // Observed home-screen shortcut contract; Google does not document it as a stable API.
    internal fun integratedLensIntent() = Intent(Intent.ACTION_VIEW, Uri.parse("google://lens"))
        .setClassName(GOOGLE, "com.google.android.apps.search.lens.LensExportedActivity")
        .putExtra("LensHomescreenShortcut", true)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    internal fun directLensIntent(context: Context): Intent? {
        val pm = context.packageManager
        val candidates = listOfNotNull(pm.getLaunchIntentForPackage("com.google.ar.lens"), integratedLensIntent())
        return candidates.firstOrNull { candidate ->
            val info = candidate.resolveActivityInfo(pm, 0)
            info != null && info.exported && info.enabled &&
                (info.permission == null || context.checkSelfPermission(info.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun lensPending(context: Context, id: Int): PendingIntent {
        // Direct activity PendingIntent like a launcher shortcut; retain legacy fallback
        // only if no exported destination is currently available.
        val launch = directLensIntent(context) ?: Intent(context, LensActionActivity::class.java)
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
