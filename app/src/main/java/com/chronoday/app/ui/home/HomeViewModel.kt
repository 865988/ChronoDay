package com.chronoday.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.data.update.UpdateCheckResult
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.worker.WorkScheduler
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
    val weekDays: List<CalendarDayInfo> = emptyList(),
    val selectedWeekDate: LocalDate = LocalDate.now(),
    val selectedWeekDayInfo: CalendarDayInfo? = null,
    val weekAnniversaries: Map<LocalDate, List<Anniversary>> = emptyMap(),
    val nextHighlightHint: String? = null,
    val defaultCity: City? = null,
    val weather: WeatherBundle? = null,
    val isWeatherLoading: Boolean = false,
    val isLocating: Boolean = false,
    val weatherError: String? = null,
    val statusMessage: String? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    /** 仅包含 showOnHome == true 的纪念日；为空时首页不展示纪念日区块 */
    val homePinnedAnniversaries: List<AnniversaryComputed> = emptyList(),
    val homeOtherAnniversaries: List<AnniversaryComputed> = emptyList(),
    val totalAnniversaryCount: Int = 0,
    val availableUpdate: AppReleaseInfo? = null
) {
    val hasHomeAnniversaries: Boolean
        get() = homePinnedAnniversaries.isNotEmpty() || homeOtherAnniversaries.isNotEmpty()
}

class HomeViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var autoLocateAttempted = false

    init {
        refreshCalendarWeek()
        observeData()
        checkUpdateSilently()
    }

    private fun refreshCalendarWeek() {
        val today = LocalDate.now()
        val info = container.lunarCalendarEngine.getDayInfo(today, true, today)
        val weekDays = container.lunarCalendarEngine.getWeekDays(today, today)
        val nextHighlight = container.lunarCalendarEngine.getNextHighlightDay(today, 60)?.let { (name, days) ->
            when (days) {
                0L -> "今天是 $name"
                1L -> "明天是 $name"
                else -> "距$name ${days}天"
            }
        }
        val hour = LocalTime.now().hour
        val greeting = when (hour) {
            in 5..10 -> "早安"
            in 11..13 -> "午安"
            in 14..17 -> "下午好"
            in 18..22 -> "晚上好"
            else -> "夜深了"
        }
        _uiState.update {
            it.copy(
                greeting = greeting,
                todayInfo = info,
                weekDays = weekDays,
                selectedWeekDate = today,
                selectedWeekDayInfo = info,
                nextHighlightHint = nextHighlight
            )
        }
    }

    fun selectWeekDate(date: LocalDate) {
        val today = LocalDate.now()
        val info = container.lunarCalendarEngine.getDayInfo(date, true, today)
        _uiState.update {
            it.copy(
                selectedWeekDate = date,
                selectedWeekDayInfo = info
            )
        }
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
                val homeVisible = anniversaries
                    .filter { it.showOnHome }
                    .map { container.anniversaryCalculator.compute(it, today) }

                val homePinned = homeVisible.filter { it.anniversary.isPinned }
                val homeOthers = homeVisible.filterNot { it.anniversary.isPinned }

                // 将纪念日映射到本周 7 天（可能跨月，覆盖本周首尾月份）
                val weekDays = _uiState.value.weekDays
                val weekMapped = buildMap<LocalDate, List<Anniversary>> {
                    weekDays.map { it.date.year to it.date.monthValue }.distinct().forEach { (y, m) ->
                        putAll(container.anniversaryCalculator.mapAnniversariesToMonth(anniversaries, y, m))
                    }
                }

                val defaultCity = cities.firstOrNull { it.isDefault } ?: cities.firstOrNull()
                val cityChanged = defaultCity?.id != _uiState.value.defaultCity?.id

                _uiState.update {
                    it.copy(
                        defaultCity = defaultCity,
                        temperatureUnit = prefs.temperatureUnit,
                        homePinnedAnniversaries = homePinned,
                        homeOtherAnniversaries = homeOthers,
                        weekAnniversaries = weekMapped,
                        totalAnniversaryCount = anniversaries.size
                    )
                }

                // 首次启动时若从未定位过（只有默认预置城市），自动尝试定位到当前城市
                if (!autoLocateAttempted && cities.none { it.isCurrentLocation }) {
                    autoLocateAttempted = true
                    locateCurrentCity(silent = true)
                } else if (defaultCity != null && (cityChanged || _uiState.value.weather == null)) {
                    loadWeather(defaultCity, forceRefresh = false)
                }
            }
        }
    }

    fun locateCurrentCity(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, weatherError = null) }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.locationProvider.getCurrentCity(prefs = prefs, allowIpFallback = true)
            result.fold(
                onSuccess = { located ->
                    val saved = container.cityRepository.upsertCurrentLocationCity(located)
                    _uiState.update {
                        it.copy(
                            isLocating = false,
                            defaultCity = saved,
                            statusMessage = if (silent) null else "已定位至：${saved.name}"
                        )
                    }
                    loadWeather(saved, forceRefresh = true)
                    WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLocating = false,
                            statusMessage = if (silent) null else (err.message ?: "定位失败，请检查定位开关")
                        )
                    }
                    // 静默定位失败时仍然加载默认城市天气
                    if (silent) {
                        _uiState.value.defaultCity?.let { loadWeather(it, forceRefresh = false) }
                    }
                }
            )
        }
    }

    fun refreshWeather() {
        val city = _uiState.value.defaultCity ?: return
        loadWeather(city, forceRefresh = true)
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun dismissUpdateBanner() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    private fun checkUpdateSilently() {
        viewModelScope.launch {
            val result = container.appUpdateRepository.checkForUpdates()
            if (result is UpdateCheckResult.UpdateAvailable) {
                _uiState.update { it.copy(availableUpdate = result.release) }
            }
        }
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
