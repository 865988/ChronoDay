package com.chronoday.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.BuiltInNoteTemplates
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteReminderType
import com.chronoday.app.domain.model.NoteTemplate
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class NotesUiState(
    val allNotes: List<NoteItem> = emptyList(),
    val filteredNotes: List<NoteItem> = emptyList(),
    val customTemplates: List<NoteTemplate> = emptyList(),
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val editingNote: NoteItem? = null,
    val statusMessage: String? = null
) {
    val allTemplates: List<NoteTemplate>
        get() = BuiltInNoteTemplates.all + customTemplates
}

class NotesViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                container.noteRepository.notesFlow,
                container.noteRepository.customTemplatesFlow
            ) { notes, customTemplates ->
                notes to customTemplates
            }.collect { (notes, customTemplates) ->
                _uiState.update { state ->
                    state.copy(
                        allNotes = notes,
                        customTemplates = customTemplates,
                        filteredNotes = applyFilter(notes, state.selectedCategory, state.searchQuery)
                    )
                }
            }
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { state ->
            state.copy(
                selectedCategory = category,
                filteredNotes = applyFilter(state.allNotes, category, state.searchQuery)
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredNotes = applyFilter(state.allNotes, state.selectedCategory, query)
            )
        }
    }

    fun openBlankEditor() {
        _uiState.update {
            it.copy(
                editingNote = NoteItem(
                    title = "",
                    content = "",
                    category = "随记",
                    templateId = "blank"
                )
            )
        }
    }

    fun openFromTemplate(template: NoteTemplate) {
        _uiState.update { it.copy(editingNote = template.toNewNote()) }
    }

    fun openEditNote(note: NoteItem) {
        _uiState.update { it.copy(editingNote = note) }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editingNote = null) }
    }

    fun saveNote(note: NoteItem, autoResetDaily: Boolean? = null) {
        viewModelScope.launch {
            val savedId = container.noteRepository.saveNote(note)
            if (autoResetDaily != null && savedId > 0L) {
                com.chronoday.app.worker.NoteChecklistResetStore.setAutoResetEnabled(
                    container.appContext,
                    savedId,
                    autoResetDaily && note.reminderType == NoteReminderType.DAILY
                )
            }
            WorkScheduler.schedulePeriodicNoteReminders(container.appContext)
            _uiState.update { it.copy(editingNote = null, statusMessage = "已保存记事") }
        }
    }

    fun togglePin(note: NoteItem) {
        viewModelScope.launch {
            container.noteRepository.togglePin(note)
        }
    }

    fun toggleChecklistItem(note: NoteItem, itemId: String) {
        viewModelScope.launch {
            container.noteRepository.toggleChecklistItem(note, itemId)
        }
    }

    fun resetChecklist(note: NoteItem) {
        viewModelScope.launch {
            container.noteRepository.resetChecklist(note)
            _uiState.update { it.copy(statusMessage = "已重置「${note.title}」的勾选状态") }
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            container.noteRepository.deleteNote(noteId)
            com.chronoday.app.worker.NoteChecklistResetStore.setAutoResetEnabled(container.appContext, noteId, false)
            WorkScheduler.schedulePeriodicNoteReminders(container.appContext)
            _uiState.update { it.copy(statusMessage = "已删除记事") }
        }
    }

    fun reorderNotes(visibleOrderedIds: List<Long>) {
        if (visibleOrderedIds.size <= 1) return
        val allIds = _uiState.value.allNotes.map { it.id }
        val merged = com.chronoday.app.ui.components.mergeReorderedSubset(allIds, visibleOrderedIds)
        viewModelScope.launch {
            container.noteRepository.updateOrder(merged)
        }
    }

    fun saveAsCustomTemplate(templateName: String, note: NoteItem) {
        val trimmed = templateName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val tpl = NoteTemplate(
                id = "custom_${UUID.randomUUID()}",
                name = trimmed,
                category = note.category.ifBlank { "随记" },
                iconKey = "custom",
                colorHex = note.colorHex,
                defaultTitle = note.title.ifBlank { trimmed },
                defaultContent = note.content,
                defaultChecklist = note.checklist.map { it.text }.filter { it.isNotBlank() },
                defaultReminderType = note.reminderType,
                defaultReminderTimes = note.reminderTimes.distinct().sorted(),
                isBuiltIn = false
            )
            container.noteRepository.saveCustomTemplate(tpl)
            _uiState.update { it.copy(statusMessage = "已保存为自定义模板「$trimmed」") }
        }
    }

    fun deleteCustomTemplate(templateId: String) {
        viewModelScope.launch {
            container.noteRepository.deleteCustomTemplate(templateId)
            _uiState.update { it.copy(statusMessage = "已删除自定义模板") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun applyFilter(
        notes: List<NoteItem>,
        category: String,
        query: String
    ): List<NoteItem> {
        val q = query.trim()
        return notes.filter { note ->
            val matchCat = when (category) {
                "全部" -> true
                "置顶" -> note.isPinned
                else -> note.category == category
            }
            val matchQuery = q.isBlank() ||
                note.title.contains(q, ignoreCase = true) ||
                note.content.contains(q, ignoreCase = true) ||
                note.category.contains(q, ignoreCase = true) ||
                note.checklist.any { it.text.contains(q, ignoreCase = true) }
            matchCat && matchQuery
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NotesViewModel(container) as T
                }
            }
    }
}
