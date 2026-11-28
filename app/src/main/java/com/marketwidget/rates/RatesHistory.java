package com.marketwidget.rates;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class RatesHistory {
    private static final String PREF_PREFIX = "chart_history_";
    private static final String ATTEMPT_PREFIX = "weekly_source_charts_attempted_";
    private static final String SUCCESS_PREFIX = "weekly_source_charts_success_";
    private static final String STATUS_PREFIX = "weekly_source_charts_status_";
    private static final long FAILED_RETRY_MS = 15L * 60L * 1000L;
    private static final int MAX_POINTS = 200;

    private RatesHistory() {}

    static synchronized boolean shouldRefresh(
            Context context, String ratesKey, long minimumIntervalMs) {
        android.content.SharedPreferences prefs = RatesStore.prefs(context);
        long lastAttempt = prefs.getLong(ATTEMPT_PREFIX + ratesKey, 0L);
        long lastSuccess = prefs.getLong(SUCCESS_PREFIX + ratesKey, 0L);
        long now = System.currentTimeMillis();

        if (lastAttempt == 0L) return true;

        boolean lastAttemptSucceeded = lastSuccess >= lastAttempt && lastSuccess != 0L;
        long interval = lastAttemptSucceeded
                ? minimumIntervalMs
                : Math.min(minimumIntervalMs, FAILED_RETRY_MS);
        long referenceTime = lastAttemptSucceeded ? lastSuccess : lastAttempt;

        return now < referenceTime || now - referenceTime >= interval;
    }

    static synchronized void markRefreshAttempt(Context context, String ratesKey) {
        RatesStore.prefs(context).edit()
                .putLong(ATTEMPT_PREFIX + ratesKey, System.currentTimeMillis())
                .apply();
    }

    static synchronized void setLastStatus(
            Context context, String ratesKey, String status) {
        RatesStore.prefs(context).edit()
                .putString(STATUS_PREFIX + ratesKey, status)
                .apply();
    }

    static synchronized String getLastStatus(Context context, String ratesKey) {
        String status = RatesStore.prefs(context)
                .getString(STATUS_PREFIX + ratesKey, "");
        if (status != null && !status.isEmpty()) return status;

        int cachedCount = getValues(context, ratesKey).size();
        return cachedCount > 0 ? Integer.toString(cachedCount) : "н/д";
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

            long now = System.currentTimeMillis();
            RatesStore.prefs(context).edit()
                    .putString(PREF_PREFIX + ratesKey, samples.toString())
                    .putLong(SUCCESS_PREFIX + ratesKey, now)
                    .putString(STATUS_PREFIX + ratesKey, Integer.toString(samples.length()))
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
