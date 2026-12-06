package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.NoteReminderType
import java.time.LocalDate
import java.time.LocalTime

/**
 * 定期检查记事本的定时提醒（每日吃药/健康打卡、或指定日期出行/账单提醒），
 * 通过本地去重键确保每条记事每天仅触发一次通知。
 */
class NoteReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChronoDayApplication ?: return Result.success()
        val notes = runCatching { app.container.noteRepository.getAllNotesOnce() }.getOrDefault(emptyList())
        if (notes.isEmpty()) return Result.success()

        val today = LocalDate.now()
        val todayEpoch = today.toEpochDay()
        val now = LocalTime.now()
        val nowMinutes = now.hour * 60 + now.minute
        val sp = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        notes.forEach { note ->
            if (note.reminderType == NoteReminderType.NONE) return@forEach
            val targetMinutes = note.reminderHour * 60 + note.reminderMinute
            val isTimeWindow = nowMinutes in targetMinutes..(targetMinutes + 25)
            if (!isTimeWindow) return@forEach

            val shouldFireToday = when (note.reminderType) {
                NoteReminderType.DAILY -> true
                NoteReminderType.ONCE -> note.reminderDateEpochDay == todayEpoch
                NoteReminderType.NONE -> false
            }
            if (!shouldFireToday) return@forEach

            val fireKey = "note_${note.id}_$todayEpoch"
            if (sp.getBoolean(fireKey, false)) return@forEach

            val uncheckedCount = note.checklist.count { !it.isChecked }
            val body = when {
                note.checklist.isNotEmpty() && uncheckedCount > 0 ->
                    "还有 $uncheckedCount 项待完成 · ${note.checklist.firstOrNull { !it.isChecked }?.text.orEmpty()}"
                note.content.isNotBlank() ->
                    note.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(60).orEmpty()
                else -> "点击打开记事本查看详情"
            }

            val sent = NotificationHelper.sendNoteNotification(
                context = applicationContext,
                notificationId = 30000 + (note.id % 9000).toInt(),
                title = "记事提醒 · ${note.title}",
                body = body
            )
            if (sent) {
                sp.edit().putBoolean(fireKey, true).apply()
            }
        }
        return Result.success()
    }

    companion object {
        private const val PREFS_NAME = "chronoday_note_reminder_fired"
    }
}
