package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class WeatherCondition(val displayName: String) {
    CLEAR("晴"),
    PARTLY_CLOUDY("多云"),
    CLOUDY("阴"),
    FOG("雾"),
    DRIZZLE("小雨"),
    RAIN("雨"),
    HEAVY_RAIN("大雨"),
    THUNDERSTORM("雷阵雨"),
    SNOW("雪"),
    WINDY("大风"),
    UNKNOWN("未知")
}

@Serializable
data class City(
    val id: Long = 0L,
    val name: String,
    val adminArea: String = "",
    val country: String = "中国",
    val latitude: Double,
    val longitude: Double,
    val qweatherLocationId: String? = null,
    val isCurrentLocation: Boolean = false,
    val isDefault: Boolean = false,
    val sortOrder: Int = 0
) {
    val fullName: String
        get() = listOf(name, adminArea).filter { it.isNotBlank() && it != name }.joinToString(" · ")
            .ifBlank { name }
}

@Serializable
data class CurrentWeather(
    val tempC: Double,
    val feelsLikeC: Double,
    val condition: WeatherCondition,
    val conditionText: String,
    val humidityPercent: Int,
    val windSpeedKmh: Double,
    val windDir: String = "",
    val uvIndex: Double? = null,
    val visibilityKm: Double? = null,
    val pressureHpa: Double? = null,
    val isDay: Boolean = true
)

@Serializable
data class HourlyWeather(
    val timeIso: String,
    val displayHour: String,
    val tempC: Double,
    val condition: WeatherCondition,
    val conditionText: String,
    val precipProbability: Int? = null
)

@Serializable
data class DailyWeather(
    val dateIso: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val condition: WeatherCondition,
    val conditionText: String,
    val precipProbability: Int? = null,
    val uvIndexMax: Double? = null
)

@Serializable
data class AirQuality(
    val aqi: Int,
    val category: String,
    val pm25: Double? = null,
    val pm10: Double? = null
)

@Serializable
data class LifeIndex(
    val type: String,
    val name: String,
    val category: String,
    val description: String
)

@Serializable
data class WeatherAlert(
    val title: String,
    val severity: String,
    val typeName: String,
    val text: String
)

@Serializable
data class WeatherBundle(
    val cityName: String,
    val providerName: String, // "和风天气" 或 "Open-Meteo"
    val updatedAtEpochMs: Long,
    val current: CurrentWeather,
    val hourly: List<HourlyWeather> = emptyList(),
    val daily: List<DailyWeather> = emptyList(),
    val airQuality: AirQuality? = null,
    val lifeIndices: List<LifeIndex> = emptyList(),
    val alerts: List<WeatherAlert> = emptyList(),
    val isFromCache: Boolean = false
)
