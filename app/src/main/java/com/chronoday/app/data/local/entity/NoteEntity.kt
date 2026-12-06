package com.chronoday.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.chronoday.app.domain.model.NoteChecklistItem
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteReminderType
import com.chronoday.app.domain.model.NoteTemplate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val noteJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val content: String = "",
    val checklistJson: String = "[]",
    val category: String = "随记",
    val templateId: String = "blank",
    val colorHex: Long = 0xFF6B8BA4,
    val isPinned: Boolean = false,
    val reminderType: String = NoteReminderType.NONE.name,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val reminderDateEpochDay: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun toDomain(): NoteItem = NoteItem(
        id = id,
        title = title,
        content = content,
        checklist = runCatching {
            noteJson.decodeFromString<List<NoteChecklistItem>>(checklistJson)
        }.getOrDefault(emptyList()),
        category = category,
        templateId = templateId,
        colorHex = colorHex,
        isPinned = isPinned,
        reminderType = runCatching { NoteReminderType.valueOf(reminderType) }.getOrDefault(NoteReminderType.NONE),
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        reminderDateEpochDay = reminderDateEpochDay,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )
}

fun NoteItem.toEntity(): NoteEntity = NoteEntity(
    id = id,
    title = title,
    content = content,
    checklistJson = noteJson.encodeToString(checklist),
    category = category,
    templateId = templateId,
    colorHex = colorHex,
    isPinned = isPinned,
    reminderType = reminderType.name,
    reminderHour = reminderHour.coerceIn(0, 23),
    reminderMinute = reminderMinute.coerceIn(0, 59),
    reminderDateEpochDay = reminderDateEpochDay,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

@Entity(tableName = "note_templates")
data class CustomTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val iconKey: String,
    val colorHex: Long,
    val defaultTitle: String,
    val defaultContent: String,
    val defaultChecklistJson: String = "[]",
    val defaultReminderType: String = NoteReminderType.NONE.name,
    val defaultReminderHour: Int = 9,
    val defaultReminderMinute: Int = 0
) {
    fun toDomain(): NoteTemplate = NoteTemplate(
        id = id,
        name = name,
        category = category,
        iconKey = iconKey,
        colorHex = colorHex,
        defaultTitle = defaultTitle,
        defaultContent = defaultContent,
        defaultChecklist = runCatching {
            noteJson.decodeFromString<List<String>>(defaultChecklistJson)
        }.getOrDefault(emptyList()),
        defaultReminderType = runCatching {
            NoteReminderType.valueOf(defaultReminderType)
        }.getOrDefault(NoteReminderType.NONE),
        defaultReminderHour = defaultReminderHour,
        defaultReminderMinute = defaultReminderMinute,
        isBuiltIn = false
    )
}

fun NoteTemplate.toEntity(): CustomTemplateEntity = CustomTemplateEntity(
    id = id,
    name = name,
    category = category,
    iconKey = iconKey,
    colorHex = colorHex,
    defaultTitle = defaultTitle,
    defaultContent = defaultContent,
    defaultChecklistJson = noteJson.encodeToString(defaultChecklist),
    defaultReminderType = defaultReminderType.name,
    defaultReminderHour = defaultReminderHour.coerceIn(0, 23),
    defaultReminderMinute = defaultReminderMinute.coerceIn(0, 59)
)
