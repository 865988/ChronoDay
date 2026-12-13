package com.chronoday.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.AlarmRepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/**
 * 接收 AlarmManager 到点广播，拉起前台响铃服务，并自动处理单次关闭或重复闹钟的下一次调度。
 */
class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_ALARM_TRIGGER) return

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

        // 2. 异步更新数据库状态并调度下一次响铃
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

    companion object {
        const val ACTION_ALARM_TRIGGER = "com.chronoday.app.ACTION_ALARM_TRIGGER"
    }
}
