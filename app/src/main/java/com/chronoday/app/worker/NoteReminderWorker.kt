package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.NoteReminderType
import java.time.LocalDate
import java.time.LocalTime

/**
 * 定期检查记事本的多时间点定时提醒（例如吃药每天 08:30 / 13:00 / 18:30 三次提醒），
 * 通过「记事ID + 日期 + 时间点」去重键确保每个提醒时间每天仅触发一次通知。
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
        val staleKeys = sp.all.keys.filter { key ->
            val parts = key.split("_")
            val day = parts.getOrNull(2)?.toLongOrNull()
            day != null && day < todayEpoch
        }
        if (staleKeys.isNotEmpty()) {
            sp.edit().apply { staleKeys.forEach { remove(it) } }.apply()
        }

        notes.forEach { note ->
            if (note.reminderType == NoteReminderType.NONE || note.reminderTimes.isEmpty()) return@forEach

            val shouldFireToday = when (note.reminderType) {
                NoteReminderType.DAILY -> true
                NoteReminderType.ONCE -> note.reminderDateEpochDay == todayEpoch
                NoteReminderType.NONE -> false
            }
            if (!shouldFireToday) return@forEach

            note.reminderTimes.forEachIndexed { idx, time ->
                val targetMinutes = time.hour * 60 + time.minute
                val isTimeWindow = nowMinutes in targetMinutes..(targetMinutes + 25)
                if (!isTimeWindow) return@forEachIndexed

                val fireKey = "note_${note.id}_${todayEpoch}_${time.hour}_${time.minute}"
                if (sp.getBoolean(fireKey, false)) return@forEachIndexed

                val uncheckedCount = note.checklist.count { !it.isChecked }
                val body = when {
                    note.checklist.isNotEmpty() && uncheckedCount > 0 ->
                        "${time.formatted()} · 还有 $uncheckedCount 项待完成（${note.checklist.firstOrNull { !it.isChecked }?.text.orEmpty()}）"
                    note.content.isNotBlank() ->
                        "${time.formatted()} · ${note.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(60).orEmpty()}"
                    else -> "${time.formatted()} · 点击打开记事本查看详情"
                }

                val sent = NotificationHelper.sendNoteNotification(
                    context = applicationContext,
                    notificationId = 30000 + ((note.id * 17 + idx) % 9000).toInt(),
                    title = "记事提醒 · ${note.title}",
                    body = body
                )
                if (sent) {
                    sp.edit().putBoolean(fireKey, true).apply()
                }
            }
        }
        return Result.success()
    }

    companion object {
        private const val PREFS_NAME = "chronoday_note_reminder_fired"
    }
}
