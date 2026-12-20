package com.chronoday.app.data.repository

import com.chronoday.app.data.remote.openmeteo.OpenMeteoRemoteSource
import com.chronoday.app.data.remote.qweather.QWeatherRemoteSource
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.CurrentWeather
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.domain.model.WeatherCondition
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRepositoryFallbackTest {

    private val testCity = City(id = 1L, name = "北京", latitude = 39.9, longitude = 116.4)

    private fun sampleBundle(provider: String) = WeatherBundle(
        cityName = "北京",
        providerName = provider,
        updatedAtEpochMs = System.currentTimeMillis(),
        current = CurrentWeather(
            tempC = 20.0,
            feelsLikeC = 19.0,
            condition = WeatherCondition.CLEAR,
            conditionText = "晴",
            humidityPercent = 40,
            windSpeedKmh = 10.0
        )
    )

    private class FakeCacheStore(initial: WeatherBundle? = null) : WeatherCacheStore {
        private val map = mutableMapOf<Long, WeatherBundle>().apply {
            if (initial != null) put(1L, initial)
        }
        override suspend fun getCached(cityId: Long): WeatherBundle? = map[cityId]
        override suspend fun saveCache(cityId: Long, bundle: WeatherBundle) {
            map[cityId] = bundle
        }
    }

    @Test
    fun `uses Open-Meteo directly when QWeather key is not configured`() = runTest {
        val repo = WeatherRepository(
            qWeatherSource = object : QWeatherRemoteSource {
                override suspend fun fetchWeather(
                    city: City,
                    apiKey: String,
                    apiHost: String,
                    sameDayCache: WeatherBundle?,
                    cachedBundle: WeatherBundle?,
                    forceRefreshHighFreq: Boolean
                ) = error("Should not call QWeather")
                override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String) = emptyList<City>()
                override suspend fun testConnection(apiKey: String, apiHost: String) = Result.success("ok")
            },
            openMeteoSource = object : OpenMeteoRemoteSource {
                override suspend fun fetchWeather(city: City) = sampleBundle("Open-Meteo")
                override suspend fun searchCities(keyword: String) = emptyList<City>()
            },
            cacheStore = FakeCacheStore()
        )

        val result = repo.getWeather(testCity, UserPreferences(qweatherApiKey = ""), forceRefresh = true)
        assertTrue(result.isSuccess)
        assertEquals("Open-Meteo", result.getOrThrow().providerName)
    }

    @Test
    fun `prefers QWeather when configured and falls back to Open-Meteo on failure`() = runTest {
        val repo = WeatherRepository(
            qWeatherSource = object : QWeatherRemoteSource {
                override suspend fun fetchWeather(
                    city: City,
                    apiKey: String,
                    apiHost: String,
                    sameDayCache: WeatherBundle?,
                    cachedBundle: WeatherBundle?,
                    forceRefreshHighFreq: Boolean
                ): WeatherBundle {
                    throw RuntimeException("QWeather quota exceeded")
                }
                override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String) = emptyList<City>()
                override suspend fun testConnection(apiKey: String, apiHost: String) = Result.failure<String>(Exception("err"))
            },
            openMeteoSource = object : OpenMeteoRemoteSource {
                override suspend fun fetchWeather(city: City) = sampleBundle("Open-Meteo")
                override suspend fun searchCities(keyword: String) = emptyList<City>()
            },
            cacheStore = FakeCacheStore()
        )

        val prefs = UserPreferences(qweatherApiKey = "demo-key", qweatherApiHost = "devapi.qweather.com")
        val result = repo.getWeather(testCity, prefs, forceRefresh = true)
        assertTrue(result.isSuccess)
        assertEquals("Open-Meteo", result.getOrThrow().providerName)
    }

    @Test
    fun `returns cached weather when all network sources fail`() = runTest {
        val cached = sampleBundle("和风天气").copy(updatedAtEpochMs = 1_000L)
        val repo = WeatherRepository(
            qWeatherSource = object : QWeatherRemoteSource {
                override suspend fun fetchWeather(
                    city: City,
                    apiKey: String,
                    apiHost: String,
                    sameDayCache: WeatherBundle?,
                    cachedBundle: WeatherBundle?,
                    forceRefreshHighFreq: Boolean
                ) = throw RuntimeException("offline")
                override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String) = emptyList<City>()
                override suspend fun testConnection(apiKey: String, apiHost: String) = Result.failure<String>(Exception("offline"))
            },
            openMeteoSource = object : OpenMeteoRemoteSource {
                override suspend fun fetchWeather(city: City) = throw RuntimeException("offline")
                override suspend fun searchCities(keyword: String) = emptyList<City>()
            },
            cacheStore = FakeCacheStore(cached)
        )

        val result = repo.getWeather(testCity, UserPreferences(), forceRefresh = true)
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isFromCache)
        assertEquals("和风天气", result.getOrThrow().providerName)
    }

    @Test
    fun `reuses dry cache within 30 minutes without calling remote source`() = runTest {
        val twentyMinAgo = System.currentTimeMillis() - 20 * 60 * 1000L
        val cached = sampleBundle("和风天气").copy(updatedAtEpochMs = twentyMinAgo, isFromCache = true)
        val repo = WeatherRepository(
            qWeatherSource = object : QWeatherRemoteSource {
                override suspend fun fetchWeather(
                    city: City,
                    apiKey: String,
                    apiHost: String,
                    sameDayCache: WeatherBundle?,
                    cachedBundle: WeatherBundle?,
                    forceRefreshHighFreq: Boolean
                ) = error("Should use dry cache within 30 min")
                override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String) = emptyList<City>()
                override suspend fun testConnection(apiKey: String, apiHost: String) = Result.success("ok")
            },
            openMeteoSource = object : OpenMeteoRemoteSource {
                override suspend fun fetchWeather(city: City) = error("Should not call Open-Meteo")
                override suspend fun searchCities(keyword: String) = emptyList<City>()
            },
            cacheStore = FakeCacheStore(cached)
        )

        val prefs = UserPreferences(qweatherApiKey = "demo-key", qweatherApiHost = "devapi.qweather.com")
        val result = repo.getWeather(testCity, prefs, forceRefresh = false)
        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isFromCache)
        assertEquals(twentyMinAgo, result.getOrThrow().updatedAtEpochMs)
    }

    @Test
    fun `refreshes rainy cache after 15 minutes`() = runTest {
        val sixteenMinAgo = System.currentTimeMillis() - 16 * 60 * 1000L
        val cachedRain = sampleBundle("和风天气").copy(
            updatedAtEpochMs = sixteenMinAgo,
            current = sampleBundle("和风天气").current.copy(condition = WeatherCondition.RAIN)
        )
        var remoteCalled = false
        val repo = WeatherRepository(
            qWeatherSource = object : QWeatherRemoteSource {
                override suspend fun fetchWeather(
                    city: City,
                    apiKey: String,
                    apiHost: String,
                    sameDayCache: WeatherBundle?,
                    cachedBundle: WeatherBundle?,
                    forceRefreshHighFreq: Boolean
                ): WeatherBundle {
                    remoteCalled = true
                    return sampleBundle("和风天气")
                }
                override suspend fun searchCities(keyword: String, apiKey: String, apiHost: String) = emptyList<City>()
                override suspend fun testConnection(apiKey: String, apiHost: String) = Result.success("ok")
            },
            openMeteoSource = object : OpenMeteoRemoteSource {
                override suspend fun fetchWeather(city: City) = error("Should not call Open-Meteo")
                override suspend fun searchCities(keyword: String) = emptyList<City>()
            },
            cacheStore = FakeCacheStore(cachedRain)
        )

        val prefs = UserPreferences(qweatherApiKey = "demo-key", qweatherApiHost = "devapi.qweather.com")
        val result = repo.getWeather(testCity, prefs, forceRefresh = false)
        assertTrue(result.isSuccess)
        assertTrue(remoteCalled)
    }
}
