package com.marketwidget.rates;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.View;
import android.widget.RemoteViews;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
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

        int[] rowIds = {R.id.row_usd, R.id.row_eur, R.id.row_cny, R.id.row_gram,
                R.id.row_mnt, R.id.row_btc, R.id.row_eth};
        int[] valueIds = {R.id.usd_value, R.id.eur_value, R.id.cny_value, R.id.gram_value,
                R.id.mnt_value, R.id.btc_value, R.id.eth_value};
        int[] chartIds = {R.id.usd_chart, R.id.eur_chart, R.id.cny_chart, R.id.gram_chart,
                R.id.mnt_chart, R.id.btc_chart, R.id.eth_chart};
        int[] dividerIds = {R.id.divider_1, R.id.divider_2, R.id.divider_3,
                R.id.divider_4, R.id.divider_5, R.id.divider_6};
        String[] keys = {RatesStore.USD_RUB, RatesStore.EUR_RUB, RatesStore.CNY_RUB,
                RatesStore.GRAM_USDT, RatesStore.MNT_USDT, RatesStore.BTC_USDT, RatesStore.ETH_USDT};
        String[] showKeys = {RatesStore.SHOW_USD, RatesStore.SHOW_EUR, RatesStore.SHOW_CNY,
                RatesStore.SHOW_GRAM, RatesStore.SHOW_MNT, RatesStore.SHOW_BTC, RatesStore.SHOW_ETH};
        int[] precision = {2, 2, 2, 8, 8, 2, 2};
        boolean[] visible = new boolean[7];

        for (int i = 0; i < keys.length; i++) {
            visible[i] = prefs.getBoolean(showKeys[i], true);
            views.setViewVisibility(rowIds[i], visible[i] ? View.VISIBLE : View.GONE);
            String raw = prefs.getString(keys[i], null);
            long updated = prefs.getLong(RatesStore.QUOTE_TIME_PREFIX + keys[i], 0L);
            boolean stale = raw != null && (prefs.getBoolean(RatesStore.QUOTE_FAILED_PREFIX + keys[i], false)
                    || updated == 0L || System.currentTimeMillis() < updated
                    || System.currentTimeMillis() - updated > 45L * 60L * 1000L);
            String displayed = format(raw, precision[i], i < 3 ? " ₽" : "");
            views.setTextViewText(valueIds[i], stale ? displayed + " *" : displayed);
            views.setContentDescription(valueIds[i], displayed + (stale ? ", устаревшие данные" : ""));
            if (visible[i]) {
                views.setImageViewBitmap(chartIds[i],
                        createSparkline(context, RatesHistory.getValues(context, keys[i])));
            }
        }
        for (int i = 0; i < dividerIds.length; i++) {
            boolean before = visible[i];
            boolean after = false;
            for (int j = i + 1; j < visible.length; j++) after |= visible[j];
            views.setViewVisibility(dividerIds[i],
                    before && after ? View.VISIBLE : View.GONE);
        }

        String status = prefs.getString(RatesStore.STATUS, "Ожидание котировок");
        views.setTextViewText(R.id.widget_status, status);

        Intent refreshIntent = new Intent(context, RatesWidgetProvider.class)
                .setAction(RatesWidgetProvider.ACTION_REFRESH);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 1107, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.refresh_button, pendingIntent);
        return views;
    }

    private static Bitmap createSparkline(Context context, List<Double> values) {
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.max(1, Math.round(100f * density));
        int height = Math.max(1, Math.round(20f * density));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        if (values == null || values.isEmpty()) return bitmap;

        Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        linePaint.setColor(Color.WHITE);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(Math.max(1f, 1.6f * density));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setStrokeJoin(Paint.Join.ROUND);

        float insetX = 2f * density;
        float insetY = 3f * density;
        float plotWidth = Math.max(1f, width - 2f * insetX);
        float plotHeight = Math.max(1f, height - 2f * insetY);
        float centerY = height / 2f;

        if (values.size() == 1) {
            linePaint.setStyle(Paint.Style.FILL);
            new Canvas(bitmap).drawCircle(width / 2f, centerY,
                    Math.max(1.5f, density * 1.8f), linePaint);
            return bitmap;
        }

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (double value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }

        Canvas canvas = new Canvas(bitmap);
        Path linePath = new Path();
        double range = max - min;
        for (int i = 0; i < values.size(); i++) {
            float x = insetX + plotWidth * i / (values.size() - 1f);
            float normalized = range <= Math.max(Math.abs(max), 1d) * 1e-12
                    ? 0.5f
                    : (float) ((values.get(i) - min) / range);
            float y = insetY + (1f - normalized) * plotHeight;
            if (i == 0) linePath.moveTo(x, y);
            else linePath.lineTo(x, y);
        }

        Path fillPath = new Path(linePath);
        float baseline = height - insetY;
        fillPath.lineTo(insetX + plotWidth, baseline);
        fillPath.lineTo(insetX, baseline);
        fillPath.close();

        int gradientTop = Color.argb(128, 255, 255, 255);
        int gradientBottom = Color.argb(0, 255, 255, 255);

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setShader(new LinearGradient(
                0f, insetY, 0f, baseline,
                gradientTop, gradientBottom, Shader.TileMode.CLAMP));
        canvas.drawPath(fillPath, fillPaint);
        canvas.drawPath(linePath, linePaint);
        return bitmap;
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
