package com.marketwidget.rates

import java.io.IOException
import java.util.concurrent.TimeUnit

/** Freshness is independent of a single failed download. All times are milliseconds. */
internal object WeatherRefreshPolicy {
    val STALE_AFTER = TimeUnit.HOURS.toMillis(2)
    val FRESH_FOR = TimeUnit.MINUTES.toMillis(15)
    val RETRY_DELAY = TimeUnit.MINUTES.toMillis(5)
    val RATE_LIMIT_DELAY = TimeUnit.HOURS.toMillis(1)
    val CLIENT_ERROR_DELAY = TimeUnit.MINUTES.toMillis(30)
    const val MAX_RETRIES = 2

    enum class Failure(val retryable: Boolean, val cooldown: Long) {
        TRANSIENT(true, RETRY_DELAY),
        RATE_LIMIT(false, RATE_LIMIT_DELAY),
        CLIENT(false, CLIENT_ERROR_DELAY)
    }

    fun classify(error: Exception): Failure = when (error) {
        is WeatherHttpException -> when (error.status) {
            429 -> Failure.RATE_LIMIT
            408, in 500..599 -> Failure.TRANSIENT
            else -> Failure.CLIENT
        }
        is IOException -> Failure.TRANSIENT
        else -> Failure.CLIENT
    }

    fun stale(updated: Long, now: Long): Boolean =
        updated > 0 && now - updated !in 0..STALE_AFTER

    fun due(updated: Long, failed: Boolean, blockedUntil: Long, now: Long,
            manual: Boolean = false, failure: Failure? = null): Boolean {
        val blocked = blockedUntil > now && blockedUntil - now <= RATE_LIMIT_DELAY
        if (blocked && !(manual && failure == Failure.TRANSIENT)) return false
        return manual || failed || updated <= 0 || now - updated !in 0 until FRESH_FOR
    }

    fun shouldRetry(failure: Failure, attempt: Int): Boolean =
        failure.retryable && attempt < MAX_RETRIES
}
