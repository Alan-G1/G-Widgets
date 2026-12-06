package com.marketwidget.rates

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast

internal object SearchActions {
    private const val GOOGLE = "com.google.android.googlequicksearchbox"
    private fun open(activity: Activity, intent: Intent): Boolean = try {
        activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }
    private fun app(activity: Activity, pkg: String) =
        activity.packageManager.getLaunchIntentForPackage(pkg)?.let { open(activity, it) } ?: false
    private fun web(activity: Activity, url: String) = open(activity, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    fun google(activity: Activity) = open(activity, Intent(Intent.ACTION_WEB_SEARCH).setPackage(GOOGLE)) ||
        app(activity, GOOGLE) || web(activity, "https://www.google.com/")
    fun lens(activity: Activity) = app(activity, "com.google.ar.lens") ||
        open(activity, Intent(Intent.ACTION_VIEW, Uri.parse("googleapp://lens")).setPackage(GOOGLE)) ||
        web(activity, "https://lens.google.com/")
    fun ai(activity: Activity, ai: SearchAi) = app(activity, ai.pkg) || web(activity, ai.url)
    fun browser(activity: Activity) = open(activity, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER))
        || web(activity, "https://www.google.com/")
}

class SearchChooserActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val items = listOf(getString(R.string.search_google), getString(R.string.search_browser)) +
            SearchAi.entries.map { it.nameFor(this) }
        AlertDialog.Builder(this).setTitle(R.string.search_where).setItems(items.toTypedArray()) { _, index ->
            val opened = when (index) {
                0 -> SearchActions.google(this)
                1 -> SearchActions.browser(this)
                else -> SearchActions.ai(this, SearchAi.entries[index - 2])
            }
            if (!opened) Toast.makeText(this, R.string.widget_action_unavailable, Toast.LENGTH_SHORT).show()
            finish()
        }.setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }
}
