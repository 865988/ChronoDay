package com.chronoday.app.worker

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.widget.AnniversaryWidget
import com.chronoday.app.widget.WeatherDateWidget

class WidgetRefreshWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChronoDayApplication ?: return Result.success()
        val container = app.container
        val forceRefresh = inputData.getBoolean(KEY_FORCE_REFRESH, false)
        runCatching {
            val defaultCity = container.cityRepository.getDefaultCityOrNull()
            if (defaultCity != null) {
                val prefs = container.preferencesRepository.getPreferencesOnce()
                val result = container.weatherRepository.getWeather(defaultCity, prefs, forceRefresh = forceRefresh)
                result.onSuccess { bundle ->
                    com.chronoday.app.domain.weather.DynamicAppIconManager.applyForWeatherNow(
                        context = applicationContext,
                        condition = bundle.current.condition,
                        isDay = bundle.current.isDay,
                        enabled = prefs.dynamicWeatherIconEnabled
                    )
                }
            }
        }
        runCatching { AnniversaryWidget().updateAll(applicationContext) }
        runCatching { WeatherDateWidget().updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        const val KEY_FORCE_REFRESH = "force_refresh"
    }
}
