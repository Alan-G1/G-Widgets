package com.marketwidget.rates

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ComponentName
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
    private const val LENS = "com.google.ar.lens"
    // The standalone Google Lens launcher is the supported public entry point.
    // The integrated Google app activities may return immediately for third-party callers.
    private fun lensLaunch(context: Context): Intent? {
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(LENS)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(LENS, "com.google.vr.apps.ornament.app.lens.LensLauncherActivity")
                .takeIf { it.resolveActivity(pm) != null }
        return launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    // Use a direct launcher PendingIntent, avoiding the NoDisplay activity trampoline.
    fun lensPending(context: Context, id: Int): PendingIntent {
        val launch = lensLaunch(context)
        return if (launch != null) PendingIntent.getActivity(context, id, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        else WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_LENS)
    }

    fun lens(activity: Activity): Boolean {
        val launch = lensLaunch(activity)
        if (launch != null && open(activity, launch)) return true
        android.widget.Toast.makeText(activity, R.string.search_lens_install, android.widget.Toast.LENGTH_LONG).show()
        // Only a user-initiated tap opens the official listing, not a background request.
        return open(activity, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$LENS"))
            .setPackage("com.android.vending")) ||
            web(activity, "https://play.google.com/store/apps/details?id=$LENS")
    }

    fun ai(activity: Activity, ai: SearchAi) = app(activity, ai.pkg) || web(activity, ai.url)
}
