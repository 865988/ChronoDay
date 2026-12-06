package com.chronoday.app

import android.app.Application
import com.chronoday.app.di.AppContainer
import com.chronoday.app.worker.NotificationHelper
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChronoDayApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        com.baidu.location.LocationClient.setAgreePrivacy(true)
        container = AppContainer(this)
        NotificationHelper.ensureChannels(this)
        appScope.launch {
            val prefs = container.preferencesRepository.getPreferencesOnce()
            WorkScheduler.scheduleDailyAnniversaryReminder(
                context = this@ChronoDayApplication,
                hour = prefs.reminderHour,
                minute = prefs.reminderMinute
            )
            WorkScheduler.scheduleMorningWeatherAlert(
                context = this@ChronoDayApplication,
                enabled = prefs.morningWeatherAlertEnabled,
                hour = prefs.morningWeatherHour
            )
            WorkScheduler.schedulePeriodicWidgetRefresh(this@ChronoDayApplication)
            WorkScheduler.schedulePeriodicNoteReminders(this@ChronoDayApplication)
        }
    }
}
