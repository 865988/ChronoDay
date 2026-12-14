package com.chronoday.app.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.alarm.AlarmScheduler
import com.chronoday.app.domain.model.NoteReminderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 统一精准定时提醒调度器（基于 AlarmManager.setExactAndAllowWhileIdle）：
 * 1. 纪念日每日提醒：仅存在开启提醒的纪念日时调度（空数据免唤醒），支持打开 App 当日补发去重；
 * 2. 记事本定时提醒：精确计算所有记事里最近下一个触发时刻（不再每 15 分钟空转轮询）；
 * 3. 早安天气播报：每日按设定时分精准播报天气、降温与气象预警。
 */
object ReminderAlarmScheduler {
    private const val REQ_ANNIVERSARY = 95001
    private const val REQ_NOTE = 95002
    private const val REQ_MORNING_WEATHER = 95003

    private const val PREF_DEDUP = "chronoday_reminder_dedup"
    private const val KEY_LAST_ANNIV_DATE = "last_anniversary_fired_date"
    private const val KEY_LAST_WEATHER_DATE = "last_morning_weather_fired_date"

    fun scheduleAnniversaryReminder(
        context: Context,
        hour: Int,
        minute: Int,
        forceNextDay: Boolean = false
    ) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val hasAnyEnabled = runCatching {
                app.container.anniversaryRepository.getAllOnce().any { it.reminderEnabled }
            }.getOrDefault(false)
            if (!hasAnyEnabled) {
                cancelPending(context, ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER, REQ_ANNIVERSARY)
                return@launch
            }
            val triggerMs = nextDailyTriggerMillis(hour, minute, forceNextDay)
            scheduleExactAt(
                context = context,
                triggerAtMillis = triggerMs,
                action = ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER,
                requestCode = REQ_ANNIVERSARY
            )
        }
    }

    fun scheduleMorningWeather(
        context: Context,
        enabled: Boolean,
        hour: Int,
        minute: Int = 0,
        forceNextDay: Boolean = false
    ) {
        if (!enabled) {
            cancelPending(context, ReminderAlarmReceiver.ACTION_MORNING_WEATHER, REQ_MORNING_WEATHER)
            return
        }
        val triggerMs = nextDailyTriggerMillis(hour, minute, forceNextDay)
        scheduleExactAt(
            context = context,
            triggerAtMillis = triggerMs,
            action = ReminderAlarmReceiver.ACTION_MORNING_WEATHER,
            requestCode = REQ_MORNING_WEATHER
        )
    }

    fun scheduleNextNoteReminder(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val notes = runCatching { app.container.noteRepository.getAllNotesOnce() }.getOrDefault(emptyList())
            val nextTrigger = computeNextNoteTrigger(notes, now)
            if (nextTrigger == null) {
                cancelPending(context, ReminderAlarmReceiver.ACTION_NOTE_REMINDER, REQ_NOTE)
            } else {
                val triggerMs = nextTrigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                scheduleExactAt(
                    context = context,
                    triggerAtMillis = triggerMs,
                    action = ReminderAlarmReceiver.ACTION_NOTE_REMINDER,
                    requestCode = REQ_NOTE
                )
            }
        }
    }

    fun computeNextNoteTrigger(
        notes: List<com.chronoday.app.domain.model.NoteItem>,
        now: LocalDateTime = LocalDateTime.now()
    ): LocalDateTime? {
        val today = now.toLocalDate()
        var earliest: LocalDateTime? = null
        notes.forEach { note ->
            if (note.reminderType == NoteReminderType.NONE || note.reminderTimes.isEmpty()) return@forEach
            note.reminderTimes.forEach { rt ->
                val time = LocalTime.of(rt.hour.coerceIn(0, 23), rt.minute.coerceIn(0, 59))
                val candidate = when (note.reminderType) {
                    NoteReminderType.DAILY -> {
                        val todayDt = LocalDateTime.of(today, time)
                        if (todayDt.isAfter(now)) todayDt else todayDt.plusDays(1)
                    }
                    NoteReminderType.ONCE -> {
                        val epochDay = note.reminderDateEpochDay ?: return@forEach
                        val dt = LocalDateTime.of(LocalDate.ofEpochDay(epochDay), time)
                        if (dt.isAfter(now)) dt else null
                    }
                    NoteReminderType.NONE -> null
                }
                if (candidate != null && (earliest == null || candidate.isBefore(earliest))) {
                    earliest = candidate
                }
            }
        }
        return earliest
    }

    /**
     * 打开 App 时的纪念日当日补发兜底：
     * 若今天已经过了设定的提醒时间但后台被省电拦截未发，则立即补发一次（按日去重，绝不重复）。
     */
    fun catchUpTodayAnniversaryIfMissed(context: Context) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val prefs = runCatching { app.container.preferencesRepository.getPreferencesOnce() }.getOrNull() ?: return@launch
            val now = LocalDateTime.now()
            val todayTarget = now.withHour(prefs.reminderHour.coerceIn(0, 23))
                .withMinute(prefs.reminderMinute.coerceIn(0, 59))
                .withSecond(0).withNano(0)
            if (now.isAfter(todayTarget) && !hasAnniversaryFiredToday(context, now.toLocalDate())) {
                ReminderAlarmReceiver.runAnniversaryCheck(context)
            }
        }
    }

    fun hasAnniversaryFiredToday(context: Context, today: LocalDate = LocalDate.now()): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        return sp.getString(KEY_LAST_ANNIV_DATE, null) == today.toString()
    }

    fun markAnniversaryFiredToday(context: Context, today: LocalDate = LocalDate.now()) {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_LAST_ANNIV_DATE, today.toString()).apply()
    }

    fun hasWeatherFiredToday(context: Context, today: LocalDate = LocalDate.now()): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        return sp.getString(KEY_LAST_WEATHER_DATE, null) == today.toString()
    }

    fun markWeatherFiredToday(context: Context, today: LocalDate = LocalDate.now()) {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_LAST_WEATHER_DATE, today.toString()).apply()
    }

    private fun nextDailyTriggerMillis(hour: Int, minute: Int, forceNextDay: Boolean): Long {
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (forceNextDay || !target.isAfter(now)) {
            target = target.plusDays(1)
        }
        return target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun scheduleExactAt(context: Context, triggerAtMillis: Long, action: String, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, ReminderAlarmReceiver::class.java).apply { this.action = action },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (AlarmScheduler.canScheduleExactAlarms(context)) {
            runCatching {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }.onFailure {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
            }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
        }
    }

    private fun cancelPending(context: Context, action: String, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply { this.action = action }
        PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }
}
