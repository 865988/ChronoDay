package com.chronoday.app.data.repository

import com.chronoday.app.data.local.dao.WeatherCacheDao
import com.chronoday.app.data.local.entity.WeatherCacheEntity
import com.chronoday.app.data.remote.openmeteo.OpenMeteoRemoteSource
import com.chronoday.app.data.remote.qweather.QWeatherRemoteSource
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.domain.model.WeatherBundle
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface WeatherCacheStore {
    suspend fun getCached(cityId: Long): WeatherBundle?
    suspend fun saveCache(cityId: Long, bundle: WeatherBundle)
}

class RoomWeatherCacheStore(
    private val dao: WeatherCacheDao
) : WeatherCacheStore {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun getCached(cityId: Long): WeatherBundle? {
        val entity = dao.getByCityId(cityId) ?: return null
        return runCatching {
            json.decodeFromString<WeatherBundle>(entity.payloadJson).copy(isFromCache = true)
        }.getOrNull()
    }

    override suspend fun saveCache(cityId: Long, bundle: WeatherBundle) {
        val raw = json.encodeToString(bundle.copy(isFromCache = false))
        dao.upsert(
            WeatherCacheEntity(
                cityId = cityId,
                payloadJson = raw,
                updatedAtEpochMs = bundle.updatedAtEpochMs
            )
        )
    }
}

class WeatherRepository(
    private val qWeatherSource: QWeatherRemoteSource,
    private val openMeteoSource: OpenMeteoRemoteSource,
    private val cacheStore: WeatherCacheStore
) {
    /**
     * 获取城市天气：
     * 1. 若用户已配置和风天气 Key 与 Host，优先请求和风天气；失败时回退至 Open-Meteo。
     * 2. 若未配置和风天气，直接请求 Open-Meteo。
     * 3. 网络请求全部失败时，回退返回 Room 离线缓存（标注 isFromCache = true）。
     */
    suspend fun getWeather(
        city: City,
        prefs: UserPreferences,
        forceRefresh: Boolean = false
    ): Result<WeatherBundle> {
        val cached = if (city.id > 0L) cacheStore.getCached(city.id) else null
        val isRainyCached = cached != null && (
            cached.minutelyPrecip?.points?.any { it.precipMm > 0.0 } == true ||
                cached.current.condition == com.chronoday.app.domain.model.WeatherCondition.DRIZZLE ||
                cached.current.condition == com.chronoday.app.domain.model.WeatherCondition.RAIN ||
                cached.current.condition == com.chronoday.app.domain.model.WeatherCondition.HEAVY_RAIN ||
                cached.current.condition == com.chronoday.app.domain.model.WeatherCondition.THUNDERSTORM
            )
        val effectiveTtlMs = if (isRainyCached) RAIN_CACHE_TTL_MS else CACHE_TTL_MS
        val isCacheFresh = cached != null &&
            (System.currentTimeMillis() - cached.updatedAtEpochMs) < effectiveTtlMs

        if (!forceRefresh && isCacheFresh) {
            return Result.success(cached)
        }

        val sameDayQWeatherCache = cached?.takeIf {
            it.providerName == "和风天气" &&
                java.time.Instant.ofEpochMilli(it.updatedAtEpochMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate() == java.time.LocalDate.now()
        }

        val remoteResult = fetchFromRemote(
            city = city,
            prefs = prefs,
            sameDayQWeatherCache = sameDayQWeatherCache,
            cachedBundle = cached,
            forceRefreshHighFreq = forceRefresh
        )
        return remoteResult.fold(
            onSuccess = { fresh ->
                if (city.id > 0L) {
                    cacheStore.saveCache(city.id, fresh)
                }
                Result.success(fresh)
            },
            onFailure = { error ->
                if (cached != null) {
                    Result.success(cached.copy(isFromCache = true))
                } else {
                    Result.failure(error)
                }
            }
        )
    }

    suspend fun getCachedWeather(cityId: Long): WeatherBundle? = cacheStore.getCached(cityId)

    suspend fun searchCities(keyword: String, prefs: UserPreferences): Result<List<City>> {
        if (keyword.isBlank()) return Result.success(emptyList())
        return runCatching {
            if (prefs.isQWeatherConfigured) {
                runCatching {
                    qWeatherSource.searchCities(keyword, prefs.qweatherApiKey, prefs.qweatherApiHost)
                }.getOrElse {
                    openMeteoSource.searchCities(keyword)
                }
            } else {
                openMeteoSource.searchCities(keyword)
            }
        }
    }

    suspend fun testQWeatherConnection(apiKey: String, apiHost: String): Result<String> {
        if (apiKey.isBlank()) return Result.failure(IllegalArgumentException("请输入和风天气 API Key"))
        if (apiHost.isBlank()) return Result.failure(IllegalArgumentException("请输入和风天气 API Host"))
        return qWeatherSource.testConnection(apiKey, apiHost)
    }

    suspend fun getHistoricalWeather(
        city: City,
        date: java.time.LocalDate,
        prefs: UserPreferences
    ): Result<com.chronoday.app.domain.model.HistoricalDayWeather> {
        if (!prefs.isQWeatherConfigured) {
            return Result.failure(IllegalStateException("配置和风天气 Key 与 Host 后即可使用天气时光机"))
        }
        return qWeatherSource.fetchHistoricalDay(city, date, prefs.qweatherApiKey, prefs.qweatherApiHost)
    }

    private suspend fun fetchFromRemote(
        city: City,
        prefs: UserPreferences,
        sameDayQWeatherCache: WeatherBundle? = null,
        cachedBundle: WeatherBundle? = null,
        forceRefreshHighFreq: Boolean = false
    ): Result<WeatherBundle> {
        if (prefs.isQWeatherConfigured) {
            val qResult = runCatching {
                qWeatherSource.fetchWeather(
                    city = city,
                    apiKey = prefs.qweatherApiKey,
                    apiHost = prefs.qweatherApiHost,
                    sameDayCache = sameDayQWeatherCache,
                    cachedBundle = cachedBundle,
                    forceRefreshHighFreq = forceRefreshHighFreq
                )
            }
            if (qResult.isSuccess) return qResult
            // 和风天气请求失败时自动降级到 Open-Meteo
            val fallback = runCatching { openMeteoSource.fetchWeather(city) }
            if (fallback.isSuccess) return fallback
            return qResult
        }
        return runCatching { openMeteoSource.fetchWeather(city) }
    }

    companion object {
        private const val CACHE_TTL_MS = 30 * 60 * 1000L // 晴/常规天气 30 分钟缓存
        private const val RAIN_CACHE_TTL_MS = 15 * 60 * 1000L // 降水天气 15 分钟缓存
    }
}
