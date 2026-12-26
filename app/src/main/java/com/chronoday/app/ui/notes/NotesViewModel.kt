package com.chronoday.app.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotesUiState(
    val allNotes: List<NoteItem> = emptyList(),
    val filteredNotes: List<NoteItem> = emptyList(),
    val searchQuery: String = "",
    val editingNote: NoteItem? = null
)

class NotesViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            container.noteRepository.notesFlow.collect { notes ->
                _uiState.update { state ->
                    state.copy(
                        allNotes = notes,
                        filteredNotes = applyFilter(notes, state.searchQuery)
                    )
                }
            }
        }
    }

    fun checkDailyChecklistReset() {
        viewModelScope.launch {
            com.chronoday.app.worker.ReminderAlarmReceiver.resetDailyChecklistsIfNeeded(
                container.appContext,
                container
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredNotes = applyFilter(state.allNotes, query)
            )
        }
    }

    fun openBlankEditor() {
        _uiState.update {
            it.copy(
                editingNote = NoteItem(
                    content = ""
                )
            )
        }
    }

    fun openEditNote(note: NoteItem) {
        _uiState.update { it.copy(editingNote = note) }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editingNote = null) }
    }

    fun saveNote(note: NoteItem, autoResetPeriodic: Boolean? = null) {
        viewModelScope.launch {
            val savedId = container.noteRepository.saveNote(note)
            if (autoResetPeriodic != null && savedId > 0L) {
                com.chronoday.app.worker.NoteChecklistResetStore.setAutoResetEnabled(
                    container.appContext,
                    savedId,
                    autoResetPeriodic && note.isPeriodic()
                )
            }
            WorkScheduler.schedulePeriodicNoteReminders(container.appContext)
            _uiState.update { it.copy(editingNote = null) }
        }
    }

    fun togglePin(note: NoteItem) {
        viewModelScope.launch {
            container.noteRepository.togglePin(note)
        }
    }

    fun toggleChecklistItem(note: NoteItem, itemId: String) {
        viewModelScope.launch {
            val wasChecked = note.checklist.firstOrNull { it.id == itemId }?.isChecked == true
            container.noteRepository.toggleChecklistItem(note, itemId)
            if (!wasChecked) {
                com.chronoday.app.worker.NotificationHelper.cancelTodoNotification(
                    container.appContext,
                    note.id,
                    itemId
                )
                com.chronoday.app.worker.ReminderAlarmScheduler.cancelSnoozedTodoNotification(
                    container.appContext,
                    note.id,
                    itemId
                )
            }
        }
    }

    fun resetChecklist(note: NoteItem) {
        viewModelScope.launch {
            container.noteRepository.resetChecklist(note)
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            val target = _uiState.value.allNotes.firstOrNull { it.id == noteId }
            target?.checklist?.forEach { item ->
                com.chronoday.app.worker.NotificationHelper.cancelTodoNotification(
                    container.appContext,
                    noteId,
                    item.id
                )
                com.chronoday.app.worker.ReminderAlarmScheduler.cancelSnoozedTodoNotification(
                    container.appContext,
                    noteId,
                    item.id
                )
            }
            container.noteRepository.deleteNote(noteId)
            com.chronoday.app.worker.NoteChecklistResetStore.setAutoResetEnabled(container.appContext, noteId, false)
            WorkScheduler.schedulePeriodicNoteReminders(container.appContext)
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

    private fun applyFilter(
        notes: List<NoteItem>,
        query: String
    ): List<NoteItem> {
        val q = query.trim()
        if (q.isBlank()) return notes
        return notes.filter { note ->
            note.content.contains(q, ignoreCase = true) ||
                note.checklist.any { it.text.contains(q, ignoreCase = true) }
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
