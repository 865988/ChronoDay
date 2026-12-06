package com.chronoday.app.data.remote.qweather

import com.chronoday.app.domain.model.AirQuality
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.CurrentWeather
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.LifeIndex
import com.chronoday.app.domain.model.MinutelyPoint
import com.chronoday.app.domain.model.MinutelyPrecip
import com.chronoday.app.domain.model.WeatherAlert
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.domain.model.WeatherCondition
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

interface QWeatherRemoteSource {
    suspend fun fetchWeather(city: City, apiKey: String, apiHost: String): WeatherBundle
    suspend fun searchCities(keyword: String, apiKey: String, apiHost: String): List<City>
    suspend fun testConnection(apiKey: String, apiHost: String): Result<String>
}

class QWeatherDataSource(
    private val api: QWeatherApi
) : QWeatherRemoteSource {

    override suspend fun fetchWeather(
        city: City,
        apiKey: String,
        apiHost: String
    ): WeatherBundle = coroutineScope {
        val baseUrl = normalizeHost(apiHost)
        val lonLat = String.format(Locale.US, "%.2f,%.2f", city.longitude, city.latitude)
        val locParam = city.qweatherLocationId?.takeIf { it.isNotBlank() } ?: lonLat
        val todayYmd = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        val yesterdayYmd = LocalDate.now().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)

        val nowDeferred = async { api.getWeatherNow("$baseUrl/v7/weather/now", apiKey, locParam) }
        val hourlyDeferred = async { runCatching { api.getWeather24h("$baseUrl/v7/weather/24h", apiKey, locParam) }.getOrNull() }
        val dailyDeferred = async { runCatching { api.getWeather7d("$baseUrl/v7/weather/7d", apiKey, locParam) }.getOrNull() }
        val minutelyDeferred = async { runCatching { api.getMinutely5m("$baseUrl/v7/minutely/5m", apiKey, lonLat) }.getOrNull() }
        val airDeferred = async { runCatching { api.getAirNow("$baseUrl/v7/air/now", apiKey, locParam) }.getOrNull() }
        val sunDeferred = async { runCatching { api.getAstronomySun("$baseUrl/v7/astronomy/sun", apiKey, locParam, todayYmd) }.getOrNull() }
        val moonDeferred = async { runCatching { api.getAstronomyMoon("$baseUrl/v7/astronomy/moon", apiKey, locParam, todayYmd) }.getOrNull() }
        val historyDeferred = async { runCatching { api.getHistoricalWeather("$baseUrl/v7/historical/weather", apiKey, locParam, yesterdayYmd) }.getOrNull() }
        val indicesDeferred = async { runCatching { api.getIndices1d("$baseUrl/v7/indices/1d", apiKey, locParam) }.getOrNull() }
        val warningDeferred = async { runCatching { api.getWarningNow("$baseUrl/v7/warning/now", apiKey, locParam) }.getOrNull() }

        val nowResp = nowDeferred.await()
        if (nowResp.code != "200" || nowResp.now == null) {
            throw IllegalStateException("和风天气返回错误码: ${nowResp.code}")
        }
        val now = nowResp.now
        val hourlyList = hourlyDeferred.await()?.takeIf { it.code == "200" }?.hourly.orEmpty()
        val dailyList = dailyDeferred.await()?.takeIf { it.code == "200" }?.daily.orEmpty()
        val minutelyResp = minutelyDeferred.await()?.takeIf { it.code == "200" }
        val airNow = airDeferred.await()?.takeIf { it.code == "200" }?.now
        val sunResp = sunDeferred.await()?.takeIf { it.code == "200" }
        val moonResp = moonDeferred.await()?.takeIf { it.code == "200" }
        val historyDaily = historyDeferred.await()?.takeIf { it.code == "200" }?.weatherDaily
        val indicesList = indicesDeferred.await()?.takeIf { it.code == "200" }?.daily.orEmpty()
        val warningsList = warningDeferred.await()?.takeIf { it.code == "200" }?.warning.orEmpty()

        val firstDaily = dailyList.firstOrNull()
        val yesterdayComparison = if (historyDaily != null && firstDaily != null) {
            val yMax = historyDaily.tempMax.toDoubleOrNull()
            val yMin = historyDaily.tempMin.toDoubleOrNull()
            val tMax = firstDaily.tempMax.toDoubleOrNull()
            if (yMax != null && yMin != null && tMax != null) {
                val diff = tMax - yMax
                val absDiff = kotlin.math.abs(diff).toInt()
                val summary = when {
                    diff >= 2.0 -> "今日最高温比昨天升高 ${absDiff}°C"
                    diff <= -2.0 -> "今日最高温比昨天降低 ${absDiff}°C，注意保暖"
                    else -> "今日气温与昨天基本持平"
                }
                com.chronoday.app.domain.model.YesterdayComparison(
                    yesterdayMaxC = yMax,
                    yesterdayMinC = yMin,
                    diffMaxC = diff,
                    summary = summary
                )
            } else null
        } else null
        val astronomy = AstronomyInfo(
            sunrise = extractHourMinute(sunResp?.sunrise) ?: firstDaily?.sunrise,
            sunset = extractHourMinute(sunResp?.sunset) ?: firstDaily?.sunset,
            moonrise = extractHourMinute(moonResp?.moonrise) ?: firstDaily?.moonrise,
            moonset = extractHourMinute(moonResp?.moonset) ?: firstDaily?.moonset,
            moonPhase = moonResp?.moonPhase?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
                ?: firstDaily?.moonPhase
        ).takeIf { !it.sunrise.isNullOrBlank() || !it.sunset.isNullOrBlank() || !it.moonPhase.isNullOrBlank() }

        val minutely = minutelyResp?.takeIf { it.summary.isNotBlank() || it.minutely.isNotEmpty() }?.let { m ->
            MinutelyPrecip(
                summary = m.summary,
                points = m.minutely.map { pt ->
                    MinutelyPoint(
                        timeIso = pt.fxTime,
                        displayTime = extractHour(pt.fxTime),
                        precipMm = pt.precip.toDoubleOrNull() ?: 0.0
                    )
                }
            )
        }

        WeatherBundle(
            cityName = city.name,
            providerName = "和风天气",
            updatedAtEpochMs = System.currentTimeMillis(),
            current = CurrentWeather(
                tempC = now.temp.toDoubleOrNull() ?: 0.0,
                feelsLikeC = now.feelsLike.toDoubleOrNull() ?: (now.temp.toDoubleOrNull() ?: 0.0),
                condition = mapQWeatherIcon(now.icon),
                conditionText = now.text.ifBlank { mapQWeatherIcon(now.icon).displayName },
                humidityPercent = now.humidity.toIntOrNull() ?: 0,
                windSpeedKmh = now.windSpeed.toDoubleOrNull() ?: 0.0,
                windDir = now.windDir,
                windScale = now.windScale,
                uvIndex = firstDaily?.uvIndex?.toDoubleOrNull(),
                visibilityKm = now.vis.toDoubleOrNull(),
                pressureHpa = now.pressure.toDoubleOrNull(),
                precipMm = now.precip?.toDoubleOrNull(),
                cloudPercent = now.cloud?.toIntOrNull(),
                dewPointC = now.dew?.toDoubleOrNull(),
                isDay = !now.icon.startsWith("15")
            ),
            hourly = hourlyList.take(24).map { item ->
                HourlyWeather(
                    timeIso = item.fxTime,
                    displayHour = extractHour(item.fxTime),
                    tempC = item.temp.toDoubleOrNull() ?: 0.0,
                    condition = mapQWeatherIcon(item.icon),
                    conditionText = item.text,
                    precipProbability = item.pop?.toIntOrNull()
                )
            },
            daily = dailyList.take(7).map { item ->
                DailyWeather(
                    dateIso = item.fxDate,
                    tempMaxC = item.tempMax.toDoubleOrNull() ?: 0.0,
                    tempMinC = item.tempMin.toDoubleOrNull() ?: 0.0,
                    condition = mapQWeatherIcon(item.iconDay),
                    conditionText = item.textDay,
                    uvIndexMax = item.uvIndex?.toDoubleOrNull(),
                    sunrise = item.sunrise,
                    sunset = item.sunset,
                    moonPhase = item.moonPhase,
                    windDirDay = item.windDirDay,
                    windScaleDay = item.windScaleDay,
                    humidityPercent = item.humidity?.toIntOrNull()
                )
            },
            airQuality = airNow?.let {
                AirQuality(
                    aqi = it.aqi.toIntOrNull() ?: 0,
                    category = it.category.ifBlank { "良" },
                    primary = it.primary?.takeIf { p -> p.isNotBlank() && p != "NA" },
                    pm25 = it.pm2p5?.toDoubleOrNull(),
                    pm10 = it.pm10?.toDoubleOrNull(),
                    no2 = it.no2?.toDoubleOrNull(),
                    so2 = it.so2?.toDoubleOrNull(),
                    co = it.co?.toDoubleOrNull(),
                    o3 = it.o3?.toDoubleOrNull()
                )
            },
            minutelyPrecip = minutely,
            astronomy = astronomy,
            yesterdayComparison = yesterdayComparison,
            lifeIndices = indicesList.map {
                LifeIndex(
                    type = it.type,
                    name = it.name,
                    category = it.category,
                    description = it.text
                )
            },
            alerts = warningsList.map {
                WeatherAlert(
                    title = it.title,
                    severity = it.severity,
                    typeName = it.typeName,
                    text = it.text
                )
            },
            isFromCache = false
        )
    }

    override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String): List<City> {
        val baseUrl = normalizeHost(apiHost)
        val geoUrl = if (baseUrl.contains("devapi.qweather.com") || baseUrl.contains("api.qweather.com")) {
            "https://geoapi.qweather.com/v2/city/lookup"
        } else {
            "$baseUrl/geo/v2/city/lookup"
        }
        val resp = api.lookupCity(geoUrl, apiKey, keyword)
        if (resp.code != "200") return emptyList()
        return resp.location.map { item ->
            City(
                name = item.name,
                adminArea = item.adm1.ifBlank { item.adm2 },
                country = item.country,
                latitude = item.lat.toDoubleOrNull() ?: 0.0,
                longitude = item.lon.toDoubleOrNull() ?: 0.0,
                qweatherLocationId = item.id
            )
        }
    }

    override suspend fun testConnection(apiKey: String, apiHost: String): Result<String> {
        return runCatching {
            val baseUrl = normalizeHost(apiHost)
            val resp = api.getWeatherNow("$baseUrl/v7/weather/now", apiKey, "101010100")
            if (resp.code == "200" && resp.now != null) {
                "连接成功（北京当前 ${resp.now.temp}°C ${resp.now.text}）"
            } else {
                error("接口返回错误码: ${resp.code}")
            }
        }
    }

    companion object {
        fun normalizeHost(host: String): String {
            val trimmed = host.trim().trimEnd('/')
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        private fun extractHour(fxTime: String): String {
            val tIndex = fxTime.indexOf('T')
            return if (tIndex >= 0 && fxTime.length >= tIndex + 6) {
                fxTime.substring(tIndex + 1, tIndex + 6)
            } else {
                fxTime.takeLast(5)
            }
        }

        private fun extractHourMinute(iso: String?): String? {
            if (iso.isNullOrBlank()) return null
            val tIndex = iso.indexOf('T')
            return if (tIndex >= 0 && iso.length >= tIndex + 6) {
                iso.substring(tIndex + 1, tIndex + 6)
            } else if (iso.length >= 5 && iso.contains(':')) {
                iso.take(5)
            } else {
                null
            }
        }

        fun mapQWeatherIcon(code: String): WeatherCondition {
            val num = code.toIntOrNull() ?: return WeatherCondition.UNKNOWN
            return when (num) {
                100, 150 -> WeatherCondition.CLEAR
                101, 102, 103, 151, 152, 153 -> WeatherCondition.PARTLY_CLOUDY
                104 -> WeatherCondition.CLOUDY
                300, 301, 305, 309, 350 -> WeatherCondition.DRIZZLE
                302, 303, 304 -> WeatherCondition.THUNDERSTORM
                306, 314, 399 -> WeatherCondition.RAIN
                307, 308, 310, 311, 312, 315, 316, 317, 318, 351 -> WeatherCondition.HEAVY_RAIN
                in 400..499 -> WeatherCondition.SNOW
                in 500..515 -> WeatherCondition.FOG
                else -> WeatherCondition.UNKNOWN
            }
        }
    }
}
