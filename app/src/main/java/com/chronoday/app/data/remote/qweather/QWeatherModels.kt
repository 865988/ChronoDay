package com.chronoday.app.data.remote.qweather

import kotlinx.serialization.Serializable

@Serializable
data class QWeatherNowResponse(
    val code: String = "",
    val now: QWeatherNow? = null
)

@Serializable
data class QWeatherNow(
    val temp: String = "0",
    val feelsLike: String = "0",
    val icon: String = "100",
    val text: String = "",
    val windDir: String = "",
    val windScale: String = "",
    val windSpeed: String = "0",
    val humidity: String = "0",
    val precip: String? = null,
    val pressure: String = "0",
    val vis: String = "0",
    val cloud: String? = null,
    val dew: String? = null
)

@Serializable
data class QWeatherHourlyResponse(
    val code: String = "",
    val hourly: List<QWeatherHourlyItem> = emptyList()
)

@Serializable
data class QWeatherHourlyItem(
    val fxTime: String = "",
    val temp: String = "0",
    val icon: String = "100",
    val text: String = "",
    val pop: String? = null
)

@Serializable
data class QWeatherDailyResponse(
    val code: String = "",
    val daily: List<QWeatherDailyItem> = emptyList()
)

@Serializable
data class QWeatherDailyItem(
    val fxDate: String = "",
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: String? = null,
    val tempMax: String = "0",
    val tempMin: String = "0",
    val iconDay: String = "100",
    val textDay: String = "",
    val windDirDay: String? = null,
    val windScaleDay: String? = null,
    val humidity: String? = null,
    val uvIndex: String? = null
)

@Serializable
data class QWeatherAirResponse(
    val code: String = "",
    val now: QWeatherAirNow? = null
)

@Serializable
data class QWeatherAirNow(
    val aqi: String = "0",
    val category: String = "",
    val primary: String? = null,
    val pm2p5: String? = null,
    val pm10: String? = null,
    val no2: String? = null,
    val so2: String? = null,
    val co: String? = null,
    val o3: String? = null
)

@Serializable
data class QWeatherMinutelyResponse(
    val code: String = "",
    val summary: String = "",
    val minutely: List<QWeatherMinutelyItem> = emptyList()
)

@Serializable
data class QWeatherMinutelyItem(
    val fxTime: String = "",
    val precip: String = "0.0"
)

@Serializable
data class QWeatherSunResponse(
    val code: String = "",
    val sunrise: String? = null,
    val sunset: String? = null
)

@Serializable
data class QWeatherMoonResponse(
    val code: String = "",
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: List<QWeatherMoonPhaseItem> = emptyList()
)

@Serializable
data class QWeatherMoonPhaseItem(
    val name: String = ""
)

@Serializable
data class QWeatherIndicesResponse(
    val code: String = "",
    val daily: List<QWeatherIndexItem> = emptyList()
)

@Serializable
data class QWeatherIndexItem(
    val type: String = "",
    val name: String = "",
    val category: String = "",
    val text: String = ""
)

@Serializable
data class QWeatherWarningResponse(
    val code: String = "",
    val warning: List<QWeatherWarningItem> = emptyList()
)

@Serializable
data class QWeatherWarningItem(
    val title: String = "",
    val severity: String = "",
    val typeName: String = "",
    val text: String = ""
)

@Serializable
data class QWeatherGeoResponse(
    val code: String = "",
    val location: List<QWeatherGeoItem> = emptyList()
)

@Serializable
data class QWeatherGeoItem(
    val name: String = "",
    val id: String = "",
    val lat: String = "0",
    val lon: String = "0",
    val adm1: String = "",
    val adm2: String = "",
    val country: String = ""
)

@Serializable
data class QWeatherHistoricalResponse(
    val code: String = "",
    val weatherDaily: QWeatherHistoricalDaily? = null
)

@Serializable
data class QWeatherHistoricalDaily(
    val date: String = "",
    val tempMax: String = "0",
    val tempMin: String = "0"
)
