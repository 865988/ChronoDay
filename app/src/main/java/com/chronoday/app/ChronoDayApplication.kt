package com.chronoday.app

import android.app.Application
import androidx.work.Configuration
import com.chronoday.app.di.AppContainer
import com.chronoday.app.worker.NotificationHelper
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ChronoDayApplication : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setDefaultProcessName(packageName)
            .build()

    override fun onCreate() {
        super.onCreate()
        com.baidu.location.LocationClient.setAgreePrivacy(true)

        // 仅在主进程初始化数据库、DataStore 与 WorkManager，避免百度定位 :remote 子进程重复初始化导致崩溃
        if (getProcessName() != packageName) {
            return
        }

        container = AppContainer(this)
        appScope.launch {
            NotificationHelper.ensureChannels(this@ChronoDayApplication)
            // 错峰延后后台调度，让冷启动首帧天气渲染独占主线程与磁盘 I/O
            kotlinx.coroutines.delay(800L)
            val prefs = container.preferencesRepository.getPreferencesOnce()
            WorkScheduler.scheduleDailyAnniversaryReminder(
                context = this@ChronoDayApplication,
                hour = prefs.reminderHour,
                minute = prefs.reminderMinute
            )
            WorkScheduler.scheduleMorningWeatherAlert(
                context = this@ChronoDayApplication,
                enabled = prefs.morningWeatherAlertEnabled,
                hour = prefs.morningWeatherHour,
                minute = prefs.morningWeatherMinute
            )
            WorkScheduler.schedulePeriodicWidgetRefresh(this@ChronoDayApplication)
            WorkScheduler.schedulePeriodicNoteReminders(this@ChronoDayApplication)
            val webDavCfg = com.chronoday.app.data.sync.WebDavConfigStore.get(this@ChronoDayApplication)
            WorkScheduler.schedulePeriodicWebDavSync(
                this@ChronoDayApplication,
                enabled = webDavCfg.autoSyncEnabled && webDavCfg.isConfigured
            )
            com.chronoday.app.worker.ReminderAlarmScheduler.catchUpTodayAnniversaryIfMissed(this@ChronoDayApplication)
            com.chronoday.app.worker.ReminderAlarmReceiver.resetDailyChecklistsIfNeeded(this@ChronoDayApplication, container)
            com.chronoday.app.alarm.AlarmScheduler.rescheduleAllEnabled(this@ChronoDayApplication)
        }
    }
}
