package com.marketwidget.rates

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class WeatherSourcesTest {
    @Test fun modelKeysAreStable() {
        assertEquals(WeatherSource.BEST_MATCH, WeatherSource.fromKey(null))
        assertEquals(WeatherSource.BEST_MATCH, WeatherSource.fromKey("old_or_invalid"))
        for (model in WeatherSource.entries) {
            assertEquals(model, WeatherSource.fromKey(model.apiModel))
            val url = WeatherApi.forecastUrl(WeatherCity("Moscow", 55.75, 37.61), model)
            assertTrue(url.endsWith("&models=" + model.apiModel))
        }
        assertEquals("ecmwf_aifs025_single", WeatherSource.ECMWF_AIFS.apiModel)
        assertEquals("ncep_gfs_seamless", WeatherSource.NOAA_GFS.apiModel)
    }

    @Test fun metSymbolMapping() {
        assertEquals(0, MetNorwayForecast.code("clearsky_night"))
        assertEquals(2, MetNorwayForecast.code("partlycloudy_day"))
        assertEquals(95, MetNorwayForecast.code("heavysnowshowersandthunder_night"))
        assertEquals(66, MetNorwayForecast.code("sleetshowers_day"))
        assertEquals(75, MetNorwayForecast.code("snow"))
        assertEquals(-1, MetNorwayForecast.code("unknown"))
    }

    @Test fun metForecastUsesOnlyValidCachedHour() {
        val body = JSONObject("""{"properties":{"timeseries":[
            {"time":"2026-12-02T10:00:00Z","data":{"instant":{"details":{"air_temperature":-4.3}},"next_1_hours":{"summary":{"symbol_code":"clearsky_night"}}}},
            {"time":"2026-12-02T11:00:00Z","data":{"instant":{"details":{"air_temperature":-2}},"next_1_hours":{"summary":{"symbol_code":"cloudy"}}}}
        ]}}""")
        val snapshot = MetNorwayForecast.parse(body, Instant.parse("2026-12-02T10:30:00Z"))
        assertEquals(WeatherSnapshot("-4°", 0, false), snapshot)
        assertNull(MetNorwayForecast.parse(body, Instant.parse("2026-12-02T09:59:00Z")))
        assertNull(MetNorwayForecast.parse(body, Instant.parse("2026-12-02T12:00:00Z")))
    }
}
