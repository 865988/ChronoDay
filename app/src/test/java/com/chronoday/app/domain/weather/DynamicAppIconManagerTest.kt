package com.chronoday.app.domain.weather

import com.chronoday.app.domain.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicAppIconManagerTest {

    @Test
    fun `fromWeather maps all weather conditions accurately`() {
        assertEquals(WeatherIconStyle.SUNNY, WeatherIconStyle.fromWeather(WeatherCondition.CLEAR, isDay = true))
        assertEquals(WeatherIconStyle.NIGHT, WeatherIconStyle.fromWeather(WeatherCondition.CLEAR, isDay = false))
        assertEquals(WeatherIconStyle.DEFAULT, WeatherIconStyle.fromWeather(WeatherCondition.PARTLY_CLOUDY, isDay = true))
        assertEquals(WeatherIconStyle.NIGHT, WeatherIconStyle.fromWeather(WeatherCondition.PARTLY_CLOUDY, isDay = false))
        assertEquals(WeatherIconStyle.CLOUDY, WeatherIconStyle.fromWeather(WeatherCondition.CLOUDY, isDay = true))
        assertEquals(WeatherIconStyle.RAIN, WeatherIconStyle.fromWeather(WeatherCondition.DRIZZLE, isDay = true))
        assertEquals(WeatherIconStyle.RAIN, WeatherIconStyle.fromWeather(WeatherCondition.RAIN, isDay = false))
        assertEquals(WeatherIconStyle.RAIN, WeatherIconStyle.fromWeather(WeatherCondition.HEAVY_RAIN, isDay = true))
        assertEquals(WeatherIconStyle.THUNDER, WeatherIconStyle.fromWeather(WeatherCondition.THUNDERSTORM, isDay = true))
        assertEquals(WeatherIconStyle.SNOW, WeatherIconStyle.fromWeather(WeatherCondition.SNOW, isDay = true))
        assertEquals(WeatherIconStyle.FOG, WeatherIconStyle.fromWeather(WeatherCondition.FOG, isDay = true))
        assertEquals(WeatherIconStyle.FOG, WeatherIconStyle.fromWeather(WeatherCondition.WINDY, isDay = true))
        assertEquals(WeatherIconStyle.DEFAULT, WeatherIconStyle.fromWeather(WeatherCondition.UNKNOWN, isDay = true))
    }
}
