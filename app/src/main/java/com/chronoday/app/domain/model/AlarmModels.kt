package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

@Serializable
enum class AlarmRepeatMode(val label: String, val shortLabel: String) {
    ONCE("仅一次", "单次"),
    DAILY("每天", "每天"),
    CHINA_WORKDAY("中国法定工作日", "法定工作日"),
    CHINA_HOLIDAY_WEEKEND("仅节假日与周末", "节假日/周末"),
    CUSTOM_WEEKDAYS("自定义星期", "自定义"),
    BIG_SMALL_WEEK("大小周（隔周单休）", "大小周")
}

@Serializable
data class AlarmItem(
    val id: Long = 0L,
    val hour: Int = 7,
    val minute: Int = 30,
    val second: Int = 0,
    val label: String = "",
    val enabled: Boolean = true,
    val repeatMode: AlarmRepeatMode = AlarmRepeatMode.CHINA_WORKDAY,
    /** 自定义星期位掩码：bit 0 = 周一 ... bit 6 = 周日，默认周一至周五 (0b0011111 = 31) */
    val weekdaysMask: Int = DEFAULT_WEEKDAYS_MASK,
    /** 大小周「大周（单休周六上班）」参考基准日（epochDay），用于判断某周为大周或小周 */
    val bigWeekAnchorEpochDay: Long = LocalDate.now().toEpochDay(),
    /** 系统铃声 URI，空串表示系统默认闹钟铃声，SILENT_RINGTONE_URI 表示静音（仅震动） */
    val ringtoneUri: String = "",
    val ringtoneTitle: String = "系统默认闹钟",
    val vibrate: Boolean = true,
    val crescendo: Boolean = true,
    val snoozeMinutes: Int = 10,
    /** 若设置了「跳过下一次」，记录被跳过日期的 ISO 字符串（如 2026-10-08） */
    val skipNextDateIso: String? = null
) {
    /** 秒为 0 时显示 HH:mm，非 0 时显示 HH:mm:ss */
    fun formattedTime(): String {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val s = second.coerceIn(0, 59)
        return if (s == 0) "%02d:%02d".format(h, m) else "%02d:%02d:%02d".format(h, m, s)
    }

    /** 始终显示完整 HH:mm:ss */
    fun formattedFullTime(): String =
        "%02d:%02d:%02d".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59), second.coerceIn(0, 59))

    fun isDaySelected(dayOfWeek: DayOfWeek): Boolean {
        val bit = 1 shl (dayOfWeek.value - 1)
        return (weekdaysMask and bit) != 0
    }

    fun repeatSummary(): String = when (repeatMode) {
        AlarmRepeatMode.ONCE -> "仅一次"
        AlarmRepeatMode.DAILY -> "每天"
        AlarmRepeatMode.CHINA_WORKDAY -> "法定工作日（跳过节假日 · 调休照常响）"
        AlarmRepeatMode.CHINA_HOLIDAY_WEEKEND -> "节假日与周末"
        AlarmRepeatMode.BIG_SMALL_WEEK -> "大小周（含节假日/调休）"
        AlarmRepeatMode.CUSTOM_WEEKDAYS -> {
            val names = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            val selected = (0..6).filter { (weekdaysMask and (1 shl it)) != 0 }.map { names[it] }
            when {
                selected.isEmpty() -> "未选星期"
                selected.size == 7 -> "每天"
                weekdaysMask == DEFAULT_WEEKDAYS_MASK -> "周一至周五"
                weekdaysMask == WEEKEND_MASK -> "周末"
                else -> selected.joinToString("、")
            }
        }
    }

    companion object {
        const val DEFAULT_WEEKDAYS_MASK = 0b0011111 // 周一至周五
        const val WEEKEND_MASK = 0b1100000 // 周六、周日
        const val SILENT_RINGTONE_URI = "chronoday://silent"
        val SNOOZE_OPTIONS = listOf(5, 10, 15)
    }
}

data class NextAlarmResult(
    val triggerDateTime: LocalDateTime,
    val countdownText: String,
    val holidayNote: String? = null
)
