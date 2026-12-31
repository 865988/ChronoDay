package com.chronoday.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.IBinder
import android.os.VibrationEffect
import android.os.VibratorManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.chronoday.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 闹钟前台响铃服务：
 * - 负责播放选定系统铃声（支持 25 秒平滑渐强）与震动；
 * - 发布高优先级 FullScreenIntent 通知以在锁屏/息屏状态唤醒全屏响铃页；
 * - 内置 5 分钟自动停止保护，并响应通知栏与响铃页的「关闭」「稍后提醒」操作。
 */
class AlarmRingingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var crescendoJob: Job? = null
    private var trimLoopJob: Job? = null
    private var autoStopJob: Job? = null

    private var activeAlarmId: Long = -1L
    private var activeLabel: String = ""
    private var activeRingtoneUri: String = ""
    private var activeVibrate: Boolean = true
    private var activeCrescendo: Boolean = false
    private var activeSnoozeMinutes: Int = 10

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                stopRingingAndFinish()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, activeAlarmId)
                val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL) ?: activeLabel
                val ringtoneUri = intent.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI) ?: activeRingtoneUri
                val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, activeVibrate)
                val crescendo = intent.getBooleanExtra(AlarmScheduler.EXTRA_CRESCENDO, activeCrescendo)
                val snoozeMin = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, activeSnoozeMinutes)
                AlarmScheduler.scheduleSnooze(
                    context = this,
                    alarmId = alarmId,
                    label = label,
                    ringtoneUri = ringtoneUri,
                    vibrate = vibrate,
                    crescendo = crescendo,
                    snoozeMinutes = snoozeMin
                )
                stopRingingAndFinish()
                return START_NOT_STICKY
            }
            else -> {
                activeAlarmId = intent?.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L
                activeLabel = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty()
                activeRingtoneUri = intent?.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI).orEmpty()
                activeVibrate = intent?.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true) ?: true
                activeCrescendo = intent?.getBooleanExtra(AlarmScheduler.EXTRA_CRESCENDO, false) ?: false
                activeSnoozeMinutes = intent?.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 10) ?: 10
                val isSnooze = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false

                isRinging = true
                _ringingState.value = RingingAlarmState(
                    alarmId = activeAlarmId,
                    label = activeLabel,
                    ringtoneUri = activeRingtoneUri,
                    vibrate = activeVibrate,
                    crescendo = activeCrescendo,
                    snoozeMinutes = activeSnoozeMinutes,
                    isSnooze = isSnooze
                )
                ensureAlarmChannel()
                val notification = buildRingingNotification(isSnooze)
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )

                startRingtone(activeRingtoneUri, activeCrescendo)
                if (activeVibrate) startVibration()
                releaseTriggerWakeLock()

                // 仅在锁屏或息屏时主动拉起全屏响铃页；已解锁使用手机时由顶部悬浮通知呈现，避免后台偷偷压栈
                val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
                val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                val shouldLaunchFullScreen = (km?.isKeyguardLocked == true) || (pm?.isInteractive == false)
                if (shouldLaunchFullScreen) {
                    runCatching {
                        startActivity(buildFullScreenActivityIntent(isSnooze))
                    }
                }

                // 5 分钟后自动停止响铃，防止无人响应无限耗电
                autoStopJob?.cancel()
                autoStopJob = serviceScope.launch {
                    delay(5 * 60 * 1000L)
                    stopRingingAndFinish()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureAlarmChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID_ALARM,
            "闹钟响铃",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "闹钟到点全屏唤醒与响铃控制"
            setSound(null, null) // 声音由服务内 MediaPlayer 精细控制（支持渐强）
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildFullScreenActivityIntent(isSnooze: Boolean): Intent {
        return Intent(this, AlarmRingingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, activeAlarmId)
            putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, activeLabel)
            putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, activeRingtoneUri)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, activeVibrate)
            putExtra(AlarmScheduler.EXTRA_CRESCENDO, activeCrescendo)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, activeSnoozeMinutes)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
    }

    private fun buildRingingNotification(isSnooze: Boolean): Notification {
        val fullScreenPi = PendingIntent.getActivity(
            this,
            91001,
            buildFullScreenActivityIntent(isSnooze),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPi = PendingIntent.getService(
            this,
            91002,
            Intent(this, AlarmRingingService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozePi = PendingIntent.getService(
            this,
            91003,
            Intent(this, AlarmRingingService::class.java).apply {
                action = ACTION_SNOOZE
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, activeAlarmId)
                putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, activeLabel)
                putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, activeRingtoneUri)
                putExtra(AlarmScheduler.EXTRA_VIBRATE, activeVibrate)
                putExtra(AlarmScheduler.EXTRA_CRESCENDO, activeCrescendo)
                putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, activeSnoozeMinutes)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val baseName = activeLabel.ifBlank { "时光闹钟" }
        val title = if (isSnooze) "稍后 · $baseName" else baseName
        val subtitle = "响铃中 · 划掉即关闭"
        val snoozeLabel = "稍后 ${activeSnoozeMinutes} 分钟"

        val customView = RemoteViews(packageName, R.layout.notification_alarm_ringing).apply {
            setTextViewText(R.id.tv_alarm_title, title)
            setTextViewText(R.id.tv_alarm_subtitle, subtitle)
            setTextViewText(R.id.btn_alarm_snooze, snoozeLabel)
            setOnClickPendingIntent(R.id.btn_alarm_snooze, snoozePi)
            setOnClickPendingIntent(R.id.btn_alarm_dismiss, dismissPi)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID_ALARM)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setColor(0xFFE53935.toInt())
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(customView)
            .setCustomBigContentView(customView)
            .setCustomHeadsUpContentView(customView)
            .setFullScreenIntent(fullScreenPi, true)
            .setContentIntent(fullScreenPi)
            .setDeleteIntent(dismissPi)
            .build()
    }

    private fun startRingtone(uriString: String, crescendo: Boolean) {
        stopRingtone()
        if (uriString == com.chronoday.app.domain.model.AlarmItem.SILENT_RINGTONE_URI) {
            return
        }
        val parsed = RingtoneUriHelper.parse(uriString)
        val uri: Uri = parsed.baseUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return

        runCatching {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmRingingService, uri)
                isLooping = !parsed.hasTrim
                prepare()
                val durationMs = duration.toLong().coerceAtLeast(0L)
                val trimStart = if (parsed.hasTrim) {
                    (parsed.startMs ?: 0L).coerceIn(0L, (durationMs - 500L).coerceAtLeast(0L))
                } else 0L
                val trimEnd = if (parsed.hasTrim) {
                    (parsed.endMs ?: durationMs).coerceIn(trimStart + 500L, durationMs.coerceAtLeast(trimStart + 500L))
                } else durationMs

                if (parsed.hasTrim && trimStart > 0L) {
                    seekTo(trimStart.toInt())
                }
                if (parsed.hasTrim) {
                    setOnCompletionListener { mp ->
                        runCatching {
                            mp.seekTo(trimStart.toInt())
                            mp.start()
                        }
                    }
                }
                val inCall = isInPhoneCall()
                val startVol = when {
                    inCall -> 0.14f
                    crescendo -> 0.15f
                    else -> 1.0f
                }
                setVolume(startVol, startVol)
                start()

                if (parsed.hasTrim && trimEnd > trimStart) {
                    trimLoopJob = serviceScope.launch {
                        while (true) {
                            delay(120L)
                            val pos = runCatching { currentPosition.toLong() }.getOrDefault(-1L)
                            if (pos >= trimEnd) {
                                runCatching { seekTo(trimStart.toInt()) }
                            }
                        }
                    }
                }
            }
            mediaPlayer = player

            // 通话中保持低音量柔和提醒，不执行渐强以免打断通话
            if (crescendo && !isInPhoneCall()) {
                crescendoJob = serviceScope.launch {
                    val steps = 25
                    for (i in 1..steps) {
                        delay(1000L)
                        if (isInPhoneCall()) {
                            runCatching { player.setVolume(0.14f, 0.14f) }
                            break
                        }
                        val vol = (0.15f + 0.85f * (i.toFloat() / steps)).coerceIn(0.15f, 1.0f)
                        runCatching { player.setVolume(vol, vol) }
                    }
                }
            }
        }
    }

    private fun isInPhoneCall(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager ?: return false
        return am.mode == android.media.AudioManager.MODE_IN_CALL ||
            am.mode == android.media.AudioManager.MODE_IN_COMMUNICATION ||
            am.mode == android.media.AudioManager.MODE_RINGTONE
    }

    private fun stopRingtone() {
        crescendoJob?.cancel()
        crescendoJob = null
        trimLoopJob?.cancel()
        trimLoopJob = null
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        runCatching {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager ?: return
            val pattern = if (isInPhoneCall()) {
                // 通话中采用柔和短脉冲，不打断交谈
                longArrayOf(0L, 200L, 900L, 200L, 1400L)
            } else {
                longArrayOf(0L, 550L, 450L, 550L, 950L)
            }
            val effect = VibrationEffect.createWaveform(pattern, 0)
            vm.defaultVibrator.vibrate(effect)
        }
    }

    private fun stopVibration() {
        runCatching {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager ?: return
            vm.defaultVibrator.cancel()
        }
    }

    private fun stopRingingAndFinish() {
        isRinging = false
        _ringingState.value = null
        releaseTriggerWakeLock()
        autoStopJob?.cancel()
        stopRingtone()
        stopVibration()
        sendBroadcast(Intent(ACTION_ALARM_STOPPED).setPackage(packageName))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRinging = false
        _ringingState.value = null
        releaseTriggerWakeLock()
        autoStopJob?.cancel()
        stopRingtone()
        stopVibration()
        serviceScope.cancel()
        super.onDestroy()
    }

    data class RingingAlarmState(
        val alarmId: Long,
        val label: String,
        val ringtoneUri: String,
        val vibrate: Boolean,
        val crescendo: Boolean,
        val snoozeMinutes: Int,
        val isSnooze: Boolean
    )

    companion object {
        @Volatile
        var isRinging: Boolean = false
            private set

        private val _ringingState = MutableStateFlow<RingingAlarmState?>(null)
        val ringingState: StateFlow<RingingAlarmState?> = _ringingState.asStateFlow()

        fun dismissRinging(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, AlarmRingingService::class.java).apply {
                        action = ACTION_DISMISS
                    }
                )
            }
        }

        fun snoozeRinging(context: Context, state: RingingAlarmState) {
            runCatching {
                context.startService(
                    Intent(context, AlarmRingingService::class.java).apply {
                        action = ACTION_SNOOZE
                        putExtra(AlarmScheduler.EXTRA_ALARM_ID, state.alarmId)
                        putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, state.label)
                        putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, state.ringtoneUri)
                        putExtra(AlarmScheduler.EXTRA_VIBRATE, state.vibrate)
                        putExtra(AlarmScheduler.EXTRA_CRESCENDO, state.crescendo)
                        putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, state.snoozeMinutes)
                    }
                )
            }
        }

        fun openRingingScreen(context: Context, state: RingingAlarmState) {
            runCatching {
                context.startActivity(
                    Intent(context, AlarmRingingActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(AlarmScheduler.EXTRA_ALARM_ID, state.alarmId)
                        putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, state.label)
                        putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, state.ringtoneUri)
                        putExtra(AlarmScheduler.EXTRA_VIBRATE, state.vibrate)
                        putExtra(AlarmScheduler.EXTRA_CRESCENDO, state.crescendo)
                        putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, state.snoozeMinutes)
                        putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, state.isSnooze)
                    }
                )
            }
        }

        @Volatile
        private var triggerWakeLock: android.os.PowerManager.WakeLock? = null

        fun acquireTriggerWakeLock(context: Context) {
            runCatching {
                val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager ?: return
                synchronized(this) {
                    val wl = triggerWakeLock ?: pm.newWakeLock(
                        android.os.PowerManager.PARTIAL_WAKE_LOCK,
                        "ChronoDay:AlarmTriggerWakeLock"
                    ).apply {
                        setReferenceCounted(false)
                    }.also { triggerWakeLock = it }
                    wl.acquire(15_000L)
                }
            }
        }

        fun releaseTriggerWakeLock() {
            runCatching {
                synchronized(this) {
                    triggerWakeLock?.let { wl ->
                        if (wl.isHeld) wl.release()
                    }
                    triggerWakeLock = null
                }
            }
        }

        const val CHANNEL_ID_ALARM = "chronoday_alarm_ringing"
        const val NOTIFICATION_ID = 49001
        const val ACTION_START_RINGING = "com.chronoday.app.ACTION_START_RINGING"
        const val ACTION_DISMISS = "com.chronoday.app.ACTION_ALARM_DISMISS"
        const val ACTION_SNOOZE = "com.chronoday.app.ACTION_ALARM_SNOOZE"
        const val ACTION_ALARM_STOPPED = "com.chronoday.app.ACTION_ALARM_STOPPED"
    }
}
