package com.chronoday.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class HomeUiState(
    val greeting: String = "你好",
    val todayInfo: CalendarDayInfo? = null,
    val defaultCity: City? = null,
    val weather: WeatherBundle? = null,
    val isWeatherLoading: Boolean = false,
    val weatherError: String? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val pinnedAnniversaries: List<AnniversaryComputed> = emptyList(),
    val upcomingAnniversaries: List<AnniversaryComputed> = emptyList(),
    val countUpHighlights: List<AnniversaryComputed> = emptyList(),
    val totalAnniversaryCount: Int = 0
)

class HomeViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refreshTodayInfo()
        observeData()
    }

    private fun refreshTodayInfo() {
        val today = LocalDate.now()
        val info = container.lunarCalendarEngine.getDayInfo(today, true, today)
        val hour = LocalTime.now().hour
        val greeting = when (hour) {
            in 5..10 -> "早安"
            in 11..13 -> "午安"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
        _uiState.update { it.copy(greeting = greeting, todayInfo = info) }
    }

    private fun observeData() {
        viewModelScope.launch {
            combine(
                container.anniversaryRepository.anniversariesFlow,
                container.cityRepository.citiesFlow,
                container.preferencesRepository.preferencesFlow
            ) { anniversaries, cities, prefs ->
                Triple(anniversaries, cities, prefs)
            }.collect { (anniversaries, cities, prefs) ->
                val today = LocalDate.now()
                val computedAll = anniversaries.map { container.anniversaryCalculator.compute(it, today) }
                val pinned = computedAll.filter { it.anniversary.isPinned }
                val upcoming = computedAll
                    .filter { it.anniversary.mode == AnniversaryMode.COUNTDOWN && it.signedDays in 0..30 }
                    .sortedBy { it.signedDays }
                val countUps = computedAll
                    .filter { it.anniversary.mode == AnniversaryMode.COUNTUP }
                    .sortedByDescending { it.signedDays }
                    .take(3)

                val defaultCity = cities.firstOrNull { it.isDefault } ?: cities.firstOrNull()
                val cityChanged = defaultCity?.id != _uiState.value.defaultCity?.id

                _uiState.update {
                    it.copy(
                        defaultCity = defaultCity,
                        temperatureUnit = prefs.temperatureUnit,
                        pinnedAnniversaries = pinned,
                        upcomingAnniversaries = upcoming,
                        countUpHighlights = countUps,
                        totalAnniversaryCount = anniversaries.size
                    )
                }

                if (defaultCity != null && (cityChanged || _uiState.value.weather == null)) {
                    loadWeather(defaultCity, forceRefresh = false)
                }
            }
        }
    }

    fun refreshWeather() {
        val city = _uiState.value.defaultCity ?: return
        loadWeather(city, forceRefresh = true)
    }

    private fun loadWeather(city: City, forceRefresh: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isWeatherLoading = true, weatherError = null) }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.weatherRepository.getWeather(city, prefs, forceRefresh)
            result.fold(
                onSuccess = { bundle ->
                    _uiState.update {
                        it.copy(weather = bundle, isWeatherLoading = false, weatherError = null)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isWeatherLoading = false, weatherError = err.message ?: "天气加载失败")
                    }
                }
            )
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(container) as T
                }
            }
    }
}
