package com.marketwidget.rates;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class RatesHistory {
    private static final String PREF_PREFIX = "chart_history_";
    private static final long MIN_CRYPTO_SAMPLE_GAP_MS = 10L * 60L * 1000L;
    private static final long CRYPTO_WINDOW_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_CRYPTO_POINTS = 96;
    private static final int MAX_USD_POINTS = 7;

    private RatesHistory() {}

    static synchronized void addCryptoSample(
            Context context, String ratesKey, String rawPrice) {
        try {
            double price = Double.parseDouble(rawPrice);
            if (!Double.isFinite(price) || price <= 0) return;

            SharedPreferences prefs = RatesStore.prefs(context);
            String key = PREF_PREFIX + ratesKey;
            JSONArray samples = readSamples(prefs, key);
            long now = System.currentTimeMillis();

            if (samples.length() > 0) {
                JSONObject last = samples.getJSONObject(samples.length() - 1);
                long lastTime = last.optLong("t", 0L);
                if (now <= lastTime || now - lastTime < MIN_CRYPTO_SAMPLE_GAP_MS) {
                    return;
                }
            }

            JSONObject sample = new JSONObject();
            sample.put("t", now);
            sample.put("v", price);
            samples.put(sample);

            long cutoff = now - CRYPTO_WINDOW_MS;
            JSONArray trimmed = new JSONArray();
            for (int i = 0; i < samples.length(); i++) {
                JSONObject item = samples.optJSONObject(i);
                if (item != null && item.optLong("t", 0L) >= cutoff) {
                    trimmed.put(item);
                }
            }
            while (trimmed.length() > MAX_CRYPTO_POINTS) {
                trimmed.remove(0);
            }

            prefs.edit().putString(key, trimmed.toString()).apply();
        } catch (Exception ignored) {
            // Chart history is optional and must never affect quote updates.
        }
    }

    static synchronized void addUsdSample(
            Context context, double price, String sourceDate) {
        try {
            if (!Double.isFinite(price) || price <= 0) return;

            String date = sourceDate == null ? "" : sourceDate.trim();
            if (date.isEmpty()) {
                date = new SimpleDateFormat("yyyy-MM-dd", Locale.US)
                        .format(new Date());
            }

            SharedPreferences prefs = RatesStore.prefs(context);
            String key = PREF_PREFIX + RatesStore.USD_RUB;
            JSONArray samples = readSamples(prefs, key);

            if (samples.length() > 0) {
                JSONObject last = samples.getJSONObject(samples.length() - 1);
                if (date.equals(last.optString("d", ""))) {
                    // Update today's point if the provider revises the daily value.
                    last.put("v", price);
                    prefs.edit().putString(key, samples.toString()).apply();
                    return;
                }
            }

            JSONObject sample = new JSONObject();
            sample.put("d", date);
            sample.put("v", price);
            samples.put(sample);

            while (samples.length() > MAX_USD_POINTS) {
                samples.remove(0);
            }
            prefs.edit().putString(key, samples.toString()).apply();
        } catch (Exception ignored) {
            // Chart history is optional and must never affect quote updates.
        }
    }

    static synchronized List<Double> getValues(Context context, String ratesKey) {
        List<Double> values = new ArrayList<>();
        try {
            JSONArray samples = readSamples(
                    RatesStore.prefs(context), PREF_PREFIX + ratesKey);
            for (int i = 0; i < samples.length(); i++) {
                JSONObject item = samples.optJSONObject(i);
                if (item == null) continue;
                double value = item.optDouble("v", Double.NaN);
                if (Double.isFinite(value) && value > 0) {
                    values.add(value);
                }
            }
        } catch (Exception ignored) {
            // A missing or damaged history simply produces an empty chart.
        }
        return values;
    }

    private static JSONArray readSamples(SharedPreferences prefs, String key) {
        String raw = prefs.getString(key, "[]");
        try {
            return new JSONArray(raw);
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }
}
