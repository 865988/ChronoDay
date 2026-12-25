package com.chronoday.app.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object WorkScheduler {
    private const val WORK_DAILY_REMINDER = "chronoday_daily_anniversary_reminder"
    private const val WORK_MORNING_WEATHER = "chronoday_morning_weather_briefing"
    private const val WORK_WIDGET_REFRESH = "chronoday_widget_periodic_refresh"
    private const val WORK_NOTE_PERIODIC = "chronoday_note_periodic_reminders"
    private const val WORK_WEBDAV_SYNC = "chronoday_webdav_daily_sync"

    /**
     * 纪念日每日提醒已升级为 AlarmManager 精准定时（同时清理旧版 WorkManager 任务避免重复）。
     */
    fun scheduleDailyAnniversaryReminder(
        context: Context,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false
    ) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_DAILY_REMINDER)
        ReminderAlarmScheduler.scheduleAnniversaryReminder(context, hour, minute, forceNextDay)
    }

    /**
     * 早安天气播报已升级为 AlarmManager 精准定时（支持自定义时分，同时清理旧版 WorkManager 任务）。
     */
    fun scheduleMorningWeatherAlert(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int = 0,
        forceNextDay: Boolean = false
    ) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_MORNING_WEATHER)
        ReminderAlarmScheduler.scheduleMorningWeather(context, enabled, hour, minute, forceNextDay)
    }

    fun schedulePeriodicWidgetRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(2, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_WIDGET_REFRESH,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateWidgetRefresh(context: Context, forceRefresh: Boolean = false) {
        val data = androidx.work.workDataOf(WidgetRefreshWorker.KEY_FORCE_REFRESH to forceRefresh)
        val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
            .setInputData(data)
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    /**
     * 记事本定时提醒已升级为 AlarmManager 精准单点调度（取消旧版 15 分钟轮询，无提醒时零唤醒）。
     */
    fun schedulePeriodicNoteReminders(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NOTE_PERIODIC)
        ReminderAlarmScheduler.scheduleNextNoteReminder(context)
    }

    /**
     * WebDAV 每日静默自动备份（仅在有网络时运行）
     */
    fun schedulePeriodicWebDavSync(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_WEBDAV_SYNC)
            return
        }
        val constraints = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<WebDavSyncWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            WORK_WEBDAV_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
