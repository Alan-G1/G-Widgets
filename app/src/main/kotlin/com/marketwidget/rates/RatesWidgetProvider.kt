package com.marketwidget.rates

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent

class RatesWidgetProvider : AppWidgetProvider() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshScheduler.schedulePeriodic(context)
        RatesStore.setStatus(context, "Получаем первые котировки…")
        RefreshScheduler.refreshNow(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        super.onUpdate(context, manager, ids)
        WidgetRenderer.update(context, manager, ids)
        RefreshScheduler.schedulePeriodic(context)
        RefreshScheduler.refreshNow(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) RefreshScheduler.manualRefresh(context)
    }

    override fun onDisabled(context: Context) {
        RefreshScheduler.cancelPeriodic(context)
        super.onDisabled(context)
    }

    companion object {
        internal const val ACTION_REFRESH = "com.marketwidget.rates.ACTION_REFRESH"
    }
}
