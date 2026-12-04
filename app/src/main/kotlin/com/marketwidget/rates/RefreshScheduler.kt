package com.marketwidget.rates

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

internal object RefreshScheduler {
    internal const val REFRESH_MINUTES = 20L
    private const val PERIODIC = "market-rates-periodic-refresh"
    private const val LEGACY_MANUAL = "market-rates-manual-refresh"
    private const val MANUAL = "market-rates-manual-refresh-v2"

    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<RatesRefreshWorker>(REFRESH_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun refreshNow(context: Context, replace: Boolean = false, forceHistory: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<RatesRefreshWorker>()
            .setInputData(Data.Builder().putBoolean(RatesRefreshWorker.INPUT_FORCE_CHARTS, forceHistory).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        val manager = WorkManager.getInstance(context)
        manager.cancelUniqueWork(LEGACY_MANUAL)
        manager.enqueueUniqueWork(MANUAL, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    fun manualRefresh(context: Context) {
        RatesStore.setStatus(context, QuoteStatus.REFRESHING)
        WidgetRenderer.updateAll(context)
        refreshNow(context, replace = true, forceHistory = true)
    }

    fun cancelPeriodic(context: Context) {
        val manager = WorkManager.getInstance(context)
        listOf(PERIODIC, MANUAL, LEGACY_MANUAL).forEach { manager.cancelUniqueWork(it) }
    }
}
