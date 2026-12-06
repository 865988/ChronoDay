package com.chronoday.app.domain.model

import com.chronoday.app.domain.backup.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteModelsBackupTest {

    @Test
    fun `built-in templates include all 6 presets and medicine defaults to 3 daily times`() {
        val ids = BuiltInNoteTemplates.all.map { it.id }
        assertEquals(listOf("medicine", "travel", "shopping", "daily_todo", "bills", "health"), ids)
        val medNote = BuiltInNoteTemplates.all.first { it.id == "medicine" }.toNewNote()
        assertEquals("用药", medNote.category)
        assertEquals(NoteReminderType.DAILY, medNote.reminderType)
        assertEquals(
            listOf("08:30", "13:00", "18:30"),
            medNote.reminderTimes.map { it.formatted() }
        )
        assertTrue(medNote.checklist.size >= 3)
    }

    @Test
    fun `backup manager round-trips notes with multiple reminder times, custom templates, and tab config`() {
        val manager = BackupManager()
        val note = BuiltInNoteTemplates.all.first { it.id == "medicine" }.toNewNote().copy(
            reminderTimes = listOf(NoteReminderTime(7, 45), NoteReminderTime(12, 15), NoteReminderTime(18, 30), NoteReminderTime(22, 0))
        )
        val customTpl = NoteTemplate(
            id = "custom_trip",
            name = "出差清单",
            category = "旅游",
            iconKey = "custom",
            colorHex = 0xFF6B8BA4,
            defaultTitle = "出差准备",
            defaultContent = "电脑与工牌",
            defaultChecklist = listOf("笔记本电脑", "充电器"),
            defaultReminderType = NoteReminderType.DAILY,
            defaultReminderTimes = listOf(NoteReminderTime(8, 15), NoteReminderTime(19, 45)),
            isBuiltIn = false
        )
        val prefs = UserPreferences(
            optionalTabOrder = listOf("notes", "calendar", "anniversary"),
            hiddenTabs = listOf("anniversary")
        )
        val json = manager.exportToJson(
            anniversaries = emptyList(),
            cities = emptyList(),
            preferences = prefs,
            notes = listOf(note),
            customNoteTemplates = listOf(customTpl)
        )
        val parsed = manager.parseBackupJson(json).getOrThrow()
        assertEquals(1, parsed.notes.size)
        assertEquals(4, parsed.notes.first().reminderTimes.size)
        assertEquals("07:45", parsed.notes.first().reminderTimes.first().formatted())
        assertEquals(1, parsed.customNoteTemplates.size)
        assertEquals(2, parsed.customNoteTemplates.first().defaultReminderTimes.size)
        assertEquals(listOf("notes", "calendar", "anniversary"), parsed.preferences?.optionalTabOrder)
        assertEquals(listOf("anniversary"), parsed.preferences?.hiddenTabs)
    }
}
