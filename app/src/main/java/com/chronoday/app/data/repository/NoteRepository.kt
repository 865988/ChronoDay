package com.chronoday.app.data.repository

import com.chronoday.app.data.local.dao.NoteDao
import com.chronoday.app.data.local.dao.NoteTemplateDao
import com.chronoday.app.data.local.entity.toEntity
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteTemplate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NoteRepository(
    private val noteDao: NoteDao,
    private val templateDao: NoteTemplateDao
) {
    val notesFlow: Flow<List<NoteItem>> = noteDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val customTemplatesFlow: Flow<List<NoteTemplate>> = templateDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAllNotesOnce(): List<NoteItem> = noteDao.getAllOnce().map { it.toDomain() }

    suspend fun getAllCustomTemplatesOnce(): List<NoteTemplate> = templateDao.getAllOnce().map { it.toDomain() }

    suspend fun saveNote(note: NoteItem): Long {
        val now = System.currentTimeMillis()
        val updated = note.copy(updatedAtEpochMs = now)
        return if (note.id == 0L) {
            val nextOrder = (noteDao.getMinSortOrder() ?: 0) - 1
            noteDao.insert(updated.copy(sortOrder = nextOrder, createdAtEpochMs = now).toEntity())
        } else {
            noteDao.update(updated.toEntity())
            note.id
        }
    }

    suspend fun updateOrder(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            noteDao.updateSortOrder(id, index)
        }
    }

    suspend fun togglePin(note: NoteItem) {
        noteDao.update(
            note.copy(
                isPinned = !note.isPinned,
                updatedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun toggleChecklistItem(note: NoteItem, itemId: String) {
        val updatedList = note.checklist.map { item ->
            if (item.id == itemId) item.copy(isChecked = !item.isChecked) else item
        }
        noteDao.update(
            note.copy(
                checklist = updatedList,
                updatedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun resetChecklist(note: NoteItem) {
        val updatedList = note.checklist.map { it.copy(isChecked = false) }
        noteDao.update(
            note.copy(
                checklist = updatedList,
                updatedAtEpochMs = System.currentTimeMillis()
            ).toEntity()
        )
    }

    suspend fun deleteNote(id: Long) {
        noteDao.deleteById(id)
    }

    suspend fun saveCustomTemplate(template: NoteTemplate) {
        templateDao.upsert(template.copy(isBuiltIn = false).toEntity())
    }

    suspend fun deleteCustomTemplate(id: String) {
        templateDao.deleteById(id)
    }

    suspend fun restoreNotes(notes: List<NoteItem>, mode: RestoreMode) {
        if (mode == RestoreMode.OVERWRITE) {
            noteDao.deleteAll()
        }
        notes.forEach { note ->
            val entity = if (mode == RestoreMode.MERGE) note.copy(id = 0L).toEntity() else note.toEntity()
            noteDao.insert(entity)
        }
    }

    suspend fun restoreCustomTemplates(templates: List<NoteTemplate>, mode: RestoreMode) {
        if (mode == RestoreMode.OVERWRITE) {
            templateDao.deleteAll()
        }
        templates.filter { !it.isBuiltIn }.forEach { tpl ->
            templateDao.upsert(tpl.toEntity())
        }
    }
}
