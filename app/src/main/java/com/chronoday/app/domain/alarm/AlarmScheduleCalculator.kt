package com.chronoday.app.domain.alarm

import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.NextAlarmResult
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 中国节假日闹钟下次响铃时间核心计算器：
 * 结合内置 china_holidays.json / LunarCalendarEngine，精确处理法定放假、调休补班、大小周与「跳过下一次」。
 */
class AlarmScheduleCalculator(
    private val lunarEngine: LunarCalendarEngine
) {

    fun isChinaWorkday(date: LocalDate): Boolean {
        return when (lunarEngine.getDayInfo(date).holidayBadge) {
            HolidayBadge.REST -> false
            HolidayBadge.WORK -> true
            HolidayBadge.NONE -> date.dayOfWeek != DayOfWeek.SATURDAY && date.dayOfWeek != DayOfWeek.SUNDAY
        }
    }

    fun isChinaHolidayOrWeekend(date: LocalDate): Boolean = !isChinaWorkday(date)

    /**
     * 大小周判定（结合中国法定节假日与调休）：
     * - 法定放假（REST）：不响；
     * - 法定调休上班（WORK）：照常响；
     * - 普通周一至周五：响；
     * - 普通周六：与 anchorEpochDay 所在周相隔偶数周（0, 2, 4...）为「大周（单休上班）」，响铃；奇数周为「小周（双休）」，不响；
     * - 普通周日：不响。
     */
    fun isBigSmallWeekWorkday(date: LocalDate, anchorEpochDay: Long): Boolean {
        val badge = lunarEngine.getDayInfo(date).holidayBadge
        if (badge == HolidayBadge.REST) return false
        if (badge == HolidayBadge.WORK) return true
        return when (date.dayOfWeek) {
            DayOfWeek.SUNDAY -> false
            DayOfWeek.SATURDAY -> {
                val anchorDate = LocalDate.ofEpochDay(anchorEpochDay)
                val anchorMonday = anchorDate.with(DayOfWeek.MONDAY)
                val targetMonday = date.with(DayOfWeek.MONDAY)
                val weeksBetween = abs(ChronoUnit.WEEKS.between(anchorMonday, targetMonday))
                weeksBetween % 2L == 0L
            }
            else -> true
        }
    }

    fun matchesDate(alarm: AlarmItem, date: LocalDate): Boolean = when (alarm.repeatMode) {
        AlarmRepeatMode.ONCE -> true
        AlarmRepeatMode.DAILY -> true
        AlarmRepeatMode.CHINA_WORKDAY -> isChinaWorkday(date)
        AlarmRepeatMode.CHINA_HOLIDAY_WEEKEND -> isChinaHolidayOrWeekend(date)
        AlarmRepeatMode.CUSTOM_WEEKDAYS -> alarm.isDaySelected(date.dayOfWeek)
        AlarmRepeatMode.BIG_SMALL_WEEK -> isBigSmallWeekWorkday(date, alarm.bigWeekAnchorEpochDay)
    }

    /**
     * 计算闹钟的「原本下一次触发日期」（忽略 skipNextDateIso，用于执行「跳过下一次」时确定要跳过的日期）。
     */
    fun computeRawNextTriggerDate(alarm: AlarmItem, now: LocalDateTime = LocalDateTime.now()): LocalDate? {
        val alarmTime = LocalTime.of(
            alarm.hour.coerceIn(0, 23),
            alarm.minute.coerceIn(0, 59),
            alarm.second.coerceIn(0, 59)
        )
        val startDate = if (now.toLocalTime().isBefore(alarmTime)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        if (alarm.repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS && alarm.weekdaysMask == 0) return null

        for (offset in 0L..370L) {
            val candidate = startDate.plusDays(offset)
            if (matchesDate(alarm, candidate)) return candidate
        }
        return null
    }

    /**
     * 计算下一次实际响铃时间、人性化倒计时文案与节假日跳过/调休说明。
     */
    fun computeNextTrigger(alarm: AlarmItem, now: LocalDateTime = LocalDateTime.now()): NextAlarmResult? {
        val alarmTime = LocalTime.of(
            alarm.hour.coerceIn(0, 23),
            alarm.minute.coerceIn(0, 59),
            alarm.second.coerceIn(0, 59)
        )
        val startDate = if (now.toLocalTime().isBefore(alarmTime)) now.toLocalDate() else now.toLocalDate().plusDays(1)
        if (alarm.repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS && alarm.weekdaysMask == 0) return null

        val skipDate = alarm.skipNextDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        var skippedHolidayName: String? = null
        var skippedByUser = false

        for (offset in 0L..370L) {
            val candidate = startDate.plusDays(offset)
            val info = lunarEngine.getDayInfo(candidate)

            if (matchesDate(alarm, candidate)) {
                if (skipDate != null && candidate == skipDate) {
                    skippedByUser = true
                    continue
                }
                val triggerDt = LocalDateTime.of(candidate, alarmTime)
                val note = buildHolidayNote(
                    alarm = alarm,
                    targetDate = candidate,
                    targetBadge = info.holidayBadge,
                    targetHolidayName = info.holidayName,
                    skippedHolidayName = skippedHolidayName,
                    skippedByUser = skippedByUser
                )
                return NextAlarmResult(
                    triggerDateTime = triggerDt,
                    countdownText = formatCountdown(now, triggerDt),
                    holidayNote = note
                )
            } else {
                // 记录因法定节假日被跳过的原因（优先记录最近的节假日名）
                if (skippedHolidayName == null &&
                    (alarm.repeatMode == AlarmRepeatMode.CHINA_WORKDAY || alarm.repeatMode == AlarmRepeatMode.BIG_SMALL_WEEK) &&
                    info.holidayBadge == HolidayBadge.REST &&
                    !info.holidayName.isNullOrBlank()
                ) {
                    skippedHolidayName = info.holidayName
                }
            }
        }
        return null
    }

    private fun buildHolidayNote(
        alarm: AlarmItem,
        targetDate: LocalDate,
        targetBadge: HolidayBadge,
        targetHolidayName: String?,
        skippedHolidayName: String?,
        skippedByUser: Boolean
    ): String? {
        if (skippedByUser) {
            return "已跳过原定响铃，顺延至 ${targetDate.monthValue}月${targetDate.dayOfMonth}日"
        }
        return when (alarm.repeatMode) {
            AlarmRepeatMode.CHINA_WORKDAY, AlarmRepeatMode.BIG_SMALL_WEEK -> when {
                targetBadge == HolidayBadge.WORK -> "调休补班日，闹钟照常响铃"
                !skippedHolidayName.isNullOrBlank() -> "${skippedHolidayName}假期自动跳过"
                else -> null
            }
            AlarmRepeatMode.CHINA_HOLIDAY_WEEKEND -> when {
                targetBadge == HolidayBadge.REST && !targetHolidayName.isNullOrBlank() -> "${targetHolidayName}假期响铃"
                else -> null
            }
            else -> null
        }
    }

    /**
     * 计算作息闹钟的下一次「起床响铃」时间。
     */
    fun computeNextWakeAlarm(
        schedule: com.chronoday.app.domain.model.SleepSchedule,
        now: LocalDateTime = LocalDateTime.now()
    ): NextAlarmResult? {
        if (!schedule.enabled || !schedule.wakeAlarmEnabled) return null
        return computeNextTrigger(schedule.toVirtualWakeAlarm(), now)
    }

    /**
     * 计算作息闹钟的下一次「就寝提醒」时间：
     * - 当就寝时间 >= 起床时间（如 23:00 睡、07:30 起），对应起床日前一晚就寝；
     * - 当就寝时间 < 起床时间（如 00:30 睡、08:00 起），对应起床日当天凌晨就寝；
     * - 若该起床日已被用户「跳过下次」，则同步跳过对应就寝提醒；
     * - 最终再减去用户设定的提前提醒分钟数（如提前 15 分钟）。
     */
    fun computeNextBedtimeReminder(
        schedule: com.chronoday.app.domain.model.SleepSchedule,
        now: LocalDateTime = LocalDateTime.now()
    ): LocalDateTime? {
        if (!schedule.enabled || schedule.bedtimeRemindMinutesBefore < 0) return null
        val virtualWake = schedule.toVirtualWakeAlarm()
        if (virtualWake.repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS && virtualWake.weekdaysMask == 0) {
            return null
        }
        val skipDate = schedule.skipNextWakeDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val bedtime = LocalTime.of(
            schedule.bedtimeHour.coerceIn(0, 23),
            schedule.bedtimeMinute.coerceIn(0, 59)
        )
        val wakeTime = LocalTime.of(
            schedule.wakeHour.coerceIn(0, 23),
            schedule.wakeMinute.coerceIn(0, 59)
        )
        val isPreviousEvening = !bedtime.isBefore(wakeTime)
        val today = now.toLocalDate()

        for (offset in 0L..370L) {
            val wakeDate = today.plusDays(offset)
            if (!matchesDate(virtualWake, wakeDate)) continue
            if (skipDate != null && wakeDate == skipDate) continue
            val bedtimeDate = if (isPreviousEvening) wakeDate.minusDays(1) else wakeDate
            val remindDt = LocalDateTime.of(bedtimeDate, bedtime)
                .minusMinutes(schedule.bedtimeRemindMinutesBefore.toLong())
            if (remindDt.isAfter(now)) {
                return remindDt
            }
        }
        return null
    }

    /**
     * 计算作息闹钟「未跳过时的下一次起床日期」（用于「跳过下次」操作）。
     */
    fun computeRawNextWakeDate(
        schedule: com.chronoday.app.domain.model.SleepSchedule,
        now: LocalDateTime = LocalDateTime.now()
    ): LocalDate? {
        return computeRawNextTriggerDate(schedule.toVirtualWakeAlarm().copy(skipNextDateIso = null), now)
    }

    /**
     * 计算作息「睡眠勿扰」下一次开始与结束时间（Pair<开始时间, 结束时间>）。
     * - FOLLOW_SCHEDULE：仅跟随作息周期（且同步跳过 skipNextWakeDateIso）；
     * - DAILY_SAME：每天均按作息的就寝/起床时间进出勿扰（含周末、节假日及跳过下次闹钟时）；
     * - REST_DAY_CUSTOM：作息匹配且未跳过时走作息时间，其余休息日（含周末、节假日及跳过下次闹钟时）走独立勿扰时段。
     */
    fun computeNextSleepDndWindow(
        schedule: com.chronoday.app.domain.model.SleepSchedule,
        now: LocalDateTime = LocalDateTime.now()
    ): Pair<LocalDateTime, LocalDateTime>? {
        if (!schedule.enabled || !schedule.sleepDndEnabled) return null
        val virtualWake = schedule.toVirtualWakeAlarm()
        if (schedule.sleepDndMode == com.chronoday.app.domain.model.SleepDndMode.FOLLOW_SCHEDULE &&
            virtualWake.repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS &&
            virtualWake.weekdaysMask == 0
        ) {
            return null
        }
        val skipDate = schedule.skipNextWakeDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val bedtime = LocalTime.of(
            schedule.bedtimeHour.coerceIn(0, 23),
            schedule.bedtimeMinute.coerceIn(0, 59)
        )
        val wakeTime = LocalTime.of(
            schedule.wakeHour.coerceIn(0, 23),
            schedule.wakeMinute.coerceIn(0, 59)
        )
        val restStart = LocalTime.of(
            schedule.restDayDndStartHour.coerceIn(0, 23),
            schedule.restDayDndStartMinute.coerceIn(0, 59)
        )
        val restEnd = LocalTime.of(
            schedule.restDayDndEndHour.coerceIn(0, 23),
            schedule.restDayDndEndMinute.coerceIn(0, 59)
        )
        val today = now.toLocalDate()

        for (offset in 0L..370L) {
            val wakeDate = today.plusDays(offset)
            val isScheduledWorkWake = matchesDate(virtualWake, wakeDate) && (skipDate == null || wakeDate != skipDate)

            val (windowStartTime, windowEndTime) = when (schedule.sleepDndMode) {
                com.chronoday.app.domain.model.SleepDndMode.FOLLOW_SCHEDULE -> {
                    if (!isScheduledWorkWake) continue
                    bedtime to wakeTime
                }
                com.chronoday.app.domain.model.SleepDndMode.DAILY_SAME -> {
                    bedtime to wakeTime
                }
                com.chronoday.app.domain.model.SleepDndMode.REST_DAY_CUSTOM -> {
                    if (isScheduledWorkWake) bedtime to wakeTime else restStart to restEnd
                }
            }

            val isPreviousEvening = !windowStartTime.isBefore(windowEndTime)
            val startDate = if (isPreviousEvening) wakeDate.minusDays(1) else wakeDate
            val startDt = LocalDateTime.of(startDate, windowStartTime)
            val endDt = LocalDateTime.of(wakeDate, windowEndTime)
            if (endDt.isAfter(now)) {
                return startDt to endDt
            }
        }
        return null
    }

    companion object {
        fun formatCountdown(now: LocalDateTime, target: LocalDateTime): String {
            val totalSeconds = Duration.between(now, target).seconds.coerceAtLeast(1L)
            if (totalSeconds < 60L) {
                return "${totalSeconds}秒后响铃"
            }
            val totalMinutes = totalSeconds / 60L
            val days = totalMinutes / (24L * 60L)
            val hours = (totalMinutes % (24L * 60L)) / 60L
            val mins = totalMinutes % 60L
            return when {
                days > 0L && hours > 0L -> "${days}天${hours}小时后响铃"
                days > 0L -> "${days}天后响铃"
                hours > 0L && mins > 0L -> "${hours}小时${mins}分钟后响铃"
                hours > 0L -> "${hours}小时后响铃"
                else -> "${mins}分钟后响铃"
            }
        }
    }
}
