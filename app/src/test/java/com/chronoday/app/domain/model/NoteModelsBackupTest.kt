package com.chronoday.app.domain.model

import com.chronoday.app.domain.backup.BackupManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteModelsBackupTest {

    @Test
    fun `built-in templates include all 6 presets with checklists`() {
        val ids = BuiltInNoteTemplates.all.map { it.id }
        assertEquals(listOf("medicine", "travel", "shopping", "daily_todo", "bills", "health"), ids)
        val medNote = BuiltInNoteTemplates.all.first { it.id == "medicine" }.toNewNote()
        assertEquals("用药", medNote.category)
        assertEquals(NoteReminderType.DAILY, medNote.reminderType)
        assertTrue(medNote.checklist.size >= 3)
    }

    @Test
    fun `backup manager round-trips notes, custom templates, and bottom tab config`() {
        val manager = BackupManager()
        val note = BuiltInNoteTemplates.all.first { it.id == "travel" }.toNewNote()
        val customTpl = NoteTemplate(
            id = "custom_trip",
            name = "出差清单",
            category = "旅游",
            iconKey = "custom",
            colorHex = 0xFF6B8BA4,
            defaultTitle = "出差准备",
            defaultContent = "电脑与工牌",
            defaultChecklist = listOf("笔记本电脑", "充电器"),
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
        assertEquals(note.title, parsed.notes.first().title)
        assertEquals(1, parsed.customNoteTemplates.size)
        assertEquals("出差清单", parsed.customNoteTemplates.first().name)
        assertEquals(listOf("notes", "calendar", "anniversary"), parsed.preferences?.optionalTabOrder)
        assertEquals(listOf("anniversary"), parsed.preferences?.hiddenTabs)
    }
}
