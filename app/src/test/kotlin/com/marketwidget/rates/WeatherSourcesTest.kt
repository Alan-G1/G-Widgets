package com.marketwidget.rates

import org.junit.Assert.*
import org.junit.Test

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

    @Test fun exactlyFiveOpenMeteoModelsAreAvailable() {
        assertEquals(listOf("Best Match", "ECMWF IFS", "ECMWF AIFS", "DWD ICON", "NOAA GFS"),
            WeatherSource.entries.map { it.label })
        for (model in WeatherSource.entries) {
            assertTrue(WeatherApi.forecastUrl(WeatherCity("Moscow", 55.75, 37.61), model)
                .startsWith("https://api.open-meteo.com/v1/forecast?"))
        }
    }
}
