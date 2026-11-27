package com.marketwidget.rates;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;

public class RatesWidgetProvider extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.marketwidget.rates.ACTION_REFRESH";

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        RefreshScheduler.schedulePeriodic(context);
        RatesStore.setStatus(context, "Получаем первые котировки…");
        RefreshScheduler.refreshNow(context);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        super.onUpdate(context, manager, appWidgetIds);
        for (int id : appWidgetIds) {
            manager.updateAppWidget(id, WidgetRenderer.build(context));
        }
        RefreshScheduler.schedulePeriodic(context);
        RefreshScheduler.refreshNow(context);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_REFRESH.equals(intent.getAction())) {
            RatesStore.setStatus(context, "Обновляем котировки…");
            WidgetRenderer.updateAll(context);
            RefreshScheduler.refreshNow(context);
        }
    }

    @Override
    public void onDisabled(Context context) {
        RefreshScheduler.cancelPeriodic(context);
        super.onDisabled(context);
    }
}
