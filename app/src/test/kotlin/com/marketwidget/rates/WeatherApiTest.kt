package com.marketwidget.rates

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherApiTest {
    @Test fun clearWeather() = assertEquals("Ясно", WeatherApi.weatherDescription(0))
    @Test fun rainAndSnow() {
        assertEquals("Дождь", WeatherApi.weatherDescription(63))
        assertEquals("Снег", WeatherApi.weatherDescription(75))
    }
    @Test fun unknownCodeIsNotInvented() = assertEquals("Погода неизвестна", WeatherApi.weatherDescription(-1))
}
