package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class WeatherRefreshPolicyTest {
    private val now = 10L * 60 * 60 * 1000

    @Test fun recentCacheDoesNotBecomeStaleAfterOneFailure() {
        assertFalse(WeatherRefreshPolicy.stale(now - 30 * 60 * 1000, now))
        assertFalse(WeatherRefreshPolicy.stale(now - WeatherRefreshPolicy.STALE_AFTER, now))
        assertTrue(WeatherRefreshPolicy.stale(now - WeatherRefreshPolicy.STALE_AFTER - 1, now))
        assertFalse(WeatherRefreshPolicy.stale(0, now))
    }

    @Test fun respectsCooldownAndAvoidsDuplicateFreshRequests() {
        assertFalse(WeatherRefreshPolicy.due(now - 1000, false, 0, now))
        assertTrue(WeatherRefreshPolicy.due(now - 1000, true, 0, now))
        assertFalse(WeatherRefreshPolicy.due(now - 1000, true, now + 1000, now))
        assertTrue(WeatherRefreshPolicy.due(0, false, 0, now))
        assertFalse(WeatherRefreshPolicy.due(0, true, now + WeatherRefreshPolicy.RATE_LIMIT_DELAY, now))
        assertTrue(WeatherRefreshPolicy.due(0, true, now, now))
    }

    @Test fun retryNetworkAndServerErrorsButRespectLimits() {
        val p = WeatherRefreshPolicy
        for (error in listOf(SocketTimeoutException(), UnknownHostException(), WeatherHttpException(503), WeatherHttpException(408))) {
            val failure = p.classify(error)
            assertTrue(p.shouldRetry(failure, 0))
            assertTrue(p.shouldRetry(failure, 1))
            assertFalse(p.shouldRetry(failure, 2))
        }
        assertEquals(WeatherRefreshPolicy.Failure.RATE_LIMIT, p.classify(WeatherHttpException(429)))
        assertFalse(p.shouldRetry(p.classify(WeatherHttpException(429)), 0))
        assertFalse(p.shouldRetry(p.classify(WeatherHttpException(400)), 0))
    }
}
