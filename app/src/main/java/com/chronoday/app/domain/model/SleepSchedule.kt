package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate

@Serializable
enum class SleepDndMode(val displayName: String) {
    /** 仅跟随作息周期（休息日/跳过下次时不进勿扰） */
    FOLLOW_SCHEDULE("跟随作息"),
    /** 每天按作息相同时间自动进出勿扰（周末/节假日不响闹钟） */
    DAILY_SAME("每天相同"),
    /** 工作日按作息时间，休息日（周末/节假日/跳过闹钟时）按独立勿扰时段 */
    REST_DAY_CUSTOM("休息日单独")
}

/**
 * 作息闹钟配置：
 * - 就寝时间：按设定提前量发送一条带声音的温柔通知提醒；
 * - 起床时间：按正常闹钟走全屏响铃与贪睡通道（支持中国法定工作日、大小周、自定义星期等）。
 */
@Serializable
data class SleepSchedule(
    val enabled: Boolean = false,
    val wakeAlarmEnabled: Boolean = true,
    val bedtimeHour: Int = 23,
    val bedtimeMinute: Int = 0,
    val wakeHour: Int = 7,
    val wakeMinute: Int = 30,
    /** 就寝提醒提前分钟数：-1 = 关闭，0 = 准时，15/30/45/60 = 提前对应分钟 */
    val bedtimeRemindMinutesBefore: Int = 15,
    val repeatMode: AlarmRepeatMode = AlarmRepeatMode.CHINA_WORKDAY,
    val weekdaysMask: Int = AlarmItem.DEFAULT_WEEKDAYS_MASK,
    val bigWeekAnchorEpochDay: Long = LocalDate.now().toEpochDay(),
    val ringtoneUri: String = "",
    val ringtoneTitle: String = "系统默认闹钟",
    val vibrate: Boolean = true,
    val crescendo: Boolean = false,
    val snoozeMinutes: Int = 10,
    /** 开启后，在就寝时间自动进入系统勿扰模式，起床时间自动退出 */
    val sleepDndEnabled: Boolean = false,
    /** 睡眠勿扰生效模式：默认每天相同时间（含周末与节假日） */
    val sleepDndMode: SleepDndMode = SleepDndMode.DAILY_SAME,
    /** 休息日单独勿扰开始时间（默认 23:30） */
    val restDayDndStartHour: Int = 23,
    val restDayDndStartMinute: Int = 30,
    /** 休息日单独勿扰结束时间（默认 09:30） */
    val restDayDndEndHour: Int = 9,
    val restDayDndEndMinute: Int = 30,
    /** 若设置了「跳过下次」，记录被跳过的起床日期 ISO（同时跳过对应就寝提醒） */
    val skipNextWakeDateIso: String? = null
) {
    fun formattedBedtime(): String = "%02d:%02d".format(bedtimeHour.coerceIn(0, 23), bedtimeMinute.coerceIn(0, 59))

    fun formattedWakeTime(): String = "%02d:%02d".format(wakeHour.coerceIn(0, 23), wakeMinute.coerceIn(0, 59))

    fun formattedRestDayDndStart(): String =
        "%02d:%02d".format(restDayDndStartHour.coerceIn(0, 23), restDayDndStartMinute.coerceIn(0, 59))

    fun formattedRestDayDndEnd(): String =
        "%02d:%02d".format(restDayDndEndHour.coerceIn(0, 23), restDayDndEndMinute.coerceIn(0, 59))

    fun sleepDurationMinutes(): Int {
        val bedTotal = bedtimeHour.coerceIn(0, 23) * 60 + bedtimeMinute.coerceIn(0, 59)
        val wakeTotal = wakeHour.coerceIn(0, 23) * 60 + wakeMinute.coerceIn(0, 59)
        val diff = (wakeTotal - bedTotal + 24 * 60) % (24 * 60)
        return if (diff == 0) 24 * 60 else diff
    }

    fun sleepDurationText(): String {
        val total = sleepDurationMinutes()
        val h = total / 60
        val m = total % 60
        return when {
            h > 0 && m > 0 -> "${h}小时${m}分钟"
            h > 0 -> "${h}小时"
            else -> "${m}分钟"
        }
    }

    fun bedtimeRemindLabel(): String = when (bedtimeRemindMinutesBefore) {
        REMIND_OFF -> "关闭"
        0 -> "准时提醒"
        60 -> "提前1小时"
        else -> "提前${bedtimeRemindMinutesBefore}分钟"
    }

    fun isDaySelected(dayOfWeek: DayOfWeek): Boolean {
        val bit = 1 shl (dayOfWeek.value - 1)
        return (weekdaysMask and bit) != 0
    }

    fun repeatSummary(): String = toVirtualWakeAlarm().repeatSummary()

    /**
     * 转为虚拟 AlarmItem，直接复用现有的节假日/大小周计算引擎与全屏响铃调度器。
     */
    fun toVirtualWakeAlarm(): AlarmItem = AlarmItem(
        id = SLEEP_WAKE_ALARM_ID,
        hour = wakeHour.coerceIn(0, 23),
        minute = wakeMinute.coerceIn(0, 59),
        second = 0,
        label = "作息 · 起床闹钟",
        enabled = enabled && wakeAlarmEnabled,
        repeatMode = if (repeatMode == AlarmRepeatMode.ONCE) AlarmRepeatMode.DAILY else repeatMode,
        weekdaysMask = weekdaysMask,
        bigWeekAnchorEpochDay = bigWeekAnchorEpochDay,
        ringtoneUri = ringtoneUri,
        ringtoneTitle = ringtoneTitle,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        skipNextDateIso = skipNextWakeDateIso
    )

    companion object {
        /** 预留给「作息起床闹钟」的固定 ID，避免与普通闹钟自增主键冲突 */
        const val SLEEP_WAKE_ALARM_ID = 900_001L
        const val REMIND_OFF = -1
        val REMIND_BEFORE_OPTIONS = listOf(REMIND_OFF, 0, 15, 30, 45, 60)
        val SUPPORTED_REPEAT_MODES = listOf(
            AlarmRepeatMode.CHINA_WORKDAY,
            AlarmRepeatMode.DAILY,
            AlarmRepeatMode.BIG_SMALL_WEEK,
            AlarmRepeatMode.CUSTOM_WEEKDAYS
        )
    }
}
