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
        runCatching {
            val defaultCity = container.cityRepository.ensureDefaultCity()
            val prefs = container.preferencesRepository.getPreferencesOnce()
            container.weatherRepository.getWeather(defaultCity, prefs, forceRefresh = false)
        }
        runCatching { AnniversaryWidget().updateAll(applicationContext) }
        runCatching { WeatherDateWidget().updateAll(applicationContext) }
        return Result.success()
    }
}
