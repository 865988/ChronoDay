package com.chronoday.app.worker

import com.chronoday.app.domain.model.Anniversary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ReminderAlarmSchedulerTest {

    @Test
    fun `returns null when no anniversaries have reminders enabled`() {
        val items = listOf(
            Anniversary(id = 1L, title = "A", targetDateIso = "2026-12-25", reminderEnabled = false)
        )
        val next = ReminderAlarmScheduler.computeNextAnniversaryTrigger(
            items = items,
            defaultHour = 9,
            defaultMinute = 0,
            baseNow = LocalDateTime.of(2026, 12, 20, 8, 0)
        )
        assertNull(next)
    }

    @Test
    fun `picks earliest trigger across custom time and global fallback`() {
        val items = listOf(
            Anniversary(
                id = 1L,
                title = "全局默认",
                targetDateIso = "2026-12-25",
                reminderEnabled = true,
                reminderHour = null,
                reminderMinute = null
            ),
            Anniversary(
                id = 2L,
                title = "自定义早间",
                targetDateIso = "2026-12-25",
                reminderEnabled = true,
                reminderHour = 7,
                reminderMinute = 30
            ),
            Anniversary(
                id = 3L,
                title = "自定义晚间",
                targetDateIso = "2026-12-25",
                reminderEnabled = true,
                reminderHour = 18,
                reminderMinute = 15
            )
        )

        val now = LocalDateTime.of(2026, 12, 20, 7, 0)
        val first = ReminderAlarmScheduler.computeNextAnniversaryTrigger(
            items = items,
            defaultHour = 9,
            defaultMinute = 0,
            baseNow = now
        )
        assertEquals(LocalDateTime.of(2026, 12, 20, 7, 30), first)

        // 07:30 已触发后，应选中 09:00（全局默认）
        val second = ReminderAlarmScheduler.computeNextAnniversaryTrigger(
            items = items,
            defaultHour = 9,
            defaultMinute = 0,
            baseNow = LocalDateTime.of(2026, 12, 20, 7, 31),
            isItemFiredToday = { it == 2L }
        )
        assertEquals(LocalDateTime.of(2026, 12, 20, 9, 0), second)

        // 07:30 与 09:00 都触发后，应选中当天 18:15
        val third = ReminderAlarmScheduler.computeNextAnniversaryTrigger(
            items = items,
            defaultHour = 9,
            defaultMinute = 0,
            baseNow = LocalDateTime.of(2026, 12, 20, 9, 1),
            isItemFiredToday = { it == 2L || it == 1L }
        )
        assertEquals(LocalDateTime.of(2026, 12, 20, 18, 15), third)

        // 当天全部触发后，应选中次日最早的 07:30
        val nextDay = ReminderAlarmScheduler.computeNextAnniversaryTrigger(
            items = items,
            defaultHour = 9,
            defaultMinute = 0,
            baseNow = LocalDateTime.of(2026, 12, 20, 18, 16),
            isItemFiredToday = { true }
        )
        assertEquals(LocalDateTime.of(2026, 12, 21, 7, 30), nextDay)
    }
}
