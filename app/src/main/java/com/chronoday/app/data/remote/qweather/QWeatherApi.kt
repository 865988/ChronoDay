package com.chronoday.app.data.remote.qweather

import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import retrofit2.http.Url

/**
 * 使用 @Url 动态拼接用户配置的专属 API Host（如 devapi.qweather.com 或 xxx.qweatherapi.com），
 * 同时通过 X-QW-Api-Key 请求头传递密钥，兼容和风天气新版认证规范。
 */
interface QWeatherApi {
    @GET
    suspend fun getWeatherNow(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherNowResponse

    @GET
    suspend fun getWeather24h(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherHourlyResponse

    @GET
    suspend fun getWeather7d(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherDailyResponse

    @GET
    suspend fun getAirNow(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherAirResponse

    @GET
    suspend fun getIndices1d(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("type") type: String = "1,2,3,5,8,9",
        @Query("lang") lang: String = "zh"
    ): QWeatherIndicesResponse

    @GET
    suspend fun getWarningNow(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") location: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherWarningResponse

    @GET
    suspend fun lookupCity(
        @Url url: String,
        @Header("X-QW-Api-Key") apiKey: String,
        @Query("location") keyword: String,
        @Query("lang") lang: String = "zh"
    ): QWeatherGeoResponse
}
