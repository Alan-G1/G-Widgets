package com.marketwidget.rates;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

final class RefreshScheduler {
    private static final String PERIODIC_NAME = "market-rates-periodic-refresh";
    private static final String MANUAL_NAME = "market-rates-manual-refresh";

    private RefreshScheduler() {}

    private static Constraints networkConstraints() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }

    static void schedulePeriodic(Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                RatesRefreshWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(networkConstraints())
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    static void refreshNow(Context context) {
        Data input = new Data.Builder()
                .putBoolean(RatesRefreshWorker.INPUT_FORCE_CHARTS, true)
                .build();
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(RatesRefreshWorker.class)
                .setInputData(input)
                .setConstraints(networkConstraints())
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(
                MANUAL_NAME, ExistingWorkPolicy.REPLACE, request);
    }

    static void cancelPeriodic(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME);
    }
}
