package com.marketwidget.rates

import android.app.Activity
import android.app.PendingIntent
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
    val fallback = SizeF(300f, 64f)
    private fun prefs(context: Context) = context.getSharedPreferences("search_widgets", Context.MODE_PRIVATE)
    fun ids(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, SearchPlusProvider::class.java))
    fun selected(context: Context, id: Int?) = SearchAi.entries.firstOrNull {
        it.name == prefs(context).getString("ai_${id ?: 0}", null)
    } ?: SearchAi.GEMINI
    fun save(context: Context, id: Int, ai: SearchAi) = prefs(context).edit().putString("ai_$id", ai.name).apply()
    fun delete(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { edit.remove("ai_$it") }
        edit.apply()
        WidgetAppearance.delete(context, ids)
    }
    fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
        val saved = oldIds.map { selected(context, it) }
        val edit = prefs(context).edit()
        oldIds.forEach { edit.remove("ai_$it") }
        newIds.zip(saved).forEach { (id, ai) -> edit.putString("ai_$id", ai.name) }
        edit.apply()
        WidgetAppearance.restore(context, oldIds, newIds)
    }
    fun views(context: Context, plus: Boolean, id: Int? = null, size: SizeF = fallback): RemoteViews {
        val selected = selected(context, id)
        return RemoteViews(context.packageName, if (plus) R.layout.widget_search_plus else R.layout.widget_search_classic).apply {
            setViewLayoutHeight(android.R.id.background, (size.height - 4f).coerceIn(44f, 64f), TypedValue.COMPLEX_UNIT_DIP)
            if (plus) {
                setImageViewResource(R.id.search_ai, selected.icon)
                setContentDescription(R.id.search_ai, selected.nameFor(context))
            }
            if (id != null) {
                setOnClickPendingIntent(R.id.search_google, WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_GOOGLE))
                setOnClickPendingIntent(R.id.search_lens, WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_LENS))
                val chooser = Intent(context, SearchChooserActivity::class.java).setAction("com.marketwidget.rates.SEARCH_CHOOSE")
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                val pick = PendingIntent.getActivity(context, id, chooser, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                setOnClickPendingIntent(R.id.search_field, pick)
                if (plus) setOnClickPendingIntent(R.id.search_ai, WidgetActionActivity.pending(context, id, WidgetActionActivity.SEARCH_AI))
                else setOnClickPendingIntent(R.id.search_magnifier, pick)
                WidgetAppearance.apply(context, this, android.R.id.background, id)
            }
        }
    }
    fun render(context: Context, manager: AppWidgetManager, id: Int, plus: Boolean, options: Bundle = manager.getAppWidgetOptions(id)) {
        manager.updateAppWidget(id, AdaptiveWidgetViews.build(options, fallback) { views(context, plus, id, it) })
    }
}

abstract class SearchProvider(private val plus: Boolean) : AppWidgetProvider() {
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
        val root = SettingsUi.screen(this)
        root.addView(SettingsUi.back(this))
        root.addView(SettingsUi.label(this, getString(R.string.search_plus_name), 28f, true))
        val selected = SearchWidgets.selected(this, id)
        for (ai in SearchAi.entries) {
            SettingsUi.preference(this, root, R.string.search_ai, ai.nameFor(this) + if (ai == selected) " ✓" else "") {
                SearchWidgets.save(this, id, ai)
                SearchWidgets.render(this, AppWidgetManager.getInstance(this), id, true)
                setResult(RESULT_OK, result)
                finish()
            }
        }
    }
    companion object {
        internal fun openFromHome(activity: Activity) {
            val ids = SearchWidgets.ids(activity).sorted()
            fun open(id: Int) = activity.startActivity(Intent(activity, SearchSettingsActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            when (ids.size) {
                0 -> WeatherChoiceDialog.showInfo(activity, R.string.search_plus_name, R.string.search_add_plus)
                1 -> open(ids.first())
                else -> WeatherChoiceDialog.show(activity, R.string.search_plus_name, ids.map {
                    WeatherChoiceDialog.Option(SearchWidgets.selected(activity, it).nameFor(activity), "#$it")
                }, -1) { open(ids[it]) }
            }
        }
    }
}
