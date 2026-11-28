package com.marketwidget.rates;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class RatesHistory {
    private static final String PREF_PREFIX = "chart_history_";
    private static final String ATTEMPT_PREFIX = "chart_history_attempted_";
    private static final int MAX_POINTS = 200;

    private RatesHistory() {}

    static synchronized boolean shouldRefresh(
            Context context, String ratesKey, long minimumIntervalMs) {
        long lastAttempt = RatesStore.prefs(context)
                .getLong(ATTEMPT_PREFIX + ratesKey, 0L);
        long now = System.currentTimeMillis();
        return lastAttempt == 0L || now < lastAttempt
                || now - lastAttempt >= minimumIntervalMs;
    }

    static synchronized void markRefreshAttempt(Context context, String ratesKey) {
        RatesStore.prefs(context).edit()
                .putLong(ATTEMPT_PREFIX + ratesKey, System.currentTimeMillis())
                .apply();
    }

    static synchronized void replaceValues(
            Context context, String ratesKey, List<Double> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Historical source returned no points");
        }

        try {
            JSONArray samples = new JSONArray();
            for (int i = 0; i < values.size() && i < MAX_POINTS; i++) {
                Double value = values.get(i);
                if (value == null || !Double.isFinite(value) || value <= 0) continue;

                JSONObject sample = new JSONObject();
                sample.put("v", value);
                samples.put(sample);
            }

            if (samples.length() == 0) {
                throw new IllegalArgumentException("Historical source returned no valid prices");
            }

            RatesStore.prefs(context).edit()
                    .putString(PREF_PREFIX + ratesKey, samples.toString())
                    .apply();
        } catch (org.json.JSONException e) {
            throw new IllegalStateException("Could not save chart history", e);
        }
    }

    static synchronized List<Double> getValues(Context context, String ratesKey) {
        List<Double> values = new ArrayList<>();
        try {
            String raw = RatesStore.prefs(context)
                    .getString(PREF_PREFIX + ratesKey, "[]");
            JSONArray samples = new JSONArray(raw);
            for (int i = 0; i < samples.length(); i++) {
                JSONObject item = samples.optJSONObject(i);
                if (item == null) continue;
                double value = item.optDouble("v", Double.NaN);
                if (Double.isFinite(value) && value > 0) {
                    values.add(value);
                }
            }
        } catch (Exception ignored) {
            // A missing or damaged history simply produces an empty or cached chart.
        }
        return values;
    }
}
