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
    val sortOrder: Int = 0,
    /** 街道/路名附近提示（例如「文三路附近」），仅在系统 Geocoder 解析成功时有值 */
    val locationDetail: String = ""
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
    val windScale: String = "",
    val windGustKmh: Double? = null,
    val uvIndex: Double? = null,
    val visibilityKm: Double? = null,
    val pressureHpa: Double? = null,
    val precipMm: Double? = null,
    val precipIntensityMmH: Double? = null,
    val precipType: String? = null,
    val cloudPercent: Int? = null,
    val dewPointC: Double? = null,
    val isDay: Boolean = true
)

@Serializable
data class HourlyWeather(
    val timeIso: String,
    val displayHour: String,
    val tempC: Double,
    val feelsLikeC: Double? = null,
    val condition: WeatherCondition,
    val conditionText: String,
    val precipProbability: Int? = null,
    val windDir: String = "",
    val windScale: String = "",
    val humidityPercent: Int? = null,
    val precipMm: Double? = null,
    val precipType: String? = null
)

@Serializable
data class DailyWeather(
    val dateIso: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val tempAvgC: Double? = null,
    val condition: WeatherCondition,
    val conditionText: String,
    val precipProbability: Int? = null,
    val precipProbDay: Int? = null,
    val precipProbNight: Int? = null,
    val windGustMaxKmh: Double? = null,
    val uvIndexMax: Double? = null,
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: String? = null,
    val solarNoon: String? = null,
    val solarMidnight: String? = null,
    val civilDawn: String? = null,
    val civilDusk: String? = null,
    val nauticalDawn: String? = null,
    val nauticalDusk: String? = null,
    val astronomicalDawn: String? = null,
    val astronomicalDusk: String? = null,
    val moonTransit: String? = null,
    val moonUnderfoot: String? = null,
    val windDirDay: String? = null,
    val windScaleDay: String? = null,
    val textNight: String? = null,
    val windDirNight: String? = null,
    val windScaleNight: String? = null,
    val humidityPercent: Int? = null,
    val precipMm: Double? = null,
    val cloudPercent: Int? = null,
    val pressureHpa: Double? = null,
    val visibilityKm: Double? = null
)

@Serializable
data class AirQualityDaily(
    val dateIso: String,
    val aqi: Int,
    val category: String,
    val primary: String? = null
)

@Serializable
data class AirQuality(
    val aqi: Int,
    val category: String,
    val primary: String? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val no2: Double? = null,
    val so2: Double? = null,
    val co: Double? = null,
    val o3: Double? = null,
    val healthEffect: String? = null,
    val generalAdvice: String? = null,
    val sensitiveAdvice: String? = null,
    val dailyForecast: List<AirQualityDaily> = emptyList()
)

@Serializable
data class HistoricalAirPoint(
    val displayHour: String,
    val aqi: Int,
    val category: String = "",
    val primary: String? = null,
    val pm25: Double? = null,
    val pm10: Double? = null,
    val o3: Double? = null,
    val no2: Double? = null,
    val so2: Double? = null,
    val co: Double? = null
)

@Serializable
data class HistoricalDayWeather(
    val dateIso: String,
    val tempMaxC: Double,
    val tempMinC: Double,
    val humidityPercent: Int? = null,
    val precipMm: Double? = null,
    val pressureHpa: Double? = null,
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: String? = null,
    val hourly: List<HourlyWeather> = emptyList(),
    val airQuality: AirQuality? = null,
    val airHourly: List<HistoricalAirPoint> = emptyList()
)

@Serializable
data class MinutelyPoint(
    val timeIso: String,
    val displayTime: String,
    val precipMm: Double
)

@Serializable
data class MinutelyPrecip(
    val summary: String,
    val points: List<MinutelyPoint> = emptyList()
)

@Serializable
data class AstronomyInfo(
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: String? = null,
    val solarNoon: String? = null,
    val solarMidnight: String? = null,
    val civilDawn: String? = null,
    val civilDusk: String? = null,
    val nauticalDawn: String? = null,
    val nauticalDusk: String? = null,
    val astronomicalDawn: String? = null,
    val astronomicalDusk: String? = null,
    val moonTransit: String? = null,
    val moonUnderfoot: String? = null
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
    val text: String,
    val issuedTime: String? = null,
    val expireTime: String? = null
)

@Serializable
data class YesterdayComparison(
    val yesterdayMaxC: Double,
    val yesterdayMinC: Double,
    val diffMaxC: Double,
    val summary: String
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
    val minutelyPrecip: MinutelyPrecip? = null,
    val astronomy: AstronomyInfo? = null,
    val yesterdayComparison: YesterdayComparison? = null,
    val lifeIndices: List<LifeIndex> = emptyList(),
    val alerts: List<WeatherAlert> = emptyList(),
    val isFromCache: Boolean = false,
    // 分级缓存时间戳：各子接口按合理周期独立更新，避免每次刷新重复调用低频接口
    val nowUpdatedAtMs: Long = 0L,
    val minutelyUpdatedAtMs: Long = 0L,
    val alertUpdatedAtMs: Long = 0L,
    val airUpdatedAtMs: Long = 0L,
    val hourlyUpdatedAtMs: Long = 0L,
    val dailyUpdatedAtMs: Long = 0L,
    val airDailyDateYmd: String = ""
)
