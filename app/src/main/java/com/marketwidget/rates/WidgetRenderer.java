package com.marketwidget.rates;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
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

        applyMaterialYouColors(context, views);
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

    private static void applyMaterialYouColors(Context context, RemoteViews views) {
        boolean dark = (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

        int background = systemColor(context, dark ? "system_neutral1_900" : "system_neutral1_50",
                dark ? Color.rgb(30, 32, 40) : Color.rgb(246, 245, 250));
        int primary = systemColor(context, dark ? "system_neutral1_10" : "system_neutral1_900",
                dark ? Color.rgb(245, 245, 250) : Color.rgb(32, 40, 58));
        int secondary = systemColor(context, dark ? "system_neutral2_200" : "system_neutral2_700",
                dark ? Color.rgb(190, 195, 209) : Color.rgb(99, 109, 130));
        int divider = systemColor(context, dark ? "system_neutral2_700" : "system_neutral2_200",
                dark ? Color.rgb(75, 79, 92) : Color.rgb(218, 221, 231));
        int buttonBackground = systemColor(context, dark ? "system_accent1_700" : "system_accent1_200",
                dark ? Color.rgb(76, 91, 130) : Color.rgb(220, 227, 245));
        int buttonIcon = systemColor(context, dark ? "system_accent1_100" : "system_accent1_900",
                dark ? Color.WHITE : Color.rgb(53, 69, 104));

        if (Build.VERSION.SDK_INT >= 31) {
            views.setColorStateList(R.id.widget_root, "setBackgroundTintList", ColorStateList.valueOf(background));
            views.setColorStateList(R.id.refresh_button, "setBackgroundTintList", ColorStateList.valueOf(buttonBackground));
        } else {
            views.setInt(R.id.widget_root, "setBackgroundColor", background);
        }
        views.setInt(R.id.refresh_button, "setColorFilter", buttonIcon);

        int[] primaryIds = {R.id.header_title, R.id.usd_label, R.id.gram_label, R.id.mnt_label, R.id.btc_label,
                R.id.usd_value, R.id.gram_value, R.id.mnt_value, R.id.btc_value};
        for (int id : primaryIds) views.setTextColor(id, primary);
        int[] secondaryIds = {R.id.header_subtitle, R.id.usd_source, R.id.gram_source, R.id.mnt_source,
                R.id.btc_source, R.id.widget_status};
        for (int id : secondaryIds) views.setTextColor(id, secondary);
        int[] dividerIds = {R.id.divider_1, R.id.divider_2, R.id.divider_3};
        for (int id : dividerIds) views.setInt(id, "setBackgroundColor", divider);
    }

    private static int systemColor(Context context, String name, int fallback) {
        if (Build.VERSION.SDK_INT < 31) return fallback;
        int id = context.getResources().getIdentifier(name, "color", "android");
        if (id == 0) return fallback;
        try {
            return context.getResources().getColor(id, context.getTheme());
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
