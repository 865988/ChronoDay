package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import kotlin.math.roundToInt

/**
 * 每日早安天气播报与降温/预警主动提醒 Worker。
 */
class MorningWeatherWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChronoDayApplication ?: return Result.success()
        val container = app.container
        val prefs = container.preferencesRepository.getPreferencesOnce()
        if (!prefs.morningWeatherAlertEnabled) return Result.success()

        runCatching {
            val city = container.cityRepository.getDefaultCityOrNull() ?: return@runCatching
            val weather = container.weatherRepository.getWeather(city, prefs, forceRefresh = true).getOrNull()
            if (weather != null) {
                val today = weather.daily.firstOrNull()
                val range = if (today != null) {
                    "${today.tempMinC.roundToInt()}°~${today.tempMaxC.roundToInt()}°"
                } else {
                    "${weather.current.tempC.roundToInt()}°"
                }
                val title = "时光天气 · ${weather.cityName}今日 ${weather.current.conditionText} $range"
                val parts = buildList {
                    weather.alerts.firstOrNull()?.let { add("⚠️ ${it.title}") }
                    weather.yesterdayComparison?.let { cmp ->
                        if (cmp.diffMaxC <= -4.0 || cmp.diffMaxC >= 4.0) {
                            add(cmp.summary)
                        }
                    }
                    weather.minutelyPrecip?.summary?.takeIf { it.isNotBlank() && !it.contains("无降水") }?.let { add(it) }
                    weather.lifeIndices.firstOrNull { it.type == "3" }?.let { idx ->
                        add("穿衣：${idx.category}，${idx.description}")
                    }
                }
                val body = parts.joinToString("；").ifBlank {
                    "当前 ${weather.current.tempC.roundToInt()}°C，体感 ${weather.current.feelsLikeC.roundToInt()}°C，湿度 ${weather.current.humidityPercent}%。祝你今天顺心！"
                }
                NotificationHelper.sendAnniversaryNotification(
                    context = applicationContext,
                    notificationId = 20001,
                    title = title,
                    body = body
                )
            }
        }

        WorkScheduler.scheduleMorningWeatherAlert(
            context = applicationContext,
            enabled = true,
            hour = prefs.morningWeatherHour,
            forceNextDay = true
        )
        return Result.success()
    }
}
