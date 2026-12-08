package com.marketwidget.rates

import android.app.Activity
import android.app.Dialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.SearchView
import android.widget.TextView

internal class WidgetTapApp(private val activity: Activity, private val id: Int,
                           root: LinearLayout, state: Bundle?) {
    companion object {
        private const val DRAFT = "draft_tap_app"
        private fun prefs(context: Context) = context.getSharedPreferences("widget_tap_apps", Context.MODE_PRIVATE)
        fun read(context: Context, id: Int): ComponentName? =
            prefs(context).getString(id.toString(), null)?.let(ComponentName::unflattenFromString)

        fun delete(context: Context, ids: IntArray) {
            val edit = prefs(context).edit()
            ids.forEach { edit.remove(it.toString()) }
            edit.apply()
        }

        fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
            val saved = oldIds.map { read(context, it) }
            val edit = prefs(context).edit()
            oldIds.forEach { edit.remove(it.toString()) }
            newIds.zip(saved).forEach { (id, app) -> edit.putString(id.toString(), app?.flattenToString()) }
            edit.apply()
        }
    }

    private var selected = if (state?.containsKey(DRAFT) == true)
        state.getString(DRAFT)?.let(ComponentName::unflattenFromString) else read(activity, id)
    private val summary = SettingsUi.preference(activity, root, R.string.widget_open_on_tap, label()) { choose() }

    fun save() = prefs(activity).edit().putString(id.toString(), selected?.flattenToString()).apply()
    fun keepDraft(state: Bundle) = state.putString(DRAFT, selected?.flattenToString())

    private fun label(): String {
        val app = selected ?: return activity.getString(R.string.widget_tap_default)
        return try {
            activity.packageManager.getActivityInfo(app, 0).loadLabel(activity.packageManager).toString()
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
            activity.getString(R.string.widget_tap_default)
        }
    }

    private data class Entry(val label: String, val component: ComponentName?, val info: ResolveInfo?) {
        override fun toString() = label
    }

    private fun choose() {
        val pm = activity.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.exported && it.activityInfo.packageName != activity.packageName }
            .sortedWith(ResolveInfo.DisplayNameComparator(pm))
            .map { Entry(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name), it) }
        val entries = listOf(Entry(activity.getString(R.string.widget_tap_default), null, null)) + apps
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val pad = SettingsUi.dp(activity, 16)
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = SettingsUi.dp(activity, 28).toFloat()
                setColor(activity.getColor(R.color.widget_card_surface))
            }
        }
        panel.addView(SettingsUi.label(activity, activity.getString(R.string.widget_open_on_tap), 22f, true))
        val adapter = object : ArrayAdapter<Entry>(activity, android.R.layout.simple_list_item_1, entries) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val item = requireNotNull(getItem(position))
                val row = convertView as? TextView ?: SettingsUi.label(activity, "", 16f)
                row.text = item.label
                row.minimumHeight = SettingsUi.dp(activity, 52)
                row.gravity = android.view.Gravity.CENTER_VERTICAL
                row.setPaddingRelative(pad, 0, pad, 0)
                val icon = item.info?.loadIcon(pm)
                val side = SettingsUi.dp(activity, 28)
                icon?.setBounds(0, 0, side, side)
                row.compoundDrawablePadding = pad
                row.setCompoundDrawablesRelative(icon, null, null, null)
                row.background = if (item.component == selected) GradientDrawable().apply {
                    cornerRadius = pad.toFloat()
                    setColor(activity.getColor(R.color.widget_hero_pill))
                } else null
                return row
            }
        }
        panel.addView(SearchView(activity).apply {
            setIconifiedByDefault(false)
            queryHint = activity.getString(R.string.widget_search_apps)
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?) = false
                override fun onQueryTextChange(value: String?): Boolean {
                    adapter.filter.filter(value)
                    return true
                }
            })
        })
        panel.isFocusableInTouchMode = true
        panel.requestFocus()
        panel.addView(ListView(activity).apply {
            divider = null
            this.adapter = adapter
            setOnItemClickListener { _, _, position, _ ->
                selected = adapter.getItem(position)?.component
                summary.text = label()
                dialog.dismiss()
            }
        }, LinearLayout.LayoutParams(-1, -2))
        WeatherChoiceDialog.showDialog(activity, dialog, panel)
    }
}
