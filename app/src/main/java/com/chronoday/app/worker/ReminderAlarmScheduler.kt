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
import kotlinx.coroutines.SupervisorJob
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
    private val schedulerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        schedulerScope.launch {
            val enabledItems = runCatching {
                app.container.anniversaryRepository.getAllOnce().filter { it.reminderEnabled }
            }.getOrDefault(emptyList())
            if (enabledItems.isEmpty()) {
                cancelPending(context, ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER, REQ_ANNIVERSARY)
                return@launch
            }
            val now = LocalDateTime.now()
            val baseNow = if (forceNextDay) now.plusSeconds(65) else now
            val today = now.toLocalDate()
            val nextTrigger = computeNextAnniversaryTrigger(
                items = enabledItems,
                defaultHour = hour,
                defaultMinute = minute,
                baseNow = baseNow,
                isItemFiredToday = { itemId -> hasAnniversaryItemFiredToday(context, itemId, today) }
            )
            if (nextTrigger == null) {
                cancelPending(context, ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER, REQ_ANNIVERSARY)
                return@launch
            }
            val triggerMs = nextTrigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            scheduleExactAt(
                context = context,
                triggerAtMillis = triggerMs,
                action = ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER,
                requestCode = REQ_ANNIVERSARY
            )
        }
    }

    fun computeNextAnniversaryTrigger(
        items: List<com.chronoday.app.domain.model.Anniversary>,
        defaultHour: Int,
        defaultMinute: Int,
        baseNow: LocalDateTime = LocalDateTime.now(),
        isItemFiredToday: (Long) -> Boolean = { false }
    ): LocalDateTime? {
        val today = baseNow.toLocalDate()
        var earliest: LocalDateTime? = null
        items.forEach { item ->
            if (!item.reminderEnabled) return@forEach
            val h = (item.reminderHour ?: defaultHour).coerceIn(0, 23)
            val m = (item.reminderMinute ?: defaultMinute).coerceIn(0, 59)
            val todayTarget = LocalDateTime.of(today, LocalTime.of(h, m))
            val candidate = if (todayTarget.isAfter(baseNow) && !isItemFiredToday(item.id)) {
                todayTarget
            } else {
                todayTarget.plusDays(1)
            }
            if (earliest == null || candidate.isBefore(earliest)) {
                earliest = candidate
            }
        }
        return earliest
    }

    fun scheduleMorningWeather(
        context: Context,
        enabled: Boolean,
        @Suppress("UNUSED_PARAMETER") hour: Int = 8,
        @Suppress("UNUSED_PARAMETER") minute: Int = 0,
        forceNextDay: Boolean = false
    ) {
        if (!enabled) {
            cancelPending(context, ReminderAlarmReceiver.ACTION_MORNING_WEATHER, REQ_MORNING_WEATHER)
            return
        }
        val app = context.applicationContext as? ChronoDayApplication
        val sleep = com.chronoday.app.alarm.SleepScheduleStore.get(context)
        val triggerMs: Long? = if (sleep.enabled && app != null) {
            // 完全跟随「作息」的起床时间与重复规则（自动跳过周末、法定节假日及「跳过下次」）
            val baseNow = if (forceNextDay) {
                LocalDate.now().plusDays(1).atStartOfDay()
            } else {
                LocalDateTime.now()
            }
            val nextWake = app.container.alarmScheduleCalculator
                .computeNextTrigger(sleep.toVirtualWakeAlarm(), baseNow)
            nextWake?.triggerDateTime?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        } else {
            // 未开启作息时兜底每日 08:00 静默推送
            nextDailyTriggerMillis(8, 0, forceNextDay)
        }

        if (triggerMs == null) {
            cancelPending(context, ReminderAlarmReceiver.ACTION_MORNING_WEATHER, REQ_MORNING_WEATHER)
            return
        }
        scheduleExactAt(
            context = context,
            triggerAtMillis = triggerMs,
            action = ReminderAlarmReceiver.ACTION_MORNING_WEATHER,
            requestCode = REQ_MORNING_WEATHER
        )
    }

    fun resyncMorningWeatherWithSleep(context: Context) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        schedulerScope.launch {
            val prefs = runCatching { app.container.preferencesRepository.getPreferencesOnce() }.getOrNull()
                ?: return@launch
            scheduleMorningWeather(context, enabled = prefs.morningWeatherAlertEnabled)
        }
    }

    fun scheduleNextNoteReminder(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        schedulerScope.launch {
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
        var earliest: LocalDateTime? = null
        val today = now.toLocalDate()
        val tomorrowStart = today.plusDays(1).atStartOfDay()
        notes.forEach { note ->
            if (note.reminderType == NoteReminderType.NONE) return@forEach
            val timedChecklist = note.checklist.filter { it.hasReminderTime }
            if (timedChecklist.isNotEmpty()) {
                timedChecklist.forEach { item ->
                    val h = item.reminderHour ?: return@forEach
                    val m = item.reminderMinute ?: return@forEach
                    val time = LocalTime.of(h.coerceIn(0, 23), m.coerceIn(0, 59))
                    val baseNow = when {
                        item.isChecked && note.reminderType == NoteReminderType.ONCE -> return@forEach
                        item.isChecked -> tomorrowStart
                        else -> now
                    }
                    val candidate = note.nextTriggerDateTime(time, baseNow)
                    if (candidate != null && (earliest == null || candidate.isBefore(earliest))) {
                        earliest = candidate
                    }
                }
            } else {
                note.reminderTimes
                    .map { LocalTime.of(it.hour.coerceIn(0, 23), it.minute.coerceIn(0, 59)) }
                    .distinct()
                    .forEach { time ->
                        val candidate = note.nextTriggerDateTime(time, now)
                        if (candidate != null && (earliest == null || candidate.isBefore(earliest))) {
                            earliest = candidate
                        }
                    }
            }
        }
        return earliest
    }

    /**
     * 打开 App 时的纪念日当日补发兜底：
     * 若今天已有纪念日过了其设定的提醒时间（单独时间或全局默认）但后台被省电拦截未发，则立即补发（按纪念日+日期去重）。
     */
    fun catchUpTodayAnniversaryIfMissed(context: Context) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        schedulerScope.launch {
            val prefs = runCatching { app.container.preferencesRepository.getPreferencesOnce() }.getOrNull() ?: return@launch
            val items = runCatching { app.container.anniversaryRepository.getAllOnce() }.getOrDefault(emptyList())
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val hasMissed = items.any { item ->
                if (!item.reminderEnabled) return@any false
                if (hasAnniversaryItemFiredToday(context, item.id, today)) return@any false
                val h = (item.reminderHour ?: prefs.reminderHour).coerceIn(0, 23)
                val m = (item.reminderMinute ?: prefs.reminderMinute).coerceIn(0, 59)
                val target = LocalDateTime.of(today, LocalTime.of(h, m))
                now.isAfter(target)
            }
            if (hasMissed) {
                ReminderAlarmReceiver.runAnniversaryCheck(context)
            }
        }
    }

    fun hasAnniversaryItemFiredToday(context: Context, anniversaryId: Long, today: LocalDate = LocalDate.now()): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        return sp.getBoolean(annivItemKey(anniversaryId, today), false)
    }

    fun markAnniversaryItemFiredToday(context: Context, anniversaryId: Long, today: LocalDate = LocalDate.now()) {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        sp.edit().putBoolean(annivItemKey(anniversaryId, today), true).apply()
    }

    fun cleanupStaleAnniversaryKeys(context: Context, today: LocalDate = LocalDate.now()) {
        val sp = context.applicationContext.getSharedPreferences(PREF_DEDUP, Context.MODE_PRIVATE)
        val todayStr = today.toString()
        val staleKeys = sp.all.keys.filter { key ->
            key.startsWith("anniv_item_") && !key.endsWith("_$todayStr")
        }
        if (staleKeys.isNotEmpty()) {
            sp.edit().apply { staleKeys.forEach { remove(it) } }.apply()
        }
    }

    private fun annivItemKey(anniversaryId: Long, today: LocalDate): String =
        "anniv_item_${anniversaryId}_${today}"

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
        val tabRoute = when (action) {
            ReminderAlarmReceiver.ACTION_ANNIVERSARY_REMINDER -> "anniversary"
            ReminderAlarmReceiver.ACTION_NOTE_REMINDER -> "notes"
            else -> "weather"
        }
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode + 1000,
            com.chronoday.app.MainActivity.createOpenTabIntent(context, tabRoute),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (AlarmScheduler.canScheduleExactAlarms(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pi)
            }.onFailure {
                runCatching {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }.onFailure {
                    runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
                }
            }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
        }
    }

    fun scheduleSnoozedTodoNotification(
        context: Context,
        noteId: Long,
        itemId: String,
        title: String,
        body: String,
        delayMinutes: Int = 10
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val notifId = NotificationHelper.todoNotificationId(noteId, itemId)
        val requestCode = notifId + 120000
        val triggerAtMillis = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_FIRE_SNOOZED_TODO
            putExtra(ReminderAlarmReceiver.EXTRA_NOTE_ID, noteId)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_ITEM_ID, itemId)
            putExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, notifId)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_BODY, body)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val showIntent = PendingIntent.getActivity(
            context,
            requestCode + 1000,
            com.chronoday.app.MainActivity.createOpenTabIntent(context, "notes"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (AlarmScheduler.canScheduleExactAlarms(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pi)
            }.onFailure {
                runCatching {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }.onFailure {
                    runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
                }
            }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi) }
        }
    }

    fun cancelSnoozedTodoNotification(context: Context, noteId: Long, itemId: String) {
        val requestCode = NotificationHelper.todoNotificationId(noteId, itemId) + 120000
        cancelPending(context, ReminderAlarmReceiver.ACTION_FIRE_SNOOZED_TODO, requestCode)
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
