package com.chronoday.app.domain.alarm

import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.SleepSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class SleepScheduleCalculatorTest {

    private val engine = LunarCalendarEngine.fromHolidayJson("""{"schemaVersion":1,"entries":[]}""")
    private val calculator = AlarmScheduleCalculator(engine)

    @Test
    fun `overnight bedtime reminds evening before workday and skips friday night`() {
        val schedule = SleepSchedule(
            enabled = true,
            wakeAlarmEnabled = true,
            bedtimeHour = 23,
            bedtimeMinute = 0,
            wakeHour = 7,
            wakeMinute = 30,
            bedtimeRemindMinutesBefore = 15,
            repeatMode = AlarmRepeatMode.CHINA_WORKDAY
        )

        // 2026-12-13 是周日，周一 12-14 上班 -> 周日 22:45 触发就寝提醒
        val sundayEvening = LocalDateTime.of(2026, 12, 13, 20, 0)
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 22, 45),
            calculator.computeNextBedtimeReminder(schedule, sundayEvening)
        )

        // 2026-12-18 是周五，周六周日休息 -> 跳过周五/周六晚，顺延至周日 12-20 22:45
        val fridayMorning = LocalDateTime.of(2026, 12, 18, 9, 0)
        assertEquals(
            LocalDateTime.of(2026, 12, 20, 22, 45),
            calculator.computeNextBedtimeReminder(schedule, fridayMorning)
        )
    }

    @Test
    fun `after-midnight bedtime reminds on same morning`() {
        val schedule = SleepSchedule(
            enabled = true,
            bedtimeHour = 0,
            bedtimeMinute = 30,
            wakeHour = 8,
            wakeMinute = 0,
            bedtimeRemindMinutesBefore = 15,
            repeatMode = AlarmRepeatMode.DAILY
        )

        val now = LocalDateTime.of(2026, 12, 14, 0, 5)
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 0, 15),
            calculator.computeNextBedtimeReminder(schedule, now)
        )
    }

    @Test
    fun `bedtime reminder disabled returns null and duration text formats cleanly`() {
        val schedule = SleepSchedule(
            enabled = true,
            bedtimeHour = 23,
            bedtimeMinute = 0,
            wakeHour = 7,
            wakeMinute = 30,
            bedtimeRemindMinutesBefore = SleepSchedule.REMIND_OFF
        )
        assertNull(calculator.computeNextBedtimeReminder(schedule, LocalDateTime.of(2026, 12, 13, 20, 0)))
        assertEquals("8小时30分钟", schedule.sleepDurationText())
    }

    @Test
    fun `skipNextWakeDateIso skips both paired bedtime and sleep DND window`() {
        val schedule = SleepSchedule(
            enabled = true,
            wakeAlarmEnabled = true,
            bedtimeHour = 23,
            bedtimeMinute = 0,
            wakeHour = 7,
            wakeMinute = 30,
            bedtimeRemindMinutesBefore = 15,
            repeatMode = AlarmRepeatMode.CHINA_WORKDAY,
            sleepDndEnabled = true,
            skipNextWakeDateIso = "2026-12-14" // 跳过周一
        )

        val sundayEvening = LocalDateTime.of(2026, 12, 13, 20, 0)
        // 周一被跳过 -> 周日晚不提醒，顺延至周一晚 22:45
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 22, 45),
            calculator.computeNextBedtimeReminder(schedule, sundayEvening)
        )
        // 睡眠勿扰同步顺延至周一 23:00 ~ 周二 07:30
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 23, 0) to LocalDateTime.of(2026, 12, 15, 7, 30),
            calculator.computeNextSleepDndWindow(schedule, sundayEvening)
        )
    }
}
