package com.chronoday.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.MainActivity
import com.chronoday.app.domain.model.AlarmItem
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 系统级精准闹钟调度器：
 * 优先使用 AlarmManager.setAlarmClock（系统最高优先级闹钟通道，不受 Doze 省电延迟），
 * 权限受限时平滑降级至 setAndAllowWhileIdle，永不因权限抛 SecurityException。
 */
object AlarmScheduler {

    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_LABEL = "extra_alarm_label"
    const val EXTRA_RINGTONE_URI = "extra_ringtone_uri"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_CRESCENDO = "extra_crescendo"
    const val EXTRA_SNOOZE_MINUTES = "extra_snooze_minutes"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_SCHEDULED_DATE_ISO = "extra_scheduled_date_iso"

    fun canScheduleExactAlarms(context: Context): Boolean {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return runCatching { am.canScheduleExactAlarms() }.getOrDefault(true)
    }

    fun scheduleAlarm(context: Context, alarm: AlarmItem, now: LocalDateTime = LocalDateTime.now()): Long? {
        if (!alarm.enabled || alarm.id <= 0L) {
            cancelAlarm(context, alarm.id)
            return null
        }
        val app = context.applicationContext as? ChronoDayApplication ?: return null
        val next = app.container.alarmScheduleCalculator.computeNextTrigger(alarm, now)
        if (next == null) {
            cancelAlarm(context, alarm.id)
            return null
        }

        val triggerAtMillis = next.triggerDateTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val scheduledDateIso = next.triggerDateTime.toLocalDate().toString()
        val operation = buildTriggerPendingIntent(
            context = context,
            alarm = alarm,
            isSnooze = false,
            scheduledDateIso = scheduledDateIso
        )
        scheduleExactAt(context, triggerAtMillis, operation)

        // 仅作息起床闹钟发送响铃前 30 分钟静默预告通知（带「提前关闭」按钮），普通闹钟不需要提前通知
        val isSleepWakeAlarm = alarm.id == com.chronoday.app.domain.model.SleepSchedule.SLEEP_WAKE_ALARM_ID
        val preNoticeAt = triggerAtMillis - PRE_ALARM_LEAD_MS
        if (isSleepWakeAlarm && preNoticeAt > System.currentTimeMillis() + 60_000L) {
            val prePi = buildPreAlarmNoticePendingIntent(context, alarm, scheduledDateIso)
            scheduleExactReminderAt(context, preNoticeAt, prePi)
        } else {
            cancelPreAlarmNotice(context, alarm.id)
        }
        return triggerAtMillis
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Long,
        label: String,
        ringtoneUri: String,
        vibrate: Boolean,
        crescendo: Boolean,
        snoozeMinutes: Int
    ): Long {
        val triggerAtMillis = System.currentTimeMillis() + snoozeMinutes.coerceIn(1, 60) * 60_000L
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_ALARM_TRIGGER
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_ALARM_LABEL, label)
            putExtra(EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_CRESCENDO, crescendo)
            putExtra(EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(EXTRA_IS_SNOOZE, true)
        }
        val reqCode = snoozeRequestCode(alarmId)
        val operation = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleExactAt(context, triggerAtMillis, operation)
        AlarmSnoozeStore.setSnooze(context, alarmId, triggerAtMillis)
        return triggerAtMillis
    }

    fun cancelSnooze(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val normalIntent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_ALARM_TRIGGER
        }
        PendingIntent.getBroadcast(
            context,
            snoozeRequestCode(alarmId),
            normalIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am?.cancel(pi)
            pi.cancel()
        }
        AlarmSnoozeStore.clearSnooze(context, alarmId)
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        val normalIntent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_ALARM_TRIGGER
        }
        PendingIntent.getBroadcast(
            context,
            normalRequestCode(alarmId),
            normalIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }

        cancelPreAlarmNotice(context, alarmId)
        cancelSnooze(context, alarmId)
    }

    fun cancelPreAlarmNotice(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_PRE_ALARM_NOTICE
        }
        PendingIntent.getBroadcast(
            context,
            preNoticeRequestCode(alarmId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am?.cancel(pi)
            pi.cancel()
        }
        AlarmTriggerReceiver.cancelPreAlarmNotification(context, alarmId)
    }

    suspend fun rescheduleAllEnabled(context: Context) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        val alarms = runCatching { app.container.alarmRepository.getAllOnce() }.getOrDefault(emptyList())
        val now = LocalDateTime.now()
        alarms.forEach { alarm ->
            if (alarm.enabled) {
                scheduleAlarm(context, alarm, now)
            } else {
                cancelAlarm(context, alarm.id)
            }
        }
        scheduleSleepSchedule(context, SleepScheduleStore.get(context), now)
    }

    /**
     * 调度「作息闹钟」：
     * - 起床闹钟走正常精准闹钟通道（全屏响铃 + 铃声 + 贪睡 + 30 分钟前静默预告）；
     * - 就寝提醒走精准定时广播通道，到点发送带声音的通知提醒；
     * - 睡眠勿扰（已授权时）在就寝时间自动开启系统勿扰、起床时间自动退出。
     */
    fun scheduleSleepSchedule(
        context: Context,
        schedule: com.chronoday.app.domain.model.SleepSchedule = SleepScheduleStore.get(context),
        now: LocalDateTime = LocalDateTime.now()
    ) {
        val app = context.applicationContext as? ChronoDayApplication ?: return
        val calc = app.container.alarmScheduleCalculator

        // 1. 起床响铃
        if (schedule.enabled && schedule.wakeAlarmEnabled) {
            scheduleAlarm(context, schedule.toVirtualWakeAlarm(), now)
        } else {
            cancelAlarm(context, com.chronoday.app.domain.model.SleepSchedule.SLEEP_WAKE_ALARM_ID)
        }

        // 2. 就寝提醒（带声音通知）
        val nextBedtime = calc.computeNextBedtimeReminder(schedule, now)
        if (nextBedtime != null) {
            val triggerAtMillis = nextBedtime
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            val pi = buildBedtimePendingIntent(context, schedule)
            scheduleExactReminderAt(context, triggerAtMillis, pi)
        } else {
            cancelBedtimeReminder(context)
        }

        // 3. 睡眠勿扰（需用户授予系统勿扰权限）
        val dndWindow = calc.computeNextSleepDndWindow(schedule, now)
        if (dndWindow != null) {
            val (startDt, endDt) = dndWindow
            val startMs = startDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val endMs = endDt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            if (startMs > System.currentTimeMillis()) {
                scheduleExactReminderAt(context, startMs, buildSleepDndPendingIntent(context, isStart = true))
            } else {
                cancelSleepDndAlarm(context, isStart = true)
            }
            if (endMs > System.currentTimeMillis()) {
                scheduleExactReminderAt(context, endMs, buildSleepDndPendingIntent(context, isStart = false))
            } else {
                cancelSleepDndAlarm(context, isStart = false)
            }
        } else {
            cancelSleepDndAlarm(context, isStart = true)
            cancelSleepDndAlarm(context, isStart = false)
            AlarmTriggerReceiver.exitSleepDndIfActive(context)
        }

        // 4. 联动同步早安天气静默播报（跟随作息起床时间与节假日规则）
        com.chronoday.app.worker.ReminderAlarmScheduler.resyncMorningWeatherWithSleep(context)
    }

    fun cancelSleepSchedule(context: Context) {
        cancelAlarm(context, com.chronoday.app.domain.model.SleepSchedule.SLEEP_WAKE_ALARM_ID)
        cancelBedtimeReminder(context)
        cancelSleepDndAlarm(context, isStart = true)
        cancelSleepDndAlarm(context, isStart = false)
        AlarmTriggerReceiver.exitSleepDndIfActive(context)
        com.chronoday.app.worker.ReminderAlarmScheduler.resyncMorningWeatherWithSleep(context)
    }

    fun cancelBedtimeReminder(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_BEDTIME_REMINDER
        }
        PendingIntent.getBroadcast(
            context,
            BEDTIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun cancelSleepDndAlarm(context: Context, isStart: Boolean) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = if (isStart) AlarmTriggerReceiver.ACTION_SLEEP_DND_START else AlarmTriggerReceiver.ACTION_SLEEP_DND_END
        }
        val reqCode = if (isStart) SLEEP_DND_START_REQUEST_CODE else SLEEP_DND_END_REQUEST_CODE
        PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { pi ->
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildSleepDndPendingIntent(context: Context, isStart: Boolean): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = if (isStart) AlarmTriggerReceiver.ACTION_SLEEP_DND_START else AlarmTriggerReceiver.ACTION_SLEEP_DND_END
        }
        val reqCode = if (isStart) SLEEP_DND_START_REQUEST_CODE else SLEEP_DND_END_REQUEST_CODE
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPreAlarmNoticePendingIntent(
        context: Context,
        alarm: AlarmItem,
        scheduledDateIso: String
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_PRE_ALARM_NOTICE
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_ALARM_TIME_TEXT, alarm.formattedTime())
            putExtra(EXTRA_SCHEDULED_DATE_ISO, scheduledDateIso)
        }
        return PendingIntent.getBroadcast(
            context,
            preNoticeRequestCode(alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactReminderAt(context: Context, triggerAtMillis: Long, operation: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val showIntent = PendingIntent.getActivity(
            context,
            90002,
            MainActivity.createOpenTabIntent(context, "alarm"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (canScheduleExactAlarms(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation)
            }.onFailure {
                runCatching {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
                }.onFailure {
                    runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation) }
                }
            }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation) }
        }
    }

    private fun buildBedtimePendingIntent(
        context: Context,
        schedule: com.chronoday.app.domain.model.SleepSchedule
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_BEDTIME_REMINDER
            putExtra(EXTRA_BEDTIME_TEXT, schedule.formattedBedtime())
            putExtra(EXTRA_WAKE_TEXT, schedule.formattedWakeTime())
            putExtra(EXTRA_SLEEP_DURATION_TEXT, schedule.sleepDurationText())
            putExtra(EXTRA_BEDTIME_LEAD_MINUTES, schedule.bedtimeRemindMinutesBefore)
        }
        return PendingIntent.getBroadcast(
            context,
            BEDTIME_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactAt(context: Context, triggerAtMillis: Long, operation: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val showIntent = PendingIntent.getActivity(
            context,
            90001,
            MainActivity.createOpenTabIntent(context, "alarm"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (canScheduleExactAlarms(context)) {
            runCatching {
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), operation)
            }.onFailure {
                runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation) }
            }
        } else {
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation) }
        }
    }

    private fun buildTriggerPendingIntent(
        context: Context,
        alarm: AlarmItem,
        isSnooze: Boolean,
        scheduledDateIso: String
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = AlarmTriggerReceiver.ACTION_ALARM_TRIGGER
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_LABEL, alarm.label)
            putExtra(EXTRA_RINGTONE_URI, alarm.ringtoneUri)
            putExtra(EXTRA_VIBRATE, alarm.vibrate)
            putExtra(EXTRA_CRESCENDO, alarm.crescendo)
            putExtra(EXTRA_SNOOZE_MINUTES, alarm.snoozeMinutes)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_SCHEDULED_DATE_ISO, scheduledDateIso)
        }
        return PendingIntent.getBroadcast(
            context,
            normalRequestCode(alarm.id),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    const val EXTRA_ALARM_TIME_TEXT = "extra_alarm_time_text"
    const val EXTRA_BEDTIME_TEXT = "extra_bedtime_text"
    const val EXTRA_WAKE_TEXT = "extra_wake_text"
    const val EXTRA_SLEEP_DURATION_TEXT = "extra_sleep_duration_text"
    const val EXTRA_BEDTIME_LEAD_MINUTES = "extra_bedtime_lead_minutes"
    private const val PRE_ALARM_LEAD_MS = 30 * 60_000L
    private const val BEDTIME_REQUEST_CODE = 88001
    private const val SLEEP_DND_START_REQUEST_CODE = 88010
    private const val SLEEP_DND_END_REQUEST_CODE = 88011

    private fun normalRequestCode(alarmId: Long): Int = (40000 + (alarmId % 20000L)).toInt()
    private fun snoozeRequestCode(alarmId: Long): Int = (60000 + (alarmId % 20000L)).toInt()
    private fun preNoticeRequestCode(alarmId: Long): Int = (70000 + (alarmId % 15000L)).toInt()
}
