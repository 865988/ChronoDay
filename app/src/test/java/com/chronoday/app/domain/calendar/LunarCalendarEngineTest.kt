package com.chronoday.app.domain.calendar

import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.HolidayOverrideEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LunarCalendarEngineTest {

    private val engine = LunarCalendarEngine(
        holidayOverrides = listOf(
            HolidayOverrideEntry("2026-01-01", "元旦", true),
            HolidayOverrideEntry("2026-01-04", "元旦", false),
            HolidayOverrideEntry("2026-02-17", "春节", true)
        )
    )

    @Test
    fun `getMonthGrid returns 42 days starting on Monday`() {
        val grid = engine.getMonthGrid(2026, 5, LocalDate.of(2026, 5, 1))
        assertEquals(42, grid.days.size)
        assertEquals(java.time.DayOfWeek.MONDAY, grid.days.first().date.dayOfWeek)
        assertTrue(grid.days.any { it.date == LocalDate.of(2026, 5, 1) && it.isToday && it.isCurrentMonth })
    }

    @Test
    fun `holiday overlay applies REST and WORK badges accurately`() {
        val restDay = engine.getDayInfo(LocalDate.of(2026, 1, 1))
        assertEquals(HolidayBadge.REST, restDay.holidayBadge)
        assertEquals("元旦", restDay.holidayName)

        val workDay = engine.getDayInfo(LocalDate.of(2026, 1, 4))
        assertEquals(HolidayBadge.WORK, workDay.holidayBadge)
        assertEquals("元旦", workDay.holidayName)
    }

    @Test
    fun `lunarToSolar and solarToLunarParts round-trip accurately`() {
        // 2026-02-17 是丙午年正月初一（春节）
        val springFestival = engine.lunarToSolar(2026, 1, 1, false)
        assertEquals(LocalDate.of(2026, 2, 17), springFestival)

        val lunarParts = engine.solarToLunarParts(springFestival)
        assertEquals(2026, lunarParts.year)
        assertEquals(1, lunarParts.month)
        assertEquals(1, lunarParts.day)
        assertEquals(false, lunarParts.isLeapMonth)
    }

    @Test
    fun `solar terms are detected on solstice`() {
        // 2026-12-22 为冬至
        val info = engine.getDayInfo(LocalDate.of(2026, 12, 22))
        assertNotNull(info.solarTerm)
        assertEquals("冬至", info.solarTerm)
    }
}
