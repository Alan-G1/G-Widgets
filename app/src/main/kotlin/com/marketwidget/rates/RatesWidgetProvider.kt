package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle

class RatesWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshScheduler.schedulePeriodic(context)
        RatesStore.setStatus(context, QuoteStatus.LOADING)
        RefreshScheduler.refreshNow(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        super.onUpdate(context, manager, ids)
        WidgetRenderer.update(context, manager, ids)
        RefreshScheduler.schedulePeriodic(context)
        RefreshScheduler.refreshNow(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle?) {
        super.onAppWidgetOptionsChanged(context, manager, id, newOptions)
        WidgetRenderer.update(context, manager, intArrayOf(id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) RefreshScheduler.manualRefresh(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RatesWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                RefreshScheduler.schedulePeriodic(context)
                WidgetRenderer.update(context, manager, ids)
                RefreshScheduler.refreshNow(context)
            }
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetAppearance.delete(context, ids)
        ids.forEach { RatesPreferences.delete(context, it) }
        super.onDeleted(context, ids)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        WidgetAppearance.restore(context, oldIds, newIds)
        RatesPreferences.restore(context, oldIds, newIds)
        super.onRestored(context, oldIds, newIds)
    }

    override fun onDisabled(context: Context) {
        if (!FocusWidgets.hasAnyRates(context)) RefreshScheduler.cancelPeriodic(context)
        super.onDisabled(context)
    }

    companion object {
        internal const val ACTION_REFRESH = "com.marketwidget.rates.ACTION_REFRESH"
    }
}
