package com.chronoday.app.data.remote.openmeteo

import com.chronoday.app.domain.model.AirQuality
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.CurrentWeather
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.LifeIndex
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.domain.model.WeatherCondition
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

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

        val nowPrefix = LocalDateTime.now().format(HOURLY_PREFIX_FORMATTER)
        var currentVisibilityKm: Double? = null
        val hourlyItems = forecast.hourly?.let { h ->
            val startIndex = h.time.indexOfFirst { it >= nowPrefix }.coerceAtLeast(0)
            currentVisibilityKm = h.visibility.getOrNull(startIndex)?.let { (it / 1000.0 * 10).roundToInt() / 10.0 }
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

        val todayIso = java.time.LocalDate.now().toString()
        val allDailyItems = forecast.daily?.let { d ->
            d.time.indices.map { i ->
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

        val yesterdayDaily = allDailyItems.firstOrNull { it.dateIso < todayIso }
        val dailyItems = allDailyItems.filter { it.dateIso >= todayIso }.ifEmpty { allDailyItems }.take(7)
        val firstDaily = dailyItems.firstOrNull()

        val yesterdayComparison = if (yesterdayDaily != null && firstDaily != null) {
            val diff = firstDaily.tempMaxC - yesterdayDaily.tempMaxC
            val absDiff = kotlin.math.abs(diff).roundToInt()
            val summary = when {
                diff >= 2.0 -> "今日最高温比昨天升高 ${absDiff}°C"
                diff <= -2.0 -> "今日最高温比昨天降低 ${absDiff}°C，注意保暖"
                else -> "今日气温与昨天基本持平"
            }
            com.chronoday.app.domain.model.YesterdayComparison(
                yesterdayMaxC = yesterdayDaily.tempMaxC,
                yesterdayMinC = yesterdayDaily.tempMinC,
                diffMaxC = diff,
                summary = summary
            )
        } else null

        val astronomy = if (!firstDaily?.sunrise.isNullOrBlank() || !firstDaily?.sunset.isNullOrBlank()) {
            AstronomyInfo(
                sunrise = firstDaily?.sunrise,
                sunset = firstDaily?.sunset
            )
        } else {
            null
        }

        val currentWeather = CurrentWeather(
            tempC = current.temperature2m,
            feelsLikeC = current.apparentTemperature,
            condition = currentCond,
            conditionText = currentCond.displayName,
            humidityPercent = current.relativeHumidity2m,
            windSpeedKmh = current.windSpeed10m,
            windDir = degreesToChineseDirection(current.windDirection10m),
            windScale = windSpeedToBeaufortScale(current.windSpeed10m),
            uvIndex = firstDaily?.uvIndexMax,
            visibilityKm = currentVisibilityKm,
            pressureHpa = current.surfacePressure,
            precipMm = current.precipitation,
            cloudPercent = current.cloudCover,
            dewPointC = current.dewPoint2m,
            isDay = current.isDay == 1
        )

        val derivedIndices = buildDerivedLifeIndices(
            current = currentWeather,
            todayPrecipProb = firstDaily?.precipProbability ?: 0
        )

        WeatherBundle(
            cityName = city.name,
            providerName = "Open-Meteo",
            updatedAtEpochMs = System.currentTimeMillis(),
            current = currentWeather,
            hourly = hourlyItems,
            daily = dailyItems,
            airQuality = air?.usAqi?.let { aqi ->
                AirQuality(
                    aqi = aqi,
                    category = aqiCategory(aqi),
                    pm25 = air.pm25,
                    pm10 = air.pm10,
                    no2 = air.nitrogenDioxide,
                    so2 = air.sulphurDioxide,
                    co = air.carbonMonoxide?.let { ((it / 1000.0) * 10).roundToInt() / 10.0 },
                    o3 = air.ozone
                )
            },
            astronomy = astronomy,
            yesterdayComparison = yesterdayComparison,
            lifeIndices = derivedIndices,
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

        private fun degreesToChineseDirection(deg: Double?): String {
            if (deg == null) return ""
            val dirs = arrayOf("北风", "东北风", "东风", "东南风", "南风", "西南风", "西风", "西北风")
            val index = (((deg % 360.0) + 360.0) % 360.0 / 45.0).roundToInt() % 8
            return dirs[index]
        }

        private fun windSpeedToBeaufortScale(kmh: Double): String = when {
            kmh < 1 -> "0"
            kmh < 6 -> "1"
            kmh < 12 -> "2"
            kmh < 20 -> "3"
            kmh < 29 -> "4"
            kmh < 39 -> "5"
            kmh < 50 -> "6"
            kmh < 62 -> "7"
            kmh < 75 -> "8"
            else -> "9+"
        }

        /**
         * 未配置和风天气 Key 时，根据 Open-Meteo 实时气象数据智能推算常用生活指数，保持页面信息同样丰满
         */
        private fun buildDerivedLifeIndices(
            current: CurrentWeather,
            todayPrecipProb: Int
        ): List<LifeIndex> {
            val t = current.feelsLikeC
            val uv = current.uvIndex ?: 0.0
            val rainy = todayPrecipProb >= 40 || current.condition in setOf(
                WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.THUNDERSTORM
            )

            val dressing = when {
                t < 5 -> "寒冷" to "建议穿着羽绒服、厚棉衣等保暖衣物。"
                t < 13 -> "较冷" to "建议穿着风衣、大衣或毛衣套装。"
                t < 20 -> "舒适" to "建议穿着长袖衬衫、薄外套或卫衣。"
                t < 27 -> "温暖" to "建议穿着短袖或轻薄透气衣物。"
                else -> "炎热" to "建议穿着清凉短袖，注意防暑降温。"
            }
            val uvAdvice = when {
                uv < 3 -> "弱" to "紫外线较弱，无需特别防护。"
                uv < 6 -> "中等" to "外出建议涂抹防晒霜或佩戴遮阳帽。"
                uv < 8 -> "较强" to "建议做好防晒措施，避免正午直晒。"
                else -> "极强" to "尽量减少正午户外停留，加强防晒。"
            }
            val sport = when {
                rainy -> "较不宜" to "今日有降水可能，建议室内运动。"
                t in 12.0..26.0 && current.windSpeedKmh < 25 -> "适宜" to "气温与风力舒适，非常适合户外锻炼。"
                else -> "较适宜" to "可根据体感适度调整户外运动时长。"
            }
            val carWash = if (rainy) {
                "不宜" to "预计有雨，洗车后易再次弄脏。"
            } else {
                "适宜" to "天气平稳无雨，适合洗车保持洁净。"
            }
            val comfort = when {
                t in 18.0..25.0 && current.humidityPercent in 35..65 -> "舒适" to "温湿度非常宜人，体感轻松惬意。"
                t < 10 -> "偏冷" to "气温偏低，注意添衣防寒。"
                t > 29 -> "闷热" to "气温较高，注意补充水分与通风。"
                else -> "较舒适" to "整体体感较为舒适，适合日常出行。"
            }
            val flu = when {
                t < 10 || rainy -> "较易发" to "降温或降雨易引起着凉，注意保暖。"
                else -> "少发" to "气象条件较稳定，感冒发生几率较低。"
            }

            return listOf(
                LifeIndex("3", "穿衣指数", dressing.first, dressing.second),
                LifeIndex("5", "紫外线指数", uvAdvice.first, uvAdvice.second),
                LifeIndex("1", "运动指数", sport.first, sport.second),
                LifeIndex("2", "洗车指数", carWash.first, carWash.second),
                LifeIndex("8", "舒适度指数", comfort.first, comfort.second),
                LifeIndex("9", "感冒指数", flu.first, flu.second)
            )
        }

        private val HOURLY_PREFIX_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH")
    }
}
