package com.marketwidget.rates

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews

internal enum class SearchAi(val label: String, val icon: Int, val pkg: String, val url: String) {
    GEMINI("Gemini", R.drawable.ic_search_gemini, "com.google.android.apps.bard", "https://gemini.google.com/app"),
    CHATGPT("ChatGPT", R.drawable.ic_search_openai, "com.openai.chatgpt", "https://chatgpt.com/"),
    CLAUDE("Claude", R.drawable.ic_search_claude, "com.anthropic.claude", "https://claude.ai/new"),
    DEEPSEEK("DeepSeek", R.drawable.ic_search_deepseek, "com.deepseek.chat", "https://chat.deepseek.com/"),
    GROK("Grok", R.drawable.ic_search_grok, "ai.x.grok", "https://grok.com/"),
    ALICE("Alice AI", R.drawable.ic_search_alice, "com.yandex.aliceapp", "https://alice.yandex.ru/");
    fun nameFor(context: Context) = if (this == ALICE) context.getString(R.string.search_alice) else label
}

internal object SearchWidgets {
    val fallback = SizeF(300f, 56f)
    private fun prefs(context: Context) = context.getSharedPreferences("search_widgets", Context.MODE_PRIVATE)
    fun ids(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, SearchPlusProvider::class.java))
    fun isPlus(context: Context, id: Int) = prefs(context).getBoolean("plus_$id", true)
    fun saveStyle(context: Context, id: Int, plus: Boolean) = prefs(context).edit().putBoolean("plus_$id", plus).apply()
    fun selected(context: Context, id: Int?) = SearchAi.entries.firstOrNull {
        it.name == prefs(context).getString("ai_${id ?: 0}", null)
    } ?: SearchAi.GEMINI
    fun save(context: Context, id: Int, ai: SearchAi) = prefs(context).edit().putString("ai_$id", ai.name).apply()
    fun delete(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { edit.remove("ai_$it").remove("plus_$it") }
        edit.apply()
        WidgetAppearance.delete(context, ids)
    }
    fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
        val saved = oldIds.map { selected(context, it) }
        val styles = oldIds.map { isPlus(context, it) }
        val edit = prefs(context).edit()
        oldIds.forEach { edit.remove("ai_$it").remove("plus_$it") }
        newIds.zip(styles).forEach { (id, plus) -> edit.putBoolean("plus_$id", plus) }
        newIds.zip(saved).forEach { (id, ai) -> edit.putString("ai_$id", ai.name) }
        edit.apply()
        WidgetAppearance.restore(context, oldIds, newIds)
    }
    fun views(context: Context, plus: Boolean, id: Int? = null, size: SizeF = fallback): RemoteViews {
        val selected = selected(context, id)
        return RemoteViews(context.packageName, if (plus) R.layout.widget_search_plus else R.layout.widget_search_classic).apply {
            setViewLayoutHeight(android.R.id.background, size.height.coerceIn(40f, 56f), TypedValue.COMPLEX_UNIT_DIP)
            if (plus) {
                setImageViewResource(R.id.search_ai, selected.icon)
                setContentDescription(R.id.search_ai, selected.nameFor(context))
            }
            if (id != null) {
                setOnClickPendingIntent(R.id.search_google, WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_GOOGLE))
                setOnClickPendingIntent(R.id.search_lens, SearchActions.lensPending(context, id))
                val search = WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_FIELD)
                setOnClickPendingIntent(R.id.search_pill_content, search)
                setOnClickPendingIntent(R.id.search_field, search)
                if (plus) setOnClickPendingIntent(R.id.search_ai, WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_AI))
                else setOnClickPendingIntent(R.id.search_magnifier, search)
                WidgetAppearance.apply(context, this, android.R.id.background, id)
            }
        }
    }
    fun render(context: Context, manager: AppWidgetManager, id: Int, plus: Boolean, options: Bundle = manager.getAppWidgetOptions(id)) {
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, fallback) { views(context, plus && isPlus(context, id), id, it) })
    }
}

