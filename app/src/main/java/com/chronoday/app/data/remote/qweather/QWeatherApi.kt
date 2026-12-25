package com.chronoday.app.data.remote.qweather

import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * 使用 @Url 动态拼接用户配置的专属 API Host（如 devapi.qweather.com 或 xxx.qweatherapi.com），
 * 通过 X-QW-Api-Key 请求头传递密钥，全面覆盖天气预报、分钟降水、空气质量、生活指数、天气预警、天文与 GeoAPI。
 */
interface QWeatherApi {
    @GET
    suspend fun getWeatherCurrentV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("localTime") localTime: Boolean = true,
        @Query("lang") lang: String = "zh"
    ): QWeatherCurrentV1Response

    @GET
    suspend fun getWeatherHourlyV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("hours") hours: Int = 24,
        @Query("localTime") localTime: Boolean = true,
        @Query("lang") lang: String = "zh"
    ): QWeatherHourlyV1Response

    @GET
    suspend fun getWeatherDailyV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("days") days: Int = 15,
        @Query("localTime") localTime: Boolean = true,
        @Query("lang") lang: String = "zh"
    ): QWeatherDailyV1Response

    @GET
    suspend fun getMinutely5m(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") lonLat: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherMinutelyResponse

    @GET
    suspend fun getAstronomySun(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("date") dateYyyyMmDd: String
    ): QWeatherSunResponse

    @GET
    suspend fun getAstronomyMoon(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("date") dateYyyyMmDd: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherMoonResponse

    @GET
    suspend fun getIndices1d(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("type") type: String = "0",
        @Query("lang") lang: String = "zh"
    ): QWeatherIndicesResponse

    @GET
    suspend fun getHistoricalWeather(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("date") dateYyyyMmDd: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherHistoricalResponse

    @GET
    suspend fun getHistoricalAir(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("date") dateYyyyMmDd: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherHistoricalAirResponse

    @GET
    suspend fun getAirCurrentV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherAirV1Response

    @GET
    suspend fun getAirDailyV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherAirDailyV1Response

    @GET
    suspend fun getWeatherAlertV1(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherAlertV1Response

    @GET
    suspend fun lookupCity(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") keyword: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherGeoResponse
}
