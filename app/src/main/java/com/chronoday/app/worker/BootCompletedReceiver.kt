package com.chronoday.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chronoday.app.ChronoDayApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isBootOrTimeChange = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (!isBootOrTimeChange) return
        val app = context.applicationContext as? ChronoDayApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching {
                    val prefs = app.container.preferencesRepository.getPreferencesOnce()
                    WorkScheduler.scheduleDailyAnniversaryReminder(
                        context = context,
                        hour = prefs.reminderHour,
                        minute = prefs.reminderMinute
                    )
                    WorkScheduler.scheduleMorningWeatherAlert(
                        context = context,
                        enabled = prefs.morningWeatherAlertEnabled,
                        hour = prefs.morningWeatherHour,
                        minute = prefs.morningWeatherMinute
                    )
                    WorkScheduler.schedulePeriodicWidgetRefresh(context)
                    WorkScheduler.schedulePeriodicNoteReminders(context)
                    com.chronoday.app.alarm.AlarmScheduler.rescheduleAllEnabled(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
