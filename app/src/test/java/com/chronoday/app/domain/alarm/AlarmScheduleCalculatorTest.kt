package com.chronoday.app.domain.alarm

import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class AlarmScheduleCalculatorTest {

    // 模拟 2026 年国庆假期（10/1~10/7 放假）与 9/20、10/10 周末调休补班
    private val sampleHolidayJson = """
        {
          "schemaVersion": 1,
          "entries": [
            {"date": "2026-09-20", "name": "国庆节", "isOffDay": false},
            {"date": "2026-10-01", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-02", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-03", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-04", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-05", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-06", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-07", "name": "国庆节", "isOffDay": true},
            {"date": "2026-10-10", "name": "国庆节", "isOffDay": false}
          ]
        }
    """.trimIndent()

    private val engine = LunarCalendarEngine.fromHolidayJson(sampleHolidayJson)
    private val calculator = AlarmScheduleCalculator(engine)

    @Test
    fun chinaWorkday_skipsNationalDayHolidayAndTriggersOnFirstWorkdayAfter() {
        val alarm = AlarmItem(
            id = 1,
            hour = 7,
            minute = 30,
            repeatMode = AlarmRepeatMode.CHINA_WORKDAY
        )
        // 2026-09-30 08:00（今天已过点，明天 10/1 开始国庆放假 7 天，首个工作日为 10/8 周四）
        val now = LocalDateTime.of(2026, 9, 30, 8, 0)
        val next = calculator.computeNextTrigger(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDateTime.of(2026, 10, 8, 7, 30), next!!.triggerDateTime)
        assertTrue(next.holidayNote?.contains("国庆节") == true)
    }

    @Test
    fun chinaWorkday_triggersOnMakeupWeekendWorkday() {
        val alarm = AlarmItem(
            id = 2,
            hour = 7,
            minute = 30,
            repeatMode = AlarmRepeatMode.CHINA_WORKDAY
        )
        // 2026-10-09 20:00（周五晚），明天 10/10 周六为国庆调休补班
        val now = LocalDateTime.of(2026, 10, 9, 20, 0)
        val next = calculator.computeNextTrigger(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDateTime.of(2026, 10, 10, 7, 30), next!!.triggerDateTime)
        assertTrue(next.holidayNote?.contains("调休") == true)
    }

    @Test
    fun chinaHolidayWeekend_skipsMakeupSaturdayAndTriggersOnSunday() {
        val alarm = AlarmItem(
            id = 3,
            hour = 9,
            minute = 0,
            repeatMode = AlarmRepeatMode.CHINA_HOLIDAY_WEEKEND
        )
        // 2026-10-09 20:00（周五晚），10/10 周六调休上班应跳过，10/11 周日休息日响铃
        val now = LocalDateTime.of(2026, 10, 9, 20, 0)
        val next = calculator.computeNextTrigger(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDateTime.of(2026, 10, 11, 9, 0), next!!.triggerDateTime)
    }

    @Test
    fun bigSmallWeek_triggersOnBigSaturdayAndSkipsSmallSaturday() {
        // 2026-08-03 为周一（设定为大周基准）-> 2026-08-08 周六为大周响铃；2026-08-15 周六为小周跳过
        val anchor = LocalDate.of(2026, 8, 3).toEpochDay()
        val alarm = AlarmItem(
            id = 4,
            hour = 8,
            minute = 0,
            repeatMode = AlarmRepeatMode.BIG_SMALL_WEEK,
            bigWeekAnchorEpochDay = anchor
        )
        val fridayBigWeek = LocalDateTime.of(2026, 8, 7, 20, 0)
        val nextBig = calculator.computeNextTrigger(alarm, fridayBigWeek)
        assertEquals(LocalDateTime.of(2026, 8, 8, 8, 0), nextBig!!.triggerDateTime)

        val fridaySmallWeek = LocalDateTime.of(2026, 8, 14, 20, 0)
        val nextSmall = calculator.computeNextTrigger(alarm, fridaySmallWeek)
        // 小周六(8/15)与周日(8/16)都跳过，顺延至周一(8/17)
        assertEquals(LocalDateTime.of(2026, 8, 17, 8, 0), nextSmall!!.triggerDateTime)
    }

    @Test
    fun skipNextDate_postponesToFollowingMatchingDay() {
        val alarm = AlarmItem(
            id = 5,
            hour = 7,
            minute = 0,
            repeatMode = AlarmRepeatMode.DAILY,
            skipNextDateIso = "2026-08-10"
        )
        val now = LocalDateTime.of(2026, 8, 9, 22, 0)
        val next = calculator.computeNextTrigger(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDateTime.of(2026, 8, 11, 7, 0), next!!.triggerDateTime)
        assertTrue(next.holidayNote?.contains("已跳过") == true)
    }

    @Test
    fun secondLevelAlarm_triggersOnExactSecondWithSecondsCountdown() {
        val alarm = AlarmItem(
            id = 6,
            hour = 7,
            minute = 30,
            second = 45,
            repeatMode = AlarmRepeatMode.ONCE
        )
        val now = LocalDateTime.of(2026, 8, 9, 7, 30, 15)
        val next = calculator.computeNextTrigger(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDateTime.of(2026, 8, 9, 7, 30, 45), next!!.triggerDateTime)
        assertEquals("30秒后响铃", next.countdownText)
        assertEquals("07:30:45", alarm.formattedTime())
    }
}
