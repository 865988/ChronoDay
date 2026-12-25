package com.chronoday.app.data.remote.qweather

import com.chronoday.app.domain.model.AirQuality
import com.chronoday.app.domain.model.AirQualityDaily
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.CurrentWeather
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HistoricalDayWeather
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
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

interface QWeatherRemoteSource {
    suspend fun fetchWeather(
        city: City,
        apiKey: String,
        apiHost: String,
        sameDayCache: WeatherBundle? = null,
        cachedBundle: WeatherBundle? = sameDayCache,
        forceRefreshHighFreq: Boolean = false
    ): WeatherBundle
    suspend fun searchCities(keyword: String, apiKey: String, apiHost: String): List<City>
    suspend fun testConnection(apiKey: String, apiHost: String): Result<String>
    suspend fun fetchHistoricalDay(
        city: City,
        date: LocalDate,
        apiKey: String,
        apiHost: String
    ): Result<HistoricalDayWeather> = Result.failure(UnsupportedOperationException("不支持历史天气查询"))
}

private data class DailyStaticCacheEntry(
    val dateYmd: String,
    val astronomy: AstronomyInfo?,
    val yesterdayComparison: com.chronoday.app.domain.model.YesterdayComparison?,
    val lifeIndices: List<LifeIndex>
)

