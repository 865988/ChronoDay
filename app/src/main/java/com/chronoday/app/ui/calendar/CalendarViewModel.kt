package com.chronoday.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.MonthGrid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class CalendarUiState(
    val displayYear: Int = LocalDate.now().year,
    val displayMonth: Int = LocalDate.now().monthValue,
    val monthGrid: MonthGrid? = null,
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedDayInfo: CalendarDayInfo? = null,
    val daysFromToday: Long = 0L,
    val monthAnniversaries: Map<LocalDate, List<Anniversary>> = emptyMap(),
    val selectedDayAnniversaries: List<Anniversary> = emptyList()
)

class CalendarViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    private var allAnniversaries: List<Anniversary> = emptyList()
    private var lastLoadedDate: LocalDate = LocalDate.now()

    init {
        val today = LocalDate.now()
        lastLoadedDate = today
        rebuildMonth(today.year, today.monthValue, today)
        viewModelScope.launch {
            container.anniversaryRepository.anniversariesFlow.collect { list ->
                allAnniversaries = list
                val current = _uiState.value
                rebuildMonth(current.displayYear, current.displayMonth, current.selectedDate)
            }
        }
    }

    fun refreshIfDateChanged() {
        val today = LocalDate.now()
        if (today != lastLoadedDate) {
            lastLoadedDate = today
            rebuildMonth(today.year, today.monthValue, today)
        }
    }

    fun previousMonth() {
        val ym = YearMonth.of(_uiState.value.displayYear, _uiState.value.displayMonth).minusMonths(1)
        rebuildMonth(ym.year, ym.monthValue, ym.atDay(1))
    }

    fun nextMonth() {
        val ym = YearMonth.of(_uiState.value.displayYear, _uiState.value.displayMonth).plusMonths(1)
        rebuildMonth(ym.year, ym.monthValue, ym.atDay(1))
    }

    fun jumpToYearMonth(year: Int, month: Int) {
        val ym = YearMonth.of(year.coerceIn(1901, 2099), month.coerceIn(1, 12))
        rebuildMonth(ym.year, ym.monthValue, ym.atDay(1))
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        rebuildMonth(today.year, today.monthValue, today)
    }

    fun selectDate(date: LocalDate) {
        val current = _uiState.value
        if (date.year != current.displayYear || date.monthValue != current.displayMonth) {
            rebuildMonth(date.year, date.monthValue, date)
        } else {
            val today = LocalDate.now()
            val dayInfo = container.lunarCalendarEngine.getDayInfo(date, true, today)
            _uiState.update {
                it.copy(
                    selectedDate = date,
                    selectedDayInfo = dayInfo,
                    daysFromToday = ChronoUnit.DAYS.between(today, date),
                    selectedDayAnniversaries = it.monthAnniversaries[date].orEmpty()
                )
            }
        }
    }

    private fun rebuildMonth(year: Int, month: Int, selectedDate: LocalDate) {
        val today = LocalDate.now()
        val grid = container.lunarCalendarEngine.getMonthGrid(year, month, today)
        val mapped = container.anniversaryCalculator.mapAnniversariesToMonth(allAnniversaries, year, month)
        val selectedInfo = container.lunarCalendarEngine.getDayInfo(
            date = selectedDate,
            isCurrentMonth = selectedDate.year == year && selectedDate.monthValue == month,
            today = today
        )
        _uiState.update {
            it.copy(
                displayYear = year,
                displayMonth = month,
                monthGrid = grid,
                selectedDate = selectedDate,
                selectedDayInfo = selectedInfo,
                daysFromToday = ChronoUnit.DAYS.between(today, selectedDate),
                monthAnniversaries = mapped,
                selectedDayAnniversaries = mapped[selectedDate].orEmpty()
            )
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CalendarViewModel(container) as T
                }
            }
    }
}
