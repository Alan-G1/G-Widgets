package com.marketwidget.rates;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

final class WidgetRenderer {
    private WidgetRenderer() {}

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, RatesWidgetProvider.class));
        for (int id : ids) {
            manager.updateAppWidget(id, build(context));
        }
    }

    static RemoteViews build(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_rates);
        android.content.SharedPreferences prefs = RatesStore.prefs(context);

        String usd = prefs.getString(RatesStore.USD_RUB, null);
        String gram = prefs.getString(RatesStore.GRAM_USDT, null);
        String mnt = prefs.getString(RatesStore.MNT_USDT, null);
        String btc = prefs.getString(RatesStore.BTC_USDT, null);
        String usdDate = prefs.getString(RatesStore.USD_DATE, "");

        views.setTextViewText(R.id.usd_value, format(usd, 2, " ₽"));
        views.setTextViewText(R.id.gram_value, format(gram, 8, ""));
        views.setTextViewText(R.id.mnt_value, format(mnt, 8, ""));
        views.setTextViewText(R.id.btc_value, format(btc, 2, ""));
        views.setTextViewText(R.id.usd_source,
                usdDate.isEmpty() ? "Официальный курс ЦБ РФ" : "ЦБ РФ · " + usdDate);
        views.setTextViewText(R.id.widget_status,
                prefs.getString(RatesStore.STATUS, "Ожидание котировок"));

        Intent refreshIntent = new Intent(context, RatesWidgetProvider.class)
                .setAction(RatesWidgetProvider.ACTION_REFRESH);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 1107, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.refresh_button, pendingIntent);

        return views;
    }

    private static String format(String raw, int maxFraction, String suffix) {
        if (raw == null || raw.trim().isEmpty()) return "—";
        try {
            BigDecimal number = new BigDecimal(raw);
            DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.getDefault());
            StringBuilder pattern = new StringBuilder("#,##0");
            if (maxFraction > 0) {
                pattern.append('.');
                for (int i = 0; i < maxFraction; i++) pattern.append('#');
            }
            DecimalFormat format = new DecimalFormat(pattern.toString(), symbols);
            format.setRoundingMode(java.math.RoundingMode.HALF_UP);
            format.setGroupingUsed(true);
            return format.format(number) + suffix;
        } catch (Exception ignored) {
            return "—";
        }
    }


}