class QWeatherDataSource(
    private val api: QWeatherApi
) : QWeatherRemoteSource {

    private val dailyStaticCache = java.util.concurrent.ConcurrentHashMap<String, DailyStaticCacheEntry>()

    override suspend fun fetchWeather(
        city: City,
        apiKey: String,
        apiHost: String,
        sameDayCache: WeatherBundle?,
        cachedBundle: WeatherBundle?,
        forceRefreshHighFreq: Boolean
    ): WeatherBundle = coroutineScope {
        val nowMs = System.currentTimeMillis()
        val baseUrl = normalizeHost(apiHost)
        val lonLat = String.format(Locale.US, "%.2f,%.2f", city.longitude, city.latitude)
        val latStr = String.format(Locale.US, "%.2f", city.latitude)
        val lonStr = String.format(Locale.US, "%.2f", city.longitude)
        val locParam = city.qweatherLocationId?.takeIf { it.isNotBlank() } ?: lonLat
        val todayYmd = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        val yesterdayYmd = LocalDate.now().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)

        val prev = (cachedBundle ?: sameDayCache)?.takeIf { it.providerName == "和风天气" }
        val prevFallbackTs = prev?.updatedAtEpochMs ?: 0L
        fun moduleTs(ts: Long): Long = if (ts > 0L) ts else prevFallbackTs

        val isRainyPrev = prev != null && (
            prev.minutelyPrecip?.points?.any { it.precipMm > 0.0 } == true ||
                prev.current.condition in RAINY_CONDITIONS
            )
        val minutelyTtlMs = if (isRainyPrev) TTL_MINUTELY_RAIN_MS else TTL_MINUTELY_DRY_MS

        val needNow = forceRefreshHighFreq || prev == null || (nowMs - moduleTs(prev.nowUpdatedAtMs)) >= TTL_NOW_MS
        val needMinutely = forceRefreshHighFreq || prev?.minutelyPrecip == null ||
            (nowMs - moduleTs(prev.minutelyUpdatedAtMs)) >= minutelyTtlMs
        val needAlert = forceRefreshHighFreq || prev == null || (nowMs - moduleTs(prev.alertUpdatedAtMs)) >= TTL_ALERT_MS
        val needAirCurrent = prev?.airQuality == null || (nowMs - moduleTs(prev.airUpdatedAtMs)) >= TTL_AIR_CURRENT_MS
        val needAirDaily = prev?.airQuality?.dailyForecast.isNullOrEmpty() || prev?.airDailyDateYmd != todayYmd
        val needHourly = prev?.hourly.isNullOrEmpty() || (nowMs - moduleTs(prev.hourlyUpdatedAtMs)) >= TTL_HOURLY_MS
        val needDaily = prev?.daily.isNullOrEmpty() || (nowMs - moduleTs(prev.dailyUpdatedAtMs)) >= TTL_DAILY_MS

        // 当日低频变化数据（日出日落、月出月落、昨日对比、生活指数）按天缓存，同一天后续刷新跳过重复请求
        val dailyCacheKey = "$locParam|$todayYmd"
        val memEntry = dailyStaticCache[dailyCacheKey]
        val cachedAstronomy = memEntry?.astronomy ?: sameDayCache?.astronomy
        val hasCachedSun = !cachedAstronomy?.sunrise.isNullOrBlank() && !cachedAstronomy?.sunset.isNullOrBlank()
        val hasCachedMoon = !cachedAstronomy?.moonrise.isNullOrBlank() ||
            !cachedAstronomy?.moonset.isNullOrBlank() ||
            !cachedAstronomy?.moonPhase.isNullOrBlank()
        val cachedYesterday = memEntry?.yesterdayComparison ?: sameDayCache?.yesterdayComparison
        val cachedIndices = memEntry?.lifeIndices?.takeIf { it.isNotEmpty() }
            ?: sameDayCache?.lifeIndices?.takeIf { it.isNotEmpty() }

        val nowDeferred = async {
            if (!needNow) null
            else api.getWeatherCurrentV1("$baseUrl/weather/v1/current/$latStr/$lonStr", apiKey)
        }
        val hourlyDeferred = async {
            if (!needHourly) null
            else runCatching {
                api.getWeatherHourlyV1("$baseUrl/weather/v1/hourly/$latStr/$lonStr", apiKey, hours = 24)
            }.getOrNull()
        }
        val dailyDeferred = async {
            if (!needDaily) null
            else runCatching {
                api.getWeatherDailyV1("$baseUrl/weather/v1/daily/$latStr/$lonStr", apiKey, days = 15)
            }.getOrNull()
        }
        val minutelyDeferred = async {
            if (!needMinutely) null
            else runCatching { api.getMinutely5m("$baseUrl/v7/minutely/5m", apiKey, lonLat) }.getOrNull()
        }
        val airV1Deferred = async {
            if (!needAirCurrent) null
            else runCatching { api.getAirCurrentV1("$baseUrl/airquality/v1/current/$latStr/$lonStr", apiKey) }.getOrNull()
        }
        val airDailyV1Deferred = async {
            if (!needAirDaily) null
            else runCatching { api.getAirDailyV1("$baseUrl/airquality/v1/daily/$latStr/$lonStr", apiKey) }.getOrNull()
        }
        val sunDeferred = async {
            // 每日预报 v1 已内置完整 astro（日出日落、月升月落、月相），仅在未请求 daily 且无缓存时补充
            if (hasCachedSun || needDaily) null
            else runCatching { api.getAstronomySun("$baseUrl/v7/astronomy/sun", apiKey, locParam, todayYmd) }.getOrNull()
        }
        val moonDeferred = async {
            if (hasCachedMoon || needDaily) null
            else runCatching { api.getAstronomyMoon("$baseUrl/v7/astronomy/moon", apiKey, locParam, todayYmd) }.getOrNull()
        }
        val historyDeferred = async {
            if (cachedYesterday != null) {
                null
            } else {
                val histLoc = city.qweatherLocationId?.takeIf { it.isNotBlank() }
                    ?: resolveLocationId(baseUrl, apiKey, lonLat)
                if (histLoc != null) {
                    runCatching { api.getHistoricalWeather("$baseUrl/v7/historical/weather", apiKey, histLoc, yesterdayYmd) }.getOrNull()
                } else {
                    null
                }
            }
        }
        val indicesDeferred = async {
            if (cachedIndices != null) null
            else runCatching { api.getIndices1d("$baseUrl/v7/indices/1d", apiKey, locParam) }.getOrNull()
        }
        val alertV1Deferred = async {
            if (!needAlert) null
            else runCatching { api.getWeatherAlertV1("$baseUrl/weatheralert/v1/current/$latStr/$lonStr", apiKey) }.getOrNull()
        }

        val fetchedNow = nowDeferred.await()
        if (needNow && fetchedNow?.temperature == null) {
            throw IllegalStateException("和风天气 v1 实时接口返回为空")
        }
        val fetchedHourlyList = hourlyDeferred.await()?.hours.orEmpty()
        val fetchedDailyList = dailyDeferred.await()?.days.orEmpty()
        val minutelyResp = minutelyDeferred.await()?.takeIf { it.code == "200" }
        val airV1 = airV1Deferred.await()
        val airDailyV1 = airDailyV1Deferred.await()
        val sunResp = sunDeferred.await()?.takeIf { it.code == "200" }
        val moonResp = moonDeferred.await()?.takeIf { it.code == "200" }
        val historyDaily = historyDeferred.await()?.takeIf { it.code == "200" }?.weatherDaily
        val fetchedIndicesList = indicesDeferred.await()?.takeIf { it.code == "200" }?.daily.orEmpty()
        val alertV1 = alertV1Deferred.await()

        val resolvedHourly = if (needHourly && fetchedHourlyList.isNotEmpty()) {
            fetchedHourlyList.take(24).map { item ->
                val localIso = normalizeLocalIso(item.forecastTime) ?: item.forecastTime
                val cond = mapQWeatherIcon(item.condition?.code.orEmpty())
                HourlyWeather(
                    timeIso = localIso,
                    displayHour = extractHour(localIso),
                    tempC = item.temperature?.value ?: 0.0,
                    feelsLikeC = item.feelsLike?.value,
                    condition = cond,
                    conditionText = item.condition?.text.orEmpty().ifBlank { cond.displayName },
                    precipProbability = toPercent(item.precipitation?.probability),
                    windDir = mapCompassToChinese(item.wind?.direction?.compass),
                    windScale = item.wind?.scale?.toString().orEmpty(),
                    humidityPercent = toPercent(item.humidity),
                    precipMm = item.precipitation?.amount?.value,
                    precipType = mapPrecipTypeToChinese(item.precipitation?.type)
                )
            }
        } else {
            prev?.hourly.orEmpty()
        }
        val resolvedHourlyTs = if (needHourly && fetchedHourlyList.isNotEmpty()) nowMs else moduleTs(prev?.hourlyUpdatedAtMs ?: 0L)

        val resolvedDaily = if (needDaily && fetchedDailyList.isNotEmpty()) {
            fetchedDailyList.take(15).map { item ->
                val dateAnchor = item.daytime?.forecastStartTime?.takeIf { it.isNotBlank() } ?: item.forecastStartTime
                val dayCond = mapQWeatherIcon(item.daytime?.condition?.code ?: item.nighttime?.condition?.code ?: "100")
                val precipTotal = if (item.daytime?.precipitation?.amount != null || item.nighttime?.precipitation?.amount != null) {
                    (item.daytime?.precipitation?.amount?.value ?: 0.0) +
                        (item.nighttime?.precipitation?.amount?.value ?: 0.0)
                } else {
                    null
                }
                val probDay = toPercent(item.daytime?.precipitation?.probability)
                val probNight = toPercent(item.nighttime?.precipitation?.probability)
                val gustCandidates = listOfNotNull(
                    item.daytime?.windGustMax?.let { toWindSpeedKmh(it) },
                    item.nighttime?.windGustMax?.let { toWindSpeedKmh(it) }
                )
                val maxGust = gustCandidates.maxOrNull()?.takeIf { it > 0.0 }
                DailyWeather(
                    dateIso = extractLocalDate(dateAnchor),
                    tempMaxC = item.temperatureMax?.value ?: item.daytime?.temperatureMax?.value ?: 0.0,
                    tempMinC = item.temperatureMin?.value ?: item.nighttime?.temperatureMin?.value ?: 0.0,
                    tempAvgC = item.temperatureAvg?.value,
                    condition = dayCond,
                    conditionText = item.daytime?.condition?.text.orEmpty().ifBlank { dayCond.displayName },
                    precipProbability = listOfNotNull(probDay, probNight).maxOrNull(),
                    precipProbDay = probDay,
                    precipProbNight = probNight,
                    windGustMaxKmh = maxGust,
                    uvIndexMax = item.uvIndexMax,
                    sunrise = extractHourMinute(normalizeLocalIso(item.astro?.sunrise)),
                    sunset = extractHourMinute(normalizeLocalIso(item.astro?.sunset)),
                    moonrise = extractHourMinute(normalizeLocalIso(item.astro?.moonrise)),
                    moonset = extractHourMinute(normalizeLocalIso(item.astro?.moonset)),
                    moonPhase = mapMoonPhaseV1ToChinese(item.astro?.moonPhase),
                    solarNoon = extractHourMinute(normalizeLocalIso(item.astro?.solarNoon)),
                    solarMidnight = extractHourMinute(normalizeLocalIso(item.astro?.solarMidnight)),
                    civilDawn = extractHourMinute(normalizeLocalIso(item.astro?.civilDawn)),
                    civilDusk = extractHourMinute(normalizeLocalIso(item.astro?.civilDusk)),
                    nauticalDawn = extractHourMinute(normalizeLocalIso(item.astro?.nauticalDawn)),
                    nauticalDusk = extractHourMinute(normalizeLocalIso(item.astro?.nauticalDusk)),
                    astronomicalDawn = extractHourMinute(normalizeLocalIso(item.astro?.astronomicalDawn)),
                    astronomicalDusk = extractHourMinute(normalizeLocalIso(item.astro?.astronomicalDusk)),
                    moonTransit = extractHourMinute(normalizeLocalIso(item.astro?.moonTransit)),
                    moonUnderfoot = extractHourMinute(normalizeLocalIso(item.astro?.moonUnderfoot)),
                    windDirDay = mapCompassToChinese(item.daytime?.wind?.direction?.compass).takeIf { it.isNotBlank() },
                    windScaleDay = item.daytime?.wind?.scale?.toString(),
                    textNight = item.nighttime?.condition?.text?.takeIf { it.isNotBlank() },
                    windDirNight = mapCompassToChinese(item.nighttime?.wind?.direction?.compass).takeIf { it.isNotBlank() },
                    windScaleNight = item.nighttime?.wind?.scale?.toString(),
                    humidityPercent = toPercent(item.daytime?.humidity ?: item.nighttime?.humidity),
                    precipMm = precipTotal,
                    cloudPercent = toPercent(item.daytime?.cloudCover ?: item.nighttime?.cloudCover),
                    pressureHpa = null,
                    visibilityKm = null
                )
            }
        } else {
            prev?.daily.orEmpty()
        }
        val resolvedDailyTs = if (needDaily && fetchedDailyList.isNotEmpty()) nowMs else moduleTs(prev?.dailyUpdatedAtMs ?: 0L)

        val airQuality: AirQuality? = if (!needAirCurrent) {
            val cachedAir = prev.airQuality
            if (needAirDaily && airDailyV1 != null) {
                val mappedDaily = mapAirDailyV1(airDailyV1)
                if (mappedDaily.isNotEmpty()) cachedAir.copy(dailyForecast = mappedDaily) else cachedAir
            } else {
                cachedAir
            }
        } else {
            val freshAir = mapAirQualityV1(airV1, airDailyV1)
            if (freshAir != null && freshAir.dailyForecast.isEmpty() && !prev?.airQuality?.dailyForecast.isNullOrEmpty()) {
                freshAir.copy(dailyForecast = prev!!.airQuality!!.dailyForecast)
            } else {
                freshAir ?: prev?.airQuality
            }
        }
        val resolvedAirTs = if (needAirCurrent && airQuality != null) nowMs else moduleTs(prev?.airUpdatedAtMs ?: 0L)
        val resolvedAirDailyDate = if (!airQuality?.dailyForecast.isNullOrEmpty()) {
            if (needAirDaily && airDailyV1 != null) todayYmd else (prev?.airDailyDateYmd?.takeIf { it.isNotBlank() } ?: todayYmd)
        } else {
            prev?.airDailyDateYmd.orEmpty()
        }

        val alerts: List<WeatherAlert> = if (!needAlert) {
            prev?.alerts.orEmpty()
        } else {
            alertV1?.alerts.orEmpty().map { item ->
                val resolvedTitle = item.headline.ifBlank { item.title }
                val resolvedText = item.description.ifBlank { item.text }
                val resolvedType = item.eventType?.name.orEmpty().ifBlank { resolvedTitle }
                WeatherAlert(
                    title = resolvedTitle,
                    severity = item.severity,
                    typeName = resolvedType,
                    text = resolvedText,
                    issuedTime = formatShortMonthDayTime(item.issuedTime),
                    expireTime = formatShortMonthDayTime(item.expireTime)
                )
            }
        }
        val resolvedAlertTs = if (needAlert) nowMs else moduleTs(prev?.alertUpdatedAtMs ?: 0L)

        val firstDaily = resolvedDaily.firstOrNull()
        val yesterdayComparison = cachedYesterday ?: if (historyDaily != null && firstDaily != null) {
            val yMax = historyDaily.tempMax.toDoubleOrNull()
            val yMin = historyDaily.tempMin.toDoubleOrNull()
            val tMax = firstDaily.tempMaxC
            if (yMax != null && yMin != null) {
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
            sunrise = firstDaily?.sunrise?.takeIf { it.isNotBlank() }
                ?: cachedAstronomy?.sunrise?.takeIf { it.isNotBlank() }
                ?: extractHourMinute(sunResp?.sunrise),
            sunset = firstDaily?.sunset?.takeIf { it.isNotBlank() }
                ?: cachedAstronomy?.sunset?.takeIf { it.isNotBlank() }
                ?: extractHourMinute(sunResp?.sunset),
            moonrise = firstDaily?.moonrise?.takeIf { it.isNotBlank() }
                ?: cachedAstronomy?.moonrise?.takeIf { it.isNotBlank() }
                ?: extractHourMinute(moonResp?.moonrise),
            moonset = firstDaily?.moonset?.takeIf { it.isNotBlank() }
                ?: cachedAstronomy?.moonset?.takeIf { it.isNotBlank() }
                ?: extractHourMinute(moonResp?.moonset),
            moonPhase = firstDaily?.moonPhase?.takeIf { it.isNotBlank() }
                ?: cachedAstronomy?.moonPhase?.takeIf { it.isNotBlank() }
                ?: moonResp?.moonPhase?.firstOrNull()?.name?.takeIf { it.isNotBlank() },
            solarNoon = firstDaily?.solarNoon ?: cachedAstronomy?.solarNoon,
            solarMidnight = firstDaily?.solarMidnight ?: cachedAstronomy?.solarMidnight,
            civilDawn = firstDaily?.civilDawn ?: cachedAstronomy?.civilDawn,
            civilDusk = firstDaily?.civilDusk ?: cachedAstronomy?.civilDusk,
            nauticalDawn = firstDaily?.nauticalDawn ?: cachedAstronomy?.nauticalDawn,
            nauticalDusk = firstDaily?.nauticalDusk ?: cachedAstronomy?.nauticalDusk,
            astronomicalDawn = firstDaily?.astronomicalDawn ?: cachedAstronomy?.astronomicalDawn,
            astronomicalDusk = firstDaily?.astronomicalDusk ?: cachedAstronomy?.astronomicalDusk,
            moonTransit = firstDaily?.moonTransit ?: cachedAstronomy?.moonTransit,
            moonUnderfoot = firstDaily?.moonUnderfoot ?: cachedAstronomy?.moonUnderfoot
        ).takeIf { !it.sunrise.isNullOrBlank() || !it.sunset.isNullOrBlank() || !it.moonPhase.isNullOrBlank() }

        val resolvedLifeIndices = cachedIndices ?: fetchedIndicesList.map {
            LifeIndex(
                type = it.type,
                name = it.name,
                category = it.category,
                description = it.text
            )
        }

        // 写入当日静态数据缓存并清理过往日期键
        dailyStaticCache.entries.removeIf { it.value.dateYmd != todayYmd }
        dailyStaticCache[dailyCacheKey] = DailyStaticCacheEntry(
            dateYmd = todayYmd,
            astronomy = astronomy,
            yesterdayComparison = yesterdayComparison,
            lifeIndices = resolvedLifeIndices
        )

        val minutely = if (needMinutely) {
            minutelyResp?.takeIf { it.summary.isNotBlank() || it.minutely.isNotEmpty() }?.let { m ->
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
            } ?: prev?.minutelyPrecip
        } else {
            prev?.minutelyPrecip
        }
        val resolvedMinutelyTs = if (needMinutely && minutelyResp != null) nowMs else moduleTs(prev?.minutelyUpdatedAtMs ?: 0L)

        val resolvedCurrent = if (fetchedNow != null) {
            val code = fetchedNow.condition?.code.orEmpty()
            val cond = mapQWeatherIcon(code)
            CurrentWeather(
                tempC = fetchedNow.temperature?.value ?: 0.0,
                feelsLikeC = fetchedNow.feelsLike?.value ?: (fetchedNow.temperature?.value ?: 0.0),
                condition = cond,
                conditionText = fetchedNow.condition?.text.orEmpty().ifBlank { cond.displayName },
                humidityPercent = toPercent(fetchedNow.humidity) ?: 0,
                windSpeedKmh = toWindSpeedKmh(fetchedNow.wind?.speed),
                windDir = mapCompassToChinese(fetchedNow.wind?.direction?.compass),
                windScale = fetchedNow.wind?.scale?.toString().orEmpty(),
                windGustKmh = fetchedNow.windGust?.let { toWindSpeedKmh(it) }?.takeIf { it > 0.0 },
                uvIndex = fetchedNow.uvIndex ?: firstDaily?.uvIndexMax,
                visibilityKm = toVisibilityKm(fetchedNow.visibility),
                pressureHpa = fetchedNow.pressure?.value,
                precipMm = fetchedNow.precipitation?.amount?.value,
                precipIntensityMmH = fetchedNow.precipitation?.intensity?.value,
                precipType = mapPrecipTypeToChinese(fetchedNow.precipitation?.type),
                cloudPercent = toPercent(fetchedNow.cloudCover),
                dewPointC = fetchedNow.dewPoint?.value,
                isDay = resolveIsDay(astronomy?.sunrise, astronomy?.sunset, code)
            )
        } else {
            prev!!.current
        }
        val resolvedNowTs = if (fetchedNow != null) nowMs else moduleTs(prev?.nowUpdatedAtMs ?: 0L)

        WeatherBundle(
            cityName = city.name,
            providerName = "和风天气",
            updatedAtEpochMs = nowMs,
            current = resolvedCurrent,
            hourly = resolvedHourly,
            daily = resolvedDaily,
            airQuality = airQuality,
            minutelyPrecip = minutely,
            astronomy = astronomy,
            yesterdayComparison = yesterdayComparison,
            lifeIndices = resolvedLifeIndices,
            alerts = alerts,
            isFromCache = false,
            nowUpdatedAtMs = resolvedNowTs,
            minutelyUpdatedAtMs = resolvedMinutelyTs,
            alertUpdatedAtMs = resolvedAlertTs,
            airUpdatedAtMs = resolvedAirTs,
            hourlyUpdatedAtMs = resolvedHourlyTs,
            dailyUpdatedAtMs = resolvedDailyTs,
            airDailyDateYmd = resolvedAirDailyDate
        )
    }

    override suspend fun fetchHistoricalDay(
        city: City,
        date: LocalDate,
        apiKey: String,
        apiHost: String
    ): Result<HistoricalDayWeather> = runCatching {
        coroutineScope {
            val cleanKey = apiKey.trim()
            val baseUrl = normalizeHost(apiHost)
            val lonLat = String.format(Locale.US, "%.2f,%.2f", city.longitude, city.latitude)
            val fallbackName = city.name.substringAfter('·', city.name).trim()
            val locationId = city.qweatherLocationId?.takeIf { it.isNotBlank() }
                ?: resolveLocationId(baseUrl, cleanKey, lonLat)
                ?: fallbackName.takeIf { it.isNotBlank() }?.let { resolveLocationId(baseUrl, cleanKey, it) }
                ?: error("未能解析该城市的和风 LocationID，请检查设置页的和风 Key 与 Host")
            val ymd = date.format(DateTimeFormatter.BASIC_ISO_DATE)

            val weatherDeferred = async {
                api.getHistoricalWeather("$baseUrl/v7/historical/weather", cleanKey, locationId, ymd)
            }
            val airDeferred = async {
                runCatching {
                    api.getHistoricalAir("$baseUrl/v7/historical/air", cleanKey, locationId, ymd)
                }.getOrNull()
            }

            val weatherResp = weatherDeferred.await()
            if (weatherResp.code != "200" || weatherResp.weatherDaily == null) {
                error("历史天气暂不可用（错误码: ${weatherResp.code}）")
            }
            val daily = weatherResp.weatherDaily
            val airHourly = airDeferred.await()?.takeIf { it.code == "200" }?.airHourly.orEmpty()

            HistoricalDayWeather(
                dateIso = daily.date.ifBlank { date.toString() },
                tempMaxC = daily.tempMax.toDoubleOrNull() ?: 0.0,
                tempMinC = daily.tempMin.toDoubleOrNull() ?: 0.0,
                humidityPercent = daily.humidity?.toIntOrNull(),
                precipMm = daily.precip?.toDoubleOrNull(),
                pressureHpa = daily.pressure?.toDoubleOrNull(),
                sunrise = extractHourMinute(daily.sunrise),
                sunset = extractHourMinute(daily.sunset),
                moonrise = extractHourMinute(daily.moonrise),
                moonset = extractHourMinute(daily.moonset),
                moonPhase = daily.moonPhase?.takeIf { it.isNotBlank() },
                hourly = weatherResp.weatherHourly.map { h ->
                    HourlyWeather(
                        timeIso = h.time,
                        displayHour = extractHour(h.time),
                        tempC = h.temp.toDoubleOrNull() ?: 0.0,
                        condition = mapQWeatherIcon(h.icon),
                        conditionText = h.text.ifBlank { mapQWeatherIcon(h.icon).displayName },
                        windDir = h.windDir.orEmpty(),
                        windScale = h.windScale.orEmpty(),
                        humidityPercent = h.humidity?.toIntOrNull(),
                        precipMm = h.precip?.toDoubleOrNull()
                    )
                },
                airQuality = null,
                airHourly = airHourly.mapNotNull { item ->
                    val aqiVal = item.aqi.toIntOrNull() ?: return@mapNotNull null
                    com.chronoday.app.domain.model.HistoricalAirPoint(
                        displayHour = extractHour(item.pubTime),
                        aqi = aqiVal,
                        category = item.category.ifBlank { "良" },
                        primary = item.primary?.takeIf { it.isNotBlank() && it != "NA" },
                        pm25 = item.pm2p5?.toDoubleOrNull(),
                        pm10 = item.pm10?.toDoubleOrNull(),
                        o3 = item.o3?.toDoubleOrNull(),
                        no2 = item.no2?.toDoubleOrNull(),
                        so2 = item.so2?.toDoubleOrNull(),
                        co = item.co?.toDoubleOrNull()
                    )
                }
            )
        }
    }

    private suspend fun resolveLocationId(baseUrl: String, apiKey: String, lonLat: String): String? {
        val geoUrl = "$baseUrl/geo/v2/city/lookup"
        return runCatching {
            api.lookupCity(geoUrl, apiKey, lonLat).takeIf { it.code == "200" }?.location?.firstOrNull()?.id
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun mapAirDailyV1(daily: QWeatherAirDailyV1Response?): List<AirQualityDaily> {
        return daily?.days.orEmpty().mapNotNull { day ->
            val dayIdx = pickPreferredAirIndex(day.indexes) ?: return@mapNotNull null
            val dateIso = day.forecastStartTime.take(10).ifBlank { return@mapNotNull null }
            AirQualityDaily(
                dateIso = dateIso,
                aqi = dayIdx.aqi,
                category = dayIdx.category.ifBlank { "良" },
                primary = dayIdx.primaryPollutant?.name?.takeIf { it.isNotBlank() }
            )
        }
    }

    private fun mapAirQualityV1(
        current: QWeatherAirV1Response?,
        daily: QWeatherAirDailyV1Response?
    ): AirQuality? {
        if (current == null || current.indexes.isEmpty()) return null
        val index = pickPreferredAirIndex(current.indexes) ?: return null
        val pollutantMap = current.pollutants.associateBy { it.code.lowercase(Locale.US) }
        val forecast = mapAirDailyV1(daily)
        return AirQuality(
            aqi = index.aqi,
            category = index.category.ifBlank { "良" },
            primary = index.primaryPollutant?.name?.takeIf { it.isNotBlank() && it != "NA" },
            pm25 = pollutantMap["pm2p5"]?.concentration?.value,
            pm10 = pollutantMap["pm10"]?.concentration?.value,
            no2 = pollutantMap["no2"]?.concentration?.value,
            so2 = pollutantMap["so2"]?.concentration?.value,
            co = pollutantMap["co"]?.concentration?.value,
            o3 = pollutantMap["o3"]?.concentration?.value,
            healthEffect = index.health?.effect?.takeIf { it.isNotBlank() },
            generalAdvice = index.health?.advice?.generalPopulation?.takeIf { it.isNotBlank() },
            sensitiveAdvice = index.health?.advice?.sensitivePopulation?.takeIf { it.isNotBlank() },
            dailyForecast = forecast
        )
    }

    private fun pickPreferredAirIndex(indexes: List<QWeatherAirV1Index>): QWeatherAirV1Index? {
        return indexes.firstOrNull { it.code.equals("cn-mee", ignoreCase = true) }
            ?: indexes.firstOrNull { it.code.equals("qaqi", ignoreCase = true) }
            ?: indexes.firstOrNull()
    }

    override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String): List<City> {
        val baseUrl = normalizeHost(apiHost)
        val geoUrl = "$baseUrl/geo/v2/city/lookup"
        val resp = api.lookupCity(geoUrl, apiKey, keyword)
        if (resp.code != "200") return emptyList()
        return resp.location.map { item ->
            City(
                name = item.name,
                adminArea = item.adm2.ifBlank { item.adm1 },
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
            val resp = api.getWeatherCurrentV1("$baseUrl/weather/v1/current/39.90/116.41", apiKey)
            val temp = resp.temperature?.value
            if (temp != null) {
                "连接成功（北京当前 ${temp.roundToInt()}°C ${resp.condition?.text.orEmpty()}）"
            } else {
                error("和风天气 v1 接口返回数据为空")
            }
        }
    }

    companion object {
        private const val TTL_NOW_MS = 30 * 60 * 1000L // 实时天气：30 分钟
        private const val TTL_MINUTELY_RAIN_MS = 15 * 60 * 1000L // 分钟级降水（雨天）：15 分钟
        private const val TTL_MINUTELY_DRY_MS = 30 * 60 * 1000L // 分钟级降水（晴/无雨）：30 分钟
        private const val TTL_ALERT_MS = 30 * 60 * 1000L // 气象预警：30 分钟
        private const val TTL_AIR_CURRENT_MS = 60 * 60 * 1000L // 实时空气质量：1 小时
        private const val TTL_HOURLY_MS = 2 * 60 * 60 * 1000L // 逐小时预报：2 小时
        private const val TTL_DAILY_MS = 6 * 60 * 60 * 1000L // 逐日预报：6 小时

        private val RAINY_CONDITIONS = setOf(
            WeatherCondition.DRIZZLE,
            WeatherCondition.RAIN,
            WeatherCondition.HEAVY_RAIN,
            WeatherCondition.THUNDERSTORM
        )

        fun normalizeHost(host: String): String {
            val trimmed = host.trim().trimEnd('/')
            return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }

        private fun toPercent(ratio: Double?): Int? {
            if (ratio == null) return null
            val pct = if (ratio <= 1.0) ratio * 100.0 else ratio
            return pct.roundToInt().coerceIn(0, 100)
        }

        private fun toWindSpeedKmh(speed: QWeatherValueUnit?): Double {
            if (speed == null) return 0.0
            return if (speed.unit.equals("km/h", ignoreCase = true)) {
                speed.value
            } else {
                speed.value * 3.6
            }
        }

        private fun toVisibilityKm(vis: QWeatherValueUnit?): Double? {
            if (vis == null) return null
            return if (vis.unit.equals("km", ignoreCase = true)) {
                vis.value
            } else {
                vis.value / 1000.0
            }
        }

        private fun mapCompassToChinese(compass: String?): String = when (compass?.trim()?.lowercase(Locale.US)) {
            "n" -> "北风"
            "nne", "ne", "ene" -> "东北风"
            "e" -> "东风"
            "ese", "se", "sse" -> "东南风"
            "s" -> "南风"
            "ssw", "sw", "wsw" -> "西南风"
            "w" -> "西风"
            "wnw", "nw", "nnw" -> "西北风"
            "vrb" -> "旋转风"
            "none", "", null -> ""
            else -> compass
        }

        private fun mapPrecipTypeToChinese(type: String?): String? = when (type?.trim()?.lowercase(Locale.US)) {
            "rain" -> "雨"
            "snow" -> "雪"
            "ice" -> "冻雨"
            "mixed" -> "雨夹雪"
            "none", "unknown", "", null -> null
            else -> null
        }

        private fun mapMoonPhaseV1ToChinese(phase: String?): String? = when (phase?.trim()?.lowercase(Locale.US)) {
            "new-moon" -> "新月"
            "waxing-crescent" -> "蛾眉月"
            "first-quarter" -> "上弦月"
            "waxing-gibbous" -> "盈凸月"
            "full-moon" -> "满月"
            "waning-gibbous" -> "亏凸月"
            "last-quarter" -> "下弦月"
            "waning-crescent" -> "残月"
            "", null -> null
            else -> phase
        }

        private fun normalizeLocalIso(iso: String?): String? {
            if (iso.isNullOrBlank()) return null
            return if (iso.endsWith("Z", ignoreCase = true)) {
                runCatching {
                    OffsetDateTime.parse(iso)
                        .atZoneSameInstant(ZoneId.systemDefault())
                        .toOffsetDateTime()
                        .toString()
                }.getOrDefault(iso)
            } else {
                iso
            }
        }

        private fun formatShortMonthDayTime(iso: String?): String? {
            val normalized = normalizeLocalIso(iso) ?: return null
            if (normalized.length >= 16 && normalized[10] == 'T') {
                return "${normalized.substring(5, 10)} ${normalized.substring(11, 16)}"
            }
            return normalized.takeIf { it.isNotBlank() }
        }

        private fun extractLocalDate(iso: String): String {
            val normalized = normalizeLocalIso(iso) ?: iso
            return normalized.take(10)
        }

        private fun resolveIsDay(sunriseHm: String?, sunsetHm: String?, code: String?): Boolean {
            if (!code.isNullOrBlank() && code.startsWith("15")) return false
            val now = LocalTime.now()
            val rise = sunriseHm?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            val set = sunsetHm?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
            if (rise != null && set != null) {
                return !now.isBefore(rise) && now.isBefore(set)
            }
            return now.hour in 6..18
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
