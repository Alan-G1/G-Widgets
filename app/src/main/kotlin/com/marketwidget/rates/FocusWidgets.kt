package com.marketwidget.rates

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.SizeF

internal data class FocusConfig(
    val primary: RateInstrument = RateInstrument.BTC,
    val secondary: List<RateInstrument> = listOf(RateInstrument.XRP, RateInstrument.TRX),
    val period: RatePeriod = RatePeriod.WEEK
) {
    fun normalized(): FocusConfig {
        val main = primary.takeIf { it.cbrId == null } ?: RateInstrument.BTC
        return copy(primary = main, secondary = secondary.filter { it.cbrId == null && it != main }.distinct().take(2))
    }
    fun ratesConfig() = normalized().let { RatesConfig(listOf(it.primary) + it.secondary, it.period, FiatSource.CBR) }
    fun promote(instrument: RateInstrument): FocusConfig =
        if (instrument !in secondary) this else copy(primary = instrument,
            secondary = secondary.map { if (it == instrument) primary else it }).normalized()
}

internal object FocusWidgets {
    val instruments get() = RateInstrument.entries.filter { it.cbrId == null }
    val fallback = SizeF(250f, 200f)
    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, FocusWidgetProvider::class.java))
    private fun prefs(context: Context, id: Int) =
        context.applicationContext.getSharedPreferences("focus_widget_$id", Context.MODE_PRIVATE)
    fun config(context: Context, id: Int): FocusConfig {
        val p = prefs(context, id)
        val defaults = FocusConfig()
        val primary = instruments.find { it.name == p.getString("primary", null) } ?: defaults.primary
        val secondary = p.getString("secondary", null)?.split(",")?.mapNotNull { name ->
            instruments.find { it.name == name }
        } ?: defaults.secondary
        val period = RatePeriod.entries.find { it.name == p.getString("period", null) } ?: defaults.period
        return FocusConfig(primary, secondary, period).normalized()
    }
    fun save(context: Context, id: Int, config: FocusConfig) {
        val c = config.normalized()
        prefs(context, id).edit().putString("primary", c.primary.name)
            .putString("secondary", c.secondary.joinToString(",") { it.name })
            .putString("period", c.period.name).apply()
    }
    fun delete(context: Context, ids: IntArray) =
        ids.forEach { context.applicationContext.deleteSharedPreferences("focus_widget_$it") }
    fun restore(context: Context, oldIds: IntArray, newIds: IntArray) {
        val configs = oldIds.map { config(context, it) }
        delete(context, oldIds.filter { it !in newIds }.toIntArray())
        newIds.zip(configs).forEach { (id, c) -> save(context, id, c) }
    }
    fun hasAnyRates(context: Context) = ids(context).isNotEmpty() || RatesPreferences.ids(context).isNotEmpty()
    fun render(context: Context, id: Int, options: Bundle? = null) {
        val manager = AppWidgetManager.getInstance(context)
        val sizes = AdaptiveWidgetViews.sizes(options ?: manager.getAppWidgetOptions(id), fallback)
        val config = config(context, id)
        val views = sizes.associateWith { FocusRenderer.build(context, it, config, id, variants = sizes.size) }
        manager.updateAppWidget(id, if (views.size == 1) views.values.first() else android.widget.RemoteViews(views))
    }
    fun updateAll(context: Context) = ids(context).forEach { render(context, it) }

    fun action(context: Context, id: Int, action: String, value: String = ""): PendingIntent {
        val intent = Intent(context, FocusWidgetProvider::class.java).setAction(action)
            .setData(Uri.parse("gwidgets://focus/$id/$action/$value"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("value", value)
        return PendingIntent.getBroadcast(context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    fun settingsIntent(context: Context, id: Int) = Intent(context, FocusConfigActivity::class.java)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun settings(context: Context, id: Int): PendingIntent = PendingIntent.getActivity(context, id,
        settingsIntent(context, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

class FocusWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) { RefreshScheduler.schedulePeriodic(context) }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { FocusWidgets.render(context, it) }
        if (ids.isNotEmpty()) {
            RefreshScheduler.schedulePeriodic(context)
            RefreshScheduler.refreshNow(context)
        }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        FocusWidgets.render(context, id, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED || intent.action == Intent.ACTION_LOCALE_CHANGED) {
            FocusWidgets.updateAll(context)
            if (FocusWidgets.ids(context).isNotEmpty() && intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                RefreshScheduler.schedulePeriodic(context)
                RefreshScheduler.refreshNow(context)
            }
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id !in FocusWidgets.ids(context)) return
        val config = FocusWidgets.config(context, id)
        val value = intent.getStringExtra("value")
        val next = when (intent.action) {
            ACTION_PERIOD -> config.copy(period = RatePeriod.entries.find { it.name == value } ?: return)
            ACTION_NEXT -> config.copy(period = RatePeriod.entries[(config.period.ordinal + 1) % RatePeriod.entries.size])
            ACTION_PROMOTE -> config.promote(FocusWidgets.instruments.find { it.name == value } ?: return)
            ACTION_REFRESH -> { RefreshScheduler.manualRefresh(context); return }
            else -> return
        }
        if (next != config) {
            FocusWidgets.save(context, id, next)
            FocusWidgets.render(context, id)
            // Share the existing worker; a cached period renders immediately.
            RefreshScheduler.refreshNow(context, replace = true)
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        FocusWidgets.delete(context, ids)
        WidgetAppearance.delete(context, ids)
    }
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        FocusWidgets.restore(context, oldIds, newIds)
        WidgetAppearance.restore(context, oldIds, newIds)
    }
    override fun onDisabled(context: Context) {
        if (!FocusWidgets.hasAnyRates(context)) RefreshScheduler.cancelPeriodic(context)
    }
    companion object {
        const val ACTION_PERIOD = "com.marketwidget.rates.FOCUS_PERIOD"
        const val ACTION_NEXT = "com.marketwidget.rates.FOCUS_NEXT"
        const val ACTION_PROMOTE = "com.marketwidget.rates.FOCUS_PROMOTE"
        const val ACTION_REFRESH = "com.marketwidget.rates.FOCUS_REFRESH"
    }
}