abstract class SearchProvider(private val plus: Boolean) : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED || intent.action == Intent.ACTION_LOCALE_CHANGED) {
            val manager = AppWidgetManager.getInstance(context)
            onUpdate(context, manager, manager.getAppWidgetIds(ComponentName(context, javaClass)))
        }
    }
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { SearchWidgets.render(context, manager, it, plus) }
    }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        SearchWidgets.render(context, manager, id, plus, options)
    }
    override fun onDeleted(context: Context, ids: IntArray) = SearchWidgets.delete(context, ids)
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) = SearchWidgets.restore(context, oldIds, newIds)
}
class SearchClassicProvider : SearchProvider(false)
class SearchPlusProvider : SearchProvider(true)

class SearchSettingsActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        if (id !in SearchWidgets.ids(this)) { finish(); return }
        var plus = SearchWidgets.isPlus(this, id)
        var selected = SearchWidgets.selected(this, id)
        fun screen() {
            val root = SettingsUi.screen(this)
            root.addView(SettingsUi.back(this))
            fun gap(height: Int) = root.addView(android.view.View(this),
                android.widget.LinearLayout.LayoutParams(-1, SettingsUi.dp(this, height)))
            root.addView(SettingsUi.label(this, getString(R.string.search_name), 28f, true))
            gap(20)
            val host = android.widget.FrameLayout(this)
            host.addView(SearchWidgets.views(this, plus, size = SearchWidgets.fallback).apply(this, host),
                android.widget.FrameLayout.LayoutParams(-1, -1))
            if (plus) host.findViewById<android.widget.ImageView>(R.id.search_ai).setImageResource(selected.icon)
            root.addView(host, android.widget.LinearLayout.LayoutParams(-1, SettingsUi.dp(this, 56)))
            gap(20)
            SettingsUi.preference(this, root, R.string.search_style,
                if (plus) "Plus" else "Classic") {
                WeatherChoiceDialog.show(this, R.string.search_style, listOf(
                    WeatherChoiceDialog.Option("Classic", preview = SearchWidgets.views(this, false), previewWidth = 250, previewHeight = 56),
                    WeatherChoiceDialog.Option("Plus", preview = SearchWidgets.views(this, true), previewWidth = 250, previewHeight = 56)
                ), if (plus) 1 else 0) { plus = it == 1; screen() }
            }
            if (plus) gap(8)
            if (plus) SettingsUi.preference(this, root, R.string.search_ai, selected.nameFor(this)) {
                WeatherChoiceDialog.show(this, R.string.search_ai,
                    SearchAi.entries.map { WeatherChoiceDialog.Option(it.nameFor(this), icon = it.icon) }, selected.ordinal) {
                    selected = SearchAi.entries[it]; screen()
                }
            }
            gap(16)
            root.addView(SettingsUi.button(this, R.string.appearance_apply) {
                SearchWidgets.saveStyle(this, id, plus)
                SearchWidgets.save(this, id, selected)
                SearchWidgets.render(this, AppWidgetManager.getInstance(this), id, true)
                setResult(RESULT_OK, result)
                finish()
            })
        }
        screen()
    }
    companion object {
        internal fun openFromHome(activity: Activity) {
            val ids = SearchWidgets.ids(activity).sorted()
            fun open(id: Int) = activity.startActivity(Intent(activity, SearchSettingsActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            when (ids.size) {
                0 -> WeatherChoiceDialog.showInfo(activity, R.string.search_name, R.string.search_add_plus)
                1 -> open(ids.first())
                else -> WeatherChoiceDialog.show(activity, R.string.search_name, ids.map {
                    WeatherChoiceDialog.Option(if (SearchWidgets.isPlus(activity, it)) "Plus · " + SearchWidgets.selected(activity, it).nameFor(activity) else "Classic", "#$it")
                }, -1) { open(ids[it]) }
            }
        }
    }
}
