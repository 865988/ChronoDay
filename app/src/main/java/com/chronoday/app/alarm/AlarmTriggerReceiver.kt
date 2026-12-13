package com.chronoday.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.MainActivity
import com.chronoday.app.R
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.SleepSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * 接收 AlarmManager 到点广播：
 * - 普通闹钟 / 作息起床闹钟：拉起前台响铃服务，并自动处理单次关闭或下一次调度；
 * - 作息就寝提醒：发送一条带声音与柔和震动的通知提醒，并自动调度下一次就寝提醒。
 */
class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            ACTION_BEDTIME_REMINDER -> {
                handleBedtimeReminder(context, intent)
                return
            }
            ACTION_PRE_ALARM_NOTICE -> {
                handlePreAlarmNotice(context, intent)
                return
            }
            ACTION_DISMISS_UPCOMING_ALARM -> {
                handleDismissUpcomingAlarm(context, intent)
                return
            }
            ACTION_SLEEP_DND_START -> {
                enterSleepDnd(context)
                return
            }
            ACTION_SLEEP_DND_END -> {
                exitSleepDndIfActive(context)
                runCatching {
                    AlarmScheduler.scheduleSleepSchedule(
                        context = context,
                        now = LocalDateTime.now().plusMinutes(1)
                    )
                }
                return
            }
            ACTION_ALARM_TRIGGER -> Unit
            else -> return
        }

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty()
        val ringtoneUri = intent.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI).orEmpty()
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val crescendo = intent.getBooleanExtra(AlarmScheduler.EXTRA_CRESCENDO, true)
        val snoozeMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 10)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        if (isSnooze && alarmId > 0L) {
            AlarmSnoozeStore.clearSnooze(context, alarmId)
        }
        if (alarmId > 0L) {
            cancelPreAlarmNotification(context, alarmId)
        }

        // 1. 立即拉起前台响铃服务（播放铃声、震动、弹全屏响铃页）
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = AlarmRingingService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, ringtoneUri)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_CRESCENDO, crescendo)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }

        // 2. 作息起床闹钟到点后自动清除跳过标记、退出睡眠勿扰并调度下一次
        if (alarmId == SleepSchedule.SLEEP_WAKE_ALARM_ID && !isSnooze) {
            runCatching {
                exitSleepDndIfActive(context)
                val current = SleepScheduleStore.get(context)
                val cleared = if (current.skipNextWakeDateIso != null) {
                    current.copy(skipNextWakeDateIso = null).also { SleepScheduleStore.save(context, it) }
                } else {
                    current
                }
                AlarmScheduler.scheduleSleepSchedule(
                    context = context,
                    schedule = cleared,
                    now = LocalDateTime.now().plusMinutes(1)
                )
            }
            return
        }

        // 3. 普通闹钟：异步更新数据库状态并调度下一次响铃
        if (alarmId > 0L && !isSnooze) {
            val app = context.applicationContext as? ChronoDayApplication ?: return
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    runCatching {
                        val alarm = app.container.alarmRepository.getById(alarmId) ?: return@runCatching
                        if (alarm.repeatMode == AlarmRepeatMode.ONCE) {
                            app.container.alarmRepository.setEnabled(alarmId, false)
                            app.container.alarmRepository.setSkipNextDate(alarmId, null)
                        } else {
                            // 清除已过期的跳过标记，并基于当前时间 + 1 分钟调度下一次
                            val cleared = if (alarm.skipNextDateIso != null) {
                                app.container.alarmRepository.setSkipNextDate(alarmId, null)
                                alarm.copy(skipNextDateIso = null)
                            } else {
                                alarm
                            }
                            if (cleared.enabled) {
                                AlarmScheduler.scheduleAlarm(
                                    context = context,
                                    alarm = cleared,
                                    now = LocalDateTime.now().plusMinutes(1)
                                )
                            }
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    private fun handlePreAlarmNotice(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty()
        val timeText = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_TIME_TEXT).orEmpty()
        val scheduledDateIso = intent.getStringExtra(AlarmScheduler.EXTRA_SCHEDULED_DATE_ISO).orEmpty()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID_PRE_ALARM,
            "闹钟即将响铃预告",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "闹钟响铃前 30 分钟静默提示，支持提前关闭本次闹钟"
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)

        val openPi = PendingIntent.getActivity(
            context,
            preNoticeNotifId(alarmId),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_TAB, "alarm")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getBroadcast(
            context,
            preNoticeNotifId(alarmId) + 5000,
            Intent(context, AlarmTriggerReceiver::class.java).apply {
                action = ACTION_DISMISS_UPCOMING_ALARM
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmScheduler.EXTRA_SCHEDULED_DATE_ISO, scheduledDateIso)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (timeText.isNotBlank()) "$timeText 闹钟即将响铃" else "闹钟即将响铃"
        val body = if (label.isNotBlank()) "「$label」· 若已提前醒来可点此关闭本次闹钟" else "若已提前醒来，可点击下方提前关闭本次闹钟"

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_PRE_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .addAction(0, "提前关闭", dismissPi)
            .build()

        runCatching { nm.notify(preNoticeNotifId(alarmId), notification) }
    }

    private fun handleDismissUpcomingAlarm(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return
        val scheduledDateIso = intent.getStringExtra(AlarmScheduler.EXTRA_SCHEDULED_DATE_ISO)
            ?.takeIf { it.isNotBlank() }
            ?: java.time.LocalDate.now().toString()

        cancelPreAlarmNotification(context, alarmId)
        AlarmScheduler.cancelAlarm(context, alarmId)

        if (alarmId == SleepSchedule.SLEEP_WAKE_ALARM_ID) {
            val current = SleepScheduleStore.get(context)
            val updated = current.copy(skipNextWakeDateIso = scheduledDateIso)
            SleepScheduleStore.save(context, updated)
            AlarmScheduler.scheduleSleepSchedule(context, updated)
            return
        }

        val app = context.applicationContext as? ChronoDayApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching {
                    val alarm = app.container.alarmRepository.getById(alarmId) ?: return@runCatching
                    if (alarm.repeatMode == AlarmRepeatMode.ONCE) {
                        app.container.alarmRepository.setEnabled(alarmId, false)
                        app.container.alarmRepository.setSkipNextDate(alarmId, null)
                    } else {
                        val updated = alarm.copy(skipNextDateIso = scheduledDateIso)
                        app.container.alarmRepository.setSkipNextDate(alarmId, scheduledDateIso)
                        if (updated.enabled) {
                            AlarmScheduler.scheduleAlarm(context, updated)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleBedtimeReminder(context: Context, intent: Intent) {
        val schedule = SleepScheduleStore.get(context)
        val bedtimeText = intent.getStringExtra(AlarmScheduler.EXTRA_BEDTIME_TEXT) ?: schedule.formattedBedtime()
        val wakeText = intent.getStringExtra(AlarmScheduler.EXTRA_WAKE_TEXT) ?: schedule.formattedWakeTime()
        val durationText = intent.getStringExtra(AlarmScheduler.EXTRA_SLEEP_DURATION_TEXT) ?: schedule.sleepDurationText()
        val leadMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_BEDTIME_LEAD_MINUTES, schedule.bedtimeRemindMinutesBefore)

        postBedtimeNotification(
            context = context,
            bedtimeText = bedtimeText,
            wakeText = wakeText,
            durationText = durationText,
            leadMinutes = leadMinutes,
            isTest = false
        )

        // 自动调度下一次就寝提醒
        runCatching {
            AlarmScheduler.scheduleSleepSchedule(
                context = context,
                schedule = schedule,
                now = LocalDateTime.now().plusMinutes(1)
            )
        }
    }

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.chronoday.app.ACTION_ALARM_TRIGGER"
        const val ACTION_BEDTIME_REMINDER = "com.chronoday.app.ACTION_BEDTIME_REMINDER"
        const val ACTION_PRE_ALARM_NOTICE = "com.chronoday.app.ACTION_PRE_ALARM_NOTICE"
        const val ACTION_DISMISS_UPCOMING_ALARM = "com.chronoday.app.ACTION_DISMISS_UPCOMING_ALARM"
        const val ACTION_SLEEP_DND_START = "com.chronoday.app.ACTION_SLEEP_DND_START"
        const val ACTION_SLEEP_DND_END = "com.chronoday.app.ACTION_SLEEP_DND_END"

        private const val CHANNEL_ID_BEDTIME = "chronoday_bedtime_reminder"
        private const val CHANNEL_ID_PRE_ALARM = "chronoday_pre_alarm_notice"
        private const val NOTIFICATION_ID_BEDTIME = 9102

        private fun preNoticeNotifId(alarmId: Long): Int = (9300 + (alarmId % 500L)).toInt()

        fun cancelPreAlarmNotification(context: Context, alarmId: Long) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching { nm.cancel(preNoticeNotifId(alarmId)) }
        }

        fun sendTestBedtimeNotification(context: Context, schedule: SleepSchedule) {
            postBedtimeNotification(
                context = context,
                bedtimeText = schedule.formattedBedtime(),
                wakeText = schedule.formattedWakeTime(),
                durationText = schedule.sleepDurationText(),
                leadMinutes = schedule.bedtimeRemindMinutesBefore.coerceAtLeast(0),
                isTest = true
            )
        }

        private fun postBedtimeNotification(
            context: Context,
            bedtimeText: String,
            wakeText: String,
            durationText: String,
            leadMinutes: Int,
            isTest: Boolean
        ) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID_BEDTIME,
                "就寝提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "作息就寝时间带声音的通知提醒"
                setSound(defaultSound, audioAttrs)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 260L, 180L, 260L)
            }
            nm.createNotificationChannel(channel)

            val contentIntent = PendingIntent.getActivity(
                context,
                88002,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_START_TAB, "alarm")
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val baseTitle = when {
                leadMinutes == 60 -> "还有 1 小时就寝"
                leadMinutes > 0 -> "还有 ${leadMinutes} 分钟就寝"
                else -> "该准备就寝休息啦"
            }
            val title = if (isTest) "测试 · $baseTitle" else baseTitle
            val body = "计划 $bedtimeText 就寝 · $wakeText 起床（预计睡眠 $durationText）"

            val notification = NotificationCompat.Builder(context, CHANNEL_ID_BEDTIME)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setSound(defaultSound)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()

            runCatching { nm.notify(NOTIFICATION_ID_BEDTIME, notification) }
        }

        fun enterSleepDnd(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (!nm.isNotificationPolicyAccessGranted) return
            runCatching {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                SleepScheduleStore.setDndActivatedByApp(context, true)
            }
        }

        fun exitSleepDndIfActive(context: Context) {
            if (!SleepScheduleStore.isDndActivatedByApp(context)) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (!nm.isNotificationPolicyAccessGranted) {
                SleepScheduleStore.setDndActivatedByApp(context, false)
                return
            }
            runCatching {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                SleepScheduleStore.setDndActivatedByApp(context, false)
            }
        }
    }
}
