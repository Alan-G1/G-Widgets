package com.marketwidget.rates;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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

        String usd = prefs.getString(RatesStore.USD_RUB, null);
        String gram = prefs.getString(RatesStore.GRAM_USDT, null);
        String mnt = prefs.getString(RatesStore.MNT_USDT, null);
        String btc = prefs.getString(RatesStore.BTC_USDT, null);

        views.setTextViewText(R.id.usd_value, format(usd, 2, " ₽"));
        views.setTextViewText(R.id.gram_value, format(gram, 8, ""));
        views.setTextViewText(R.id.mnt_value, format(mnt, 8, ""));
        views.setTextViewText(R.id.btc_value, format(btc, 2, ""));

        views.setImageViewBitmap(R.id.usd_chart,
                createSparkline(context,
                        RatesHistory.getValues(context, RatesStore.USD_RUB)));
        views.setImageViewBitmap(R.id.gram_chart,
                createSparkline(context,
                        RatesHistory.getValues(context, RatesStore.GRAM_USDT)));
        views.setImageViewBitmap(R.id.mnt_chart,
                createSparkline(context,
                        RatesHistory.getValues(context, RatesStore.MNT_USDT)));
        views.setImageViewBitmap(R.id.btc_chart,
                createSparkline(context,
                        RatesHistory.getValues(context, RatesStore.BTC_USDT)));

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

    private static Bitmap createSparkline(Context context, List<Double> values) {
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.max(1, Math.round(100f * density));
        int height = Math.max(1, Math.round(20f * density));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        if (values == null || values.isEmpty()) return bitmap;

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(context.getColor(R.color.widget_chart));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 1.6f * density));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);

        float insetX = 2f * density;
        float insetY = 3f * density;
        float plotWidth = Math.max(1f, width - 2f * insetX);
        float plotHeight = Math.max(1f, height - 2f * insetY);
        float centerY = height / 2f;

        if (values.size() == 1) {
            // One real observation is shown as a dot, not as a fabricated trend.
            paint.setStyle(Paint.Style.FILL);
            new Canvas(bitmap).drawCircle(width / 2f, centerY,
                    Math.max(1.5f, density * 1.8f), paint);
            return bitmap;
        }

        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (double value : values) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }

        Canvas canvas = new Canvas(bitmap);
        Path path = new Path();
        double range = max - min;
        for (int i = 0; i < values.size(); i++) {
            float x = insetX + plotWidth * i / (values.size() - 1f);
            float normalized = range <= Math.max(Math.abs(max), 1d) * 1e-12
                    ? 0.5f
                    : (float) ((values.get(i) - min) / range);
            float y = insetY + (1f - normalized) * plotHeight;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        canvas.drawPath(path, paint);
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
