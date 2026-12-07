package com.chronoday.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chronoday.app.ChronoDayApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? ChronoDayApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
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
                        hour = prefs.morningWeatherHour
                    )
                    WorkScheduler.schedulePeriodicWidgetRefresh(context)
                    WorkScheduler.schedulePeriodicNoteReminders(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
