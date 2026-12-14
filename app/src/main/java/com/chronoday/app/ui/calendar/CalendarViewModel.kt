package com.chronoday.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.MonthGrid
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteReminderType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class HolidaySpan(
    val name: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val restDays: Int,
    val workAdjustDates: List<LocalDate> = emptyList()
)

data class NextHolidaySummary(
    val span: HolidaySpan,
    val daysUntil: Long,
    val isOngoing: Boolean
)

data class CalendarUiState(
    val displayYear: Int = LocalDate.now().year,
    val displayMonth: Int = LocalDate.now().monthValue,
    val monthGrid: MonthGrid? = null,
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedDayInfo: CalendarDayInfo? = null,
    val daysFromToday: Long = 0L,
    val monthAnniversaries: Map<LocalDate, List<Anniversary>> = emptyMap(),
    val selectedDayAnniversaries: List<Anniversary> = emptyList(),
    val allAnniversaries: List<Anniversary> = emptyList(),
    val onceNotesByDate: Map<LocalDate, List<NoteItem>> = emptyMap(),
    val selectedDayNotes: List<NoteItem> = emptyList(),
    val nextHoliday: NextHolidaySummary? = null,
    val yearHolidays: List<HolidaySpan> = emptyList()
)

class CalendarViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    private var allAnniversaries: List<Anniversary> = emptyList()
    private var onceNotesByDate: Map<LocalDate, List<NoteItem>> = emptyMap()
    private var lastLoadedDate: LocalDate = LocalDate.now()
    private val yearHolidaysCache = mutableMapOf<Int, List<HolidaySpan>>()

    init {
        val today = LocalDate.now()
        lastLoadedDate = today
        rebuildMonth(today.year, today.monthValue, today)
        viewModelScope.launch {
            combine(
                container.anniversaryRepository.anniversariesFlow,
                container.noteRepository.notesFlow
            ) { annivs, notes -> annivs to notes }
                .collect { (annivs, notes) ->
                    allAnniversaries = annivs
                    onceNotesByDate = notes
                        .filter { it.reminderType == NoteReminderType.ONCE && it.reminderDateEpochDay != null }
                        .groupBy { LocalDate.ofEpochDay(it.reminderDateEpochDay!!) }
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
        if (ym.year >= 1901) {
            onMonthChanged(ym.year, ym.monthValue)
        }
    }

    fun nextMonth() {
        val ym = YearMonth.of(_uiState.value.displayYear, _uiState.value.displayMonth).plusMonths(1)
        if (ym.year <= 2099) {
            onMonthChanged(ym.year, ym.monthValue)
        }
    }

    fun jumpToYearMonth(year: Int, month: Int) {
        val ym = YearMonth.of(year.coerceIn(1901, 2099), month.coerceIn(1, 12))
        onMonthChanged(ym.year, ym.monthValue)
    }

    fun onMonthChanged(year: Int, month: Int) {
        val clampedYear = year.coerceIn(1901, 2099)
        val clampedMonth = month.coerceIn(1, 12)
        val current = _uiState.value
        if (current.displayYear == clampedYear && current.displayMonth == clampedMonth) return
        val today = LocalDate.now()
        val targetSelected = when {
            current.selectedDate.year == clampedYear && current.selectedDate.monthValue == clampedMonth -> current.selectedDate
            today.year == clampedYear && today.monthValue == clampedMonth -> today
            else -> LocalDate.of(clampedYear, clampedMonth, 1)
        }
        rebuildMonth(clampedYear, clampedMonth, targetSelected)
    }

    fun getAnniversariesForMonth(year: Int, month: Int): Map<LocalDate, List<Anniversary>> {
        return container.anniversaryCalculator.mapAnniversariesToMonth(allAnniversaries, year, month)
    }

    fun getYearHolidays(year: Int): List<HolidaySpan> {
        return yearHolidaysCache.getOrPut(year) { scanYearHolidays(year) }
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
                    selectedDayAnniversaries = it.monthAnniversaries[date].orEmpty(),
                    selectedDayNotes = onceNotesByDate[date].orEmpty()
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
        val yearSpans = getYearHolidays(year)
        val nextHol = computeNextHoliday(today)
        _uiState.update {
            it.copy(
                displayYear = year,
                displayMonth = month,
                monthGrid = grid,
                selectedDate = selectedDate,
                selectedDayInfo = selectedInfo,
                daysFromToday = ChronoUnit.DAYS.between(today, selectedDate),
                monthAnniversaries = mapped,
                selectedDayAnniversaries = mapped[selectedDate].orEmpty(),
                allAnniversaries = allAnniversaries,
                onceNotesByDate = onceNotesByDate,
                selectedDayNotes = onceNotesByDate[selectedDate].orEmpty(),
                nextHoliday = nextHol,
                yearHolidays = yearSpans
            )
        }
    }

    private fun computeNextHoliday(today: LocalDate): NextHolidaySummary? {
        val candidates = getYearHolidays(today.year) + getYearHolidays(today.year + 1)
        val ongoing = candidates.firstOrNull { !today.isBefore(it.startDate) && !today.isAfter(it.endDate) }
        if (ongoing != null) {
            return NextHolidaySummary(span = ongoing, daysUntil = 0L, isOngoing = true)
        }
        val upcoming = candidates.firstOrNull { it.startDate.isAfter(today) } ?: return null
        return NextHolidaySummary(
            span = upcoming,
            daysUntil = ChronoUnit.DAYS.between(today, upcoming.startDate),
            isOngoing = false
        )
    }

    private fun scanYearHolidays(year: Int): List<HolidaySpan> {
        val start = LocalDate.of(year, 1, 1)
        val end = LocalDate.of(year, 12, 31)
        val restByName = linkedMapOf<String, MutableList<LocalDate>>()
        val workByName = mutableMapOf<String, MutableList<LocalDate>>()

        var cursor = start
        while (!cursor.isAfter(end)) {
            val info = container.lunarCalendarEngine.getDayInfo(cursor, true, start)
            val name = info.holidayName?.takeIf { it.isNotBlank() }
            if (name != null) {
                when (info.holidayBadge) {
                    HolidayBadge.REST -> restByName.getOrPut(name) { mutableListOf() }.add(cursor)
                    HolidayBadge.WORK -> workByName.getOrPut(name) { mutableListOf() }.add(cursor)
                    HolidayBadge.NONE -> Unit
                }
            }
            cursor = cursor.plusDays(1)
        }

        return restByName.mapNotNull { (name, dates) ->
            val sorted = dates.sorted()
            val first = sorted.firstOrNull() ?: return@mapNotNull null
            val last = sorted.last()
            HolidaySpan(
                name = name,
                startDate = first,
                endDate = last,
                restDays = sorted.size,
                workAdjustDates = workByName[name]?.sorted().orEmpty()
            )
        }.sortedBy { it.startDate }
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
