package com.chronoday.app.domain.anniversary

import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryCategory
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.DisplayFormat
import com.chronoday.app.domain.model.RepeatType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnniversaryCalculatorTest {

    private val lunarEngine = LunarCalendarEngine()
    private val calculator = AnniversaryCalculator(lunarEngine)

    @Test
    fun `countup graduation days computes elapsed days and YMD format`() {
        val graduation = Anniversary(
            id = 1,
            title = "大学毕业",
            targetDateIso = "2023-06-20",
            mode = AnniversaryMode.COUNTUP,
            category = AnniversaryCategory.GRADUATION,
            displayFormat = DisplayFormat.DAYS_ONLY
        )
        val today = LocalDate.of(2026, 12, 5)
        val computed = calculator.compute(graduation, today)

        assertEquals("已经", computed.prefixLabel)
        assertEquals(1264L, computed.signedDays)
        assertEquals("1264 天", computed.primaryDisplayText)
        assertEquals("3 年 5 个月 15 天", computed.secondaryDisplayText)
        assertEquals("再过 36 天满 1300 天", computed.milestoneHint)
        assertFalse(computed.isToday)
    }

    @Test
    fun `yearly Gregorian countdown rolls over to next year after passing`() {
        val birthday = Anniversary(
            id = 2,
            title = "公历纪念日",
            targetDateIso = "2024-05-01",
            mode = AnniversaryMode.COUNTDOWN,
            repeatType = RepeatType.YEARLY
        )
        val today = LocalDate.of(2026, 12, 5)
        val computed = calculator.compute(birthday, today)

        assertEquals(LocalDate.of(2027, 5, 1), computed.effectiveDate)
        assertEquals("还有", computed.prefixLabel)
        assertEquals(147L, computed.signedDays)
    }

    @Test
    fun `yearly Lunar birthday resolves next solar date accurately`() {
        // 农历正月初一（春节）：在 2026-12-05 时，下一次为 2027-02-06
        val lunarBday = Anniversary(
            id = 3,
            title = "农历春节生日",
            targetDateIso = "2026-02-17",
            isLunar = true,
            lunarYear = 2026,
            lunarMonth = 1,
            lunarDay = 1,
            mode = AnniversaryMode.COUNTDOWN,
            repeatType = RepeatType.YEARLY
        )
        val today = LocalDate.of(2026, 12, 5)
        val computed = calculator.compute(lunarBday, today)

        assertEquals(LocalDate.of(2027, 2, 6), computed.effectiveDate)
        assertEquals(63L, computed.signedDays)
        assertTrue(computed.dateDescription.contains("农历 正月初一"))
    }

    @Test
    fun `mapAnniversariesToMonth highlights recurring dates in target month`() {
        val monthly = Anniversary(
            id = 4,
            title = "发薪日",
            targetDateIso = "2025-01-15",
            mode = AnniversaryMode.COUNTDOWN,
            repeatType = RepeatType.MONTHLY
        )
        val mapped = calculator.mapAnniversariesToMonth(listOf(monthly), 2026, 12)
        assertEquals(1, mapped[LocalDate.of(2026, 12, 15)]?.size)
    }

    @Test
    fun `shouldRemindToday triggers on exact advance reminder day and target day`() {
        val event = Anniversary(
            id = 5,
            title = "纪念日",
            targetDateIso = "2026-12-08",
            mode = AnniversaryMode.COUNTDOWN,
            reminderEnabled = true,
            reminderDaysBefore = 3
        )
        assertTrue(calculator.shouldRemindToday(event, LocalDate.of(2026, 12, 5)))
        assertFalse(calculator.shouldRemindToday(event, LocalDate.of(2026, 12, 6)))
        assertTrue(calculator.shouldRemindToday(event, LocalDate.of(2026, 12, 8)))
    }
}
