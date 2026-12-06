package com.chronoday.app.ui.anniversary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryCategory
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.DisplayFormat
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class AnniversaryFilter(val label: String) {
    ALL("全部"),
    COUNTDOWN("倒数日"),
    COUNTUP("正数日"),
    GRADUATION("毕业"),
    LOVE("恋爱婚姻"),
    BIRTHDAY("生日"),
    WORK("工作学习"),
    LIFE("生活")
}

data class AnniversaryUiState(
    val selectedFilter: AnniversaryFilter = AnniversaryFilter.ALL,
    val allItems: List<AnniversaryComputed> = emptyList(),
    val filteredItems: List<AnniversaryComputed> = emptyList(),
    val editingAnniversary: Anniversary? = null,
    val isEditorOpen: Boolean = false
)

class AnniversaryViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnniversaryUiState())
    val uiState: StateFlow<AnniversaryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            container.anniversaryRepository.anniversariesFlow.collect { items ->
                val today = LocalDate.now()
                val computed = items.map { container.anniversaryCalculator.compute(it, today) }
                _uiState.update { state ->
                    state.copy(
                        allItems = computed,
                        filteredItems = applyFilter(computed, state.selectedFilter)
                    )
                }
            }
        }
    }

    fun selectFilter(filter: AnniversaryFilter) {
        _uiState.update { state ->
            state.copy(
                selectedFilter = filter,
                filteredItems = applyFilter(state.allItems, filter)
            )
        }
    }

    fun openNewEditor(prefillDate: LocalDate? = null) {
        val dateStr = (prefillDate ?: LocalDate.now()).toString()
        val draft = Anniversary(
            title = "",
            targetDateIso = dateStr,
            mode = if (prefillDate != null && prefillDate.isBefore(LocalDate.now())) {
                AnniversaryMode.COUNTUP
            } else {
                AnniversaryMode.COUNTDOWN
            }
        )
        _uiState.update { it.copy(editingAnniversary = draft, isEditorOpen = true) }
    }

    fun openEditEditor(anniversary: Anniversary) {
        _uiState.update { it.copy(editingAnniversary = anniversary, isEditorOpen = true) }
    }

    fun closeEditor() {
        _uiState.update { it.copy(isEditorOpen = false, editingAnniversary = null) }
    }

    fun saveAnniversary(anniversary: Anniversary) {
        viewModelScope.launch {
            val normalized = if (anniversary.isLunar &&
                anniversary.lunarYear != null &&
                anniversary.lunarMonth != null &&
                anniversary.lunarDay != null
            ) {
                val solar = container.lunarCalendarEngine.lunarToSolar(
                    anniversary.lunarYear,
                    anniversary.lunarMonth,
                    anniversary.lunarDay,
                    anniversary.isLeapMonth
                )
                anniversary.copy(targetDateIso = solar.toString())
            } else {
                anniversary
            }
            container.anniversaryRepository.upsert(normalized)
            _uiState.update { it.copy(isEditorOpen = false, editingAnniversary = null) }
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun togglePinned(anniversary: Anniversary) {
        viewModelScope.launch {
            container.anniversaryRepository.togglePinned(anniversary)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun toggleShowOnHome(anniversary: Anniversary) {
        viewModelScope.launch {
            container.anniversaryRepository.toggleShowOnHome(anniversary)
        }
    }

    fun toggleDisplayFormat(anniversary: Anniversary) {
        viewModelScope.launch {
            val next = if (anniversary.displayFormat == DisplayFormat.DAYS_ONLY) {
                DisplayFormat.YMD
            } else {
                DisplayFormat.DAYS_ONLY
            }
            container.anniversaryRepository.upsert(anniversary.copy(displayFormat = next))
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun deleteAnniversary(id: Long) {
        viewModelScope.launch {
            container.anniversaryRepository.deleteById(id)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    private fun applyFilter(
        items: List<AnniversaryComputed>,
        filter: AnniversaryFilter
    ): List<AnniversaryComputed> {
        return when (filter) {
            AnniversaryFilter.ALL -> items
            AnniversaryFilter.COUNTDOWN -> items.filter { it.anniversary.mode == AnniversaryMode.COUNTDOWN }
            AnniversaryFilter.COUNTUP -> items.filter { it.anniversary.mode == AnniversaryMode.COUNTUP }
            AnniversaryFilter.GRADUATION -> items.filter { it.anniversary.category == AnniversaryCategory.GRADUATION }
            AnniversaryFilter.LOVE -> items.filter { it.anniversary.category == AnniversaryCategory.LOVE }
            AnniversaryFilter.BIRTHDAY -> items.filter { it.anniversary.category == AnniversaryCategory.BIRTHDAY }
            AnniversaryFilter.WORK -> items.filter { it.anniversary.category == AnniversaryCategory.WORK }
            AnniversaryFilter.LIFE -> items.filter { it.anniversary.category == AnniversaryCategory.LIFE }
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AnniversaryViewModel(container) as T
                }
            }
    }
}
