package com.chronoday.app.data.remote.qweather

import kotlinx.serialization.Serializable

@Serializable
data class QWeatherValueUnit(
    val value: Double = 0.0,
    val unit: String = ""
)

@Serializable
data class QWeatherConditionV1(
    val text: String = "",
    val code: String = "100"
)

@Serializable
data class QWeatherWindDirectionV1(
    val degree: Int? = null,
    val compass: String = ""
)

@Serializable
data class QWeatherWindV1(
    val direction: QWeatherWindDirectionV1? = null,
    val speed: QWeatherValueUnit? = null,
    val scale: Int? = null
)

@Serializable
data class QWeatherPrecipitationV1(
    val amount: QWeatherValueUnit? = null,
    val intensity: QWeatherValueUnit? = null,
    val probability: Double? = null,
    val type: String = "none"
)

@Serializable
data class QWeatherCurrentV1Response(
    val validTime: String = "",
    val condition: QWeatherConditionV1? = null,
    val temperature: QWeatherValueUnit? = null,
    val feelsLike: QWeatherValueUnit? = null,
    val humidity: Double? = null,
    val wind: QWeatherWindV1? = null,
    val windGust: QWeatherValueUnit? = null,
    val precipitation: QWeatherPrecipitationV1? = null,
    val pressure: QWeatherValueUnit? = null,
    val visibility: QWeatherValueUnit? = null,
    val dewPoint: QWeatherValueUnit? = null,
    val cloudCover: Double? = null,
    val uvIndex: Double? = null
)

@Serializable
data class QWeatherHourlyV1Response(
    val hours: List<QWeatherHourlyV1Item> = emptyList()
)

@Serializable
data class QWeatherHourlyV1Item(
    val forecastTime: String = "",
    val condition: QWeatherConditionV1? = null,
    val temperature: QWeatherValueUnit? = null,
    val feelsLike: QWeatherValueUnit? = null,
    val humidity: Double? = null,
    val wind: QWeatherWindV1? = null,
    val windGust: QWeatherValueUnit? = null,
    val precipitation: QWeatherPrecipitationV1? = null,
    val pressure: QWeatherValueUnit? = null,
    val visibility: QWeatherValueUnit? = null,
    val dewPoint: QWeatherValueUnit? = null,
    val cloudCover: Double? = null,
    val uvIndex: Double? = null
)

@Serializable
data class QWeatherDailyV1Response(
    val days: List<QWeatherDailyV1Item> = emptyList()
)

@Serializable
data class QWeatherDailyV1Item(
    val forecastStartTime: String = "",
    val forecastEndTime: String = "",
    val astro: QWeatherAstroV1? = null,
    val temperatureMax: QWeatherValueUnit? = null,
    val temperatureMin: QWeatherValueUnit? = null,
    val temperatureAvg: QWeatherValueUnit? = null,
    val uvIndexMax: Double? = null,
    val daytime: QWeatherDayPartV1? = null,
    val nighttime: QWeatherDayPartV1? = null
)

@Serializable
data class QWeatherAstroV1(
    val sunrise: String? = null,
    val sunset: String? = null,
    val astronomicalDawn: String? = null,
    val nauticalDawn: String? = null,
    val civilDawn: String? = null,
    val astronomicalDusk: String? = null,
    val nauticalDusk: String? = null,
    val civilDusk: String? = null,
    val solarNoon: String? = null,
    val solarMidnight: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonTransit: String? = null,
    val moonUnderfoot: String? = null,
    val moonPhase: String? = null
)

@Serializable
data class QWeatherDayPartV1(
    val forecastStartTime: String = "",
    val forecastEndTime: String = "",
    val condition: QWeatherConditionV1? = null,
    val temperatureMax: QWeatherValueUnit? = null,
    val temperatureMin: QWeatherValueUnit? = null,
    val humidity: Double? = null,
    val wind: QWeatherWindV1? = null,
    val windGustMax: QWeatherValueUnit? = null,
    val precipitation: QWeatherPrecipitationV1? = null,
    val cloudCover: Double? = null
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
    val weatherDaily: QWeatherHistoricalDaily? = null,
    val weatherHourly: List<QWeatherHistoricalHourly> = emptyList()
)

@Serializable
data class QWeatherHistoricalDaily(
    val date: String = "",
    val sunrise: String? = null,
    val sunset: String? = null,
    val moonrise: String? = null,
    val moonset: String? = null,
    val moonPhase: String? = null,
    val tempMax: String = "0",
    val tempMin: String = "0",
    val humidity: String? = null,
    val precip: String? = null,
    val pressure: String? = null
)

@Serializable
data class QWeatherHistoricalHourly(
    val time: String = "",
    val temp: String = "0",
    val icon: String = "100",
    val text: String = "",
    val windDir: String? = null,
    val windScale: String? = null,
    val windSpeed: String? = null,
    val humidity: String? = null,
    val precip: String? = null
)

@Serializable
data class QWeatherHistoricalAirResponse(
    val code: String = "",
    val airHourly: List<QWeatherHistoricalAirItem> = emptyList()
)

@Serializable
data class QWeatherHistoricalAirItem(
    val pubTime: String = "",
    val aqi: String = "0",
    val level: String = "",
    val category: String = "",
    val primary: String? = null,
    val pm10: String? = null,
    val pm2p5: String? = null,
    val no2: String? = null,
    val so2: String? = null,
    val co: String? = null,
    val o3: String? = null
)

// ==================== QWeather v1 Air Quality ====================

@Serializable
data class QWeatherAirV1Response(
    val indexes: List<QWeatherAirV1Index> = emptyList(),
    val pollutants: List<QWeatherAirV1Pollutant> = emptyList()
)

@Serializable
data class QWeatherAirDailyV1Response(
    val days: List<QWeatherAirDailyV1Item> = emptyList()
)

@Serializable
data class QWeatherAirDailyV1Item(
    val forecastStartTime: String = "",
    val forecastEndTime: String = "",
    val indexes: List<QWeatherAirV1Index> = emptyList()
)

@Serializable
data class QWeatherAirV1Index(
    val code: String = "",
    val name: String = "",
    val aqi: Int = 0,
    val aqiDisplay: String = "",
    val level: String = "",
    val category: String = "",
    val primaryPollutant: QWeatherAirV1PrimaryPollutant? = null,
    val health: QWeatherAirV1Health? = null
)

@Serializable
data class QWeatherAirV1PrimaryPollutant(
    val code: String = "",
    val name: String = "",
    val fullName: String = ""
)

@Serializable
data class QWeatherAirV1Health(
    val effect: String? = null,
    val advice: QWeatherAirV1Advice? = null
)

@Serializable
data class QWeatherAirV1Advice(
    val generalPopulation: String? = null,
    val sensitivePopulation: String? = null
)

@Serializable
data class QWeatherAirV1Pollutant(
    val code: String = "",
    val name: String = "",
    val concentration: QWeatherAirV1Concentration? = null
)

@Serializable
data class QWeatherAirV1Concentration(
    val value: Double? = null,
    val unit: String = ""
)

// ==================== QWeather v1 Weather Alert ====================

@Serializable
data class QWeatherAlertV1Response(
    val alerts: List<QWeatherAlertV1Item> = emptyList()
)

@Serializable
data class QWeatherAlertV1Item(
    val headline: String = "",
    val eventType: QWeatherAlertEventType? = null,
    val severity: String = "",
    val description: String = "",
    val title: String = "",
    val text: String = "",
    val issuedTime: String? = null,
    val expireTime: String? = null
)

@Serializable
data class QWeatherAlertEventType(
    val name: String = "",
    val code: String = ""
)
