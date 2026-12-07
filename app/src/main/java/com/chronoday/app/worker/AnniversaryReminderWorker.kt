package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.AnniversaryMode
import java.time.LocalDate

class AnniversaryReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChronoDayApplication ?: return Result.success()
        val container = app.container
        runCatching {
            val today = LocalDate.now()
            val items = container.anniversaryRepository.getAllOnce()

            for (item in items) {
                if (!container.anniversaryCalculator.shouldRemindToday(item, today)) continue
                val computed = container.anniversaryCalculator.compute(item, today)
                val title = "时光天气 · ${item.title}"
                val body = when (item.mode) {
                    AnniversaryMode.COUNTDOWN -> {
                        if (computed.isToday) {
                            "今天就是「${item.title}」！（${computed.dateDescription}）"
                        } else {
                            "距离「${item.title}」还有 ${computed.absoluteDays} 天（${computed.dateDescription}）"
                        }
                    }
                    AnniversaryMode.COUNTUP -> {
                        "「${item.title}」已经过去 ${computed.primaryDisplayText}，纪念日将至！"
                    }
                }
                NotificationHelper.sendAnniversaryNotification(
                    context = applicationContext,
                    notificationId = (10000 + item.id.toInt()),
                    title = title,
                    body = body
                )
            }
        }

        // 重新调度明天的提醒
        val prefs = container.preferencesRepository.getPreferencesOnce()
        WorkScheduler.scheduleDailyAnniversaryReminder(
            context = applicationContext,
            hour = prefs.reminderHour,
            minute = prefs.reminderMinute,
            forceNextDay = true
        )
        return Result.success()
    }
}
