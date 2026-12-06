package com.chronoday.app.data.remote.openmeteo

import com.chronoday.app.domain.model.AirQuality
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.CurrentWeather
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.domain.model.WeatherCondition
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

interface OpenMeteoRemoteSource {
    suspend fun fetchWeather(city: City): WeatherBundle
    suspend fun searchCities(keyword: String): List<City>
}

class OpenMeteoDataSource(
    private val api: OpenMeteoApi
) : OpenMeteoRemoteSource {

    override suspend fun fetchWeather(city: City): WeatherBundle = coroutineScope {
        val forecastDeferred = async {
            api.getForecast(latitude = city.latitude, longitude = city.longitude)
        }
        val airDeferred = async {
            runCatching { api.getAirQuality(latitude = city.latitude, longitude = city.longitude) }.getOrNull()
        }

        val forecast = forecastDeferred.await()
        val air = airDeferred.await()?.current
        val current = forecast.current ?: throw IllegalStateException("Open-Meteo 未返回实时天气数据")
        val currentCond = mapWmoCode(current.weatherCode)

        val nowPrefix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH"))
        val hourlyItems = forecast.hourly?.let { h ->
            val startIndex = h.time.indexOfFirst { it >= nowPrefix }.coerceAtLeast(0)
            val endIndex = (startIndex + 24).coerceAtMost(h.time.size)
            (startIndex until endIndex).map { i ->
                val code = h.weatherCode.getOrElse(i) { 0 }
                val cond = mapWmoCode(code)
                val timeStr = h.time[i]
                HourlyWeather(
                    timeIso = timeStr,
                    displayHour = timeStr.substringAfter('T', timeStr).take(5),
                    tempC = h.temperature2m.getOrElse(i) { 0.0 },
                    condition = cond,
                    conditionText = cond.displayName,
                    precipProbability = h.precipitationProbability.getOrNull(i)
                )
            }
        }.orEmpty()

        val dailyItems = forecast.daily?.let { d ->
            d.time.indices.take(7).map { i ->
                val code = d.weatherCode.getOrElse(i) { 0 }
                val cond = mapWmoCode(code)
                DailyWeather(
                    dateIso = d.time[i],
                    tempMaxC = d.temperature2mMax.getOrElse(i) { 0.0 },
                    tempMinC = d.temperature2mMin.getOrElse(i) { 0.0 },
                    condition = cond,
                    conditionText = cond.displayName,
                    precipProbability = d.precipitationProbabilityMax.getOrNull(i),
                    uvIndexMax = d.uvIndexMax.getOrNull(i),
                    sunrise = d.sunrise.getOrNull(i)?.substringAfter('T', "")?.take(5)?.takeIf { it.isNotBlank() },
                    sunset = d.sunset.getOrNull(i)?.substringAfter('T', "")?.take(5)?.takeIf { it.isNotBlank() }
                )
            }
        }.orEmpty()

        val firstDaily = dailyItems.firstOrNull()
        val astronomy = if (!firstDaily?.sunrise.isNullOrBlank() || !firstDaily?.sunset.isNullOrBlank()) {
            com.chronoday.app.domain.model.AstronomyInfo(
                sunrise = firstDaily?.sunrise,
                sunset = firstDaily?.sunset
            )
        } else {
            null
        }

        WeatherBundle(
            cityName = city.name,
            providerName = "Open-Meteo",
            updatedAtEpochMs = System.currentTimeMillis(),
            current = CurrentWeather(
                tempC = current.temperature2m,
                feelsLikeC = current.apparentTemperature,
                condition = currentCond,
                conditionText = currentCond.displayName,
                humidityPercent = current.relativeHumidity2m,
                windSpeedKmh = current.windSpeed10m,
                uvIndex = firstDaily?.uvIndexMax,
                pressureHpa = current.surfacePressure,
                isDay = current.isDay == 1
            ),
            hourly = hourlyItems,
            daily = dailyItems,
            airQuality = air?.usAqi?.let { aqi ->
                AirQuality(
                    aqi = aqi,
                    category = aqiCategory(aqi),
                    pm25 = air.pm25,
                    pm10 = air.pm10
                )
            },
            astronomy = astronomy,
            lifeIndices = emptyList(),
            alerts = emptyList(),
            isFromCache = false
        )
    }

    override suspend fun searchCities(keyword: String): List<City> {
        val resp = api.searchCities(name = keyword)
        return resp.results.map { item ->
            City(
                name = item.name,
                adminArea = item.admin1,
                country = item.country,
                latitude = item.latitude,
                longitude = item.longitude
            )
        }
    }

    companion object {
        fun mapWmoCode(code: Int): WeatherCondition = when (code) {
            0 -> WeatherCondition.CLEAR
            1, 2 -> WeatherCondition.PARTLY_CLOUDY
            3 -> WeatherCondition.CLOUDY
            45, 48 -> WeatherCondition.FOG
            51, 53, 55, 56, 57 -> WeatherCondition.DRIZZLE
            61, 63, 80, 81 -> WeatherCondition.RAIN
            65, 66, 67, 82 -> WeatherCondition.HEAVY_RAIN
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
            95, 96, 99 -> WeatherCondition.THUNDERSTORM
            else -> WeatherCondition.UNKNOWN
        }

        private fun aqiCategory(aqi: Int): String = when {
            aqi <= 50 -> "优"
            aqi <= 100 -> "良"
            aqi <= 150 -> "轻度污染"
            aqi <= 200 -> "中度污染"
            aqi <= 300 -> "重度污染"
            else -> "严重污染"
        }
    }
}
