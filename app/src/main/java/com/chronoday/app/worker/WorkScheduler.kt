package com.chronoday.app.worker

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object WorkScheduler {
    private const val WORK_DAILY_REMINDER = "chronoday_daily_anniversary_reminder"
    private const val WORK_MORNING_WEATHER = "chronoday_morning_weather_briefing"
    private const val WORK_WIDGET_REFRESH = "chronoday_widget_periodic_refresh"

    fun scheduleDailyAnniversaryReminder(
        context: Context,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false
    ) {
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val delayMs = Duration.between(now, target).toMillis().coerceAtLeast(60_000L)

        val request = OneTimeWorkRequestBuilder<AnniversaryReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_DAILY_REMINDER,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun scheduleMorningWeatherAlert(
        context: Context,
        enabled: Boolean,
        hour: Int,
        forceNextDay: Boolean = false
    ) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(WORK_MORNING_WEATHER)
            return
        }
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(5, 22))
            .withMinute(0)
            .withSecond(0)
            .withNano(0)
        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val delayMs = Duration.between(now, target).toMillis().coerceAtLeast(60_000L)

        val request = OneTimeWorkRequestBuilder<MorningWeatherWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        wm.enqueueUniqueWork(
            WORK_MORNING_WEATHER,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun schedulePeriodicWidgetRefresh(context: Context) {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.HOURS).build()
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

    fun schedulePeriodicNoteReminders(context: Context) {
        val request = PeriodicWorkRequestBuilder<NoteReminderWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "chronoday_note_periodic_reminders",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
