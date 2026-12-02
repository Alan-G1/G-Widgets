package com.marketwidget.rates

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherApiTest {
    @Test fun clearWeather() = assertEquals(R.string.weather_condition_clear, WeatherApi.weatherDescription(0))
    @Test fun rainAndSnow() {
        assertEquals(R.string.weather_condition_rain, WeatherApi.weatherDescription(63))
        assertEquals(R.string.weather_condition_snow, WeatherApi.weatherDescription(75))
    }
    @Test fun iconCategories() {
        assertEquals("sun", WeatherApi.iconKind(0, true))
        assertEquals("moon", WeatherApi.iconKind(0, false))
        assertEquals("partly_night", WeatherApi.iconKind(2, false))
        assertEquals("cloud", WeatherApi.iconKind(3, true))
        assertEquals("fog", WeatherApi.iconKind(45, true))
        assertEquals("rain", WeatherApi.iconKind(63, true))
        assertEquals("snow", WeatherApi.iconKind(75, true))
        assertEquals("sleet", WeatherApi.iconKind(66, true))
        assertEquals("thunder", WeatherApi.iconKind(95, true))
        assertEquals("unknown", WeatherApi.iconKind(-1, true))
    }
    @Test fun previousVersionCacheAndCity() {
        assertEquals(2, WeatherApi.legacyCode("Переменная облачность · ощущается -6°"))
        assertEquals("Нижний Тагил", WeatherCity("Нижний Тагил, Свердловская область, Россия", 57.9, 59.9).name)
    }
    @Test fun unknownCodeIsNotInvented() = assertEquals(R.string.weather_condition_unknown, WeatherApi.weatherDescription(-1))
}
