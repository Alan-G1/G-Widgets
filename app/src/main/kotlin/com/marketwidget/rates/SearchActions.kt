package com.marketwidget.rates

import android.app.Activity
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
    fun lens(activity: Activity) =
        app(activity, "com.google.ar.lens") ||
        open(activity, Intent(Intent.ACTION_VIEW, Uri.parse("google://lens")).setPackage(GOOGLE)) ||
        open(activity, Intent(Intent.ACTION_VIEW).setClassName(GOOGLE, "com.google.android.apps.search.lens.LensActivity")) ||
        open(activity, Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).setPackage(GOOGLE))
    fun ai(activity: Activity, ai: SearchAi) = app(activity, ai.pkg) || web(activity, ai.url)
}
