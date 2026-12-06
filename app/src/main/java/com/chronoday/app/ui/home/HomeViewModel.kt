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
import com.chronoday.app.domain.model.HomeCalendarRange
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
    val homeCalendarRange: HomeCalendarRange = HomeCalendarRange.WEEK,
    val weekDays: List<CalendarDayInfo> = emptyList(),
    val monthDays: List<CalendarDayInfo> = emptyList(),
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedDayInfo: CalendarDayInfo? = null,
    val calendarAnniversaries: Map<LocalDate, List<Anniversary>> = emptyMap(),
    val nextHighlightHint: String? = null,
    val defaultCity: City? = null,
    val weather: WeatherBundle? = null,
    val isWeatherLoading: Boolean = false,
    val isLocating: Boolean = false,
    val weatherError: String? = null,
    val statusMessage: String? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val weatherAnimationEnabled: Boolean = true,
    val allAnniversaries: List<Anniversary> = emptyList(),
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
    private var initialRefreshDone = false
    private var lastLoadedDate: LocalDate = LocalDate.now()
    private var lastQWeatherSignature: String? = null

    init {
        refreshCalendarData()
        observeData()
        checkUpdateSilently()
    }

    fun refreshIfDateChanged() {
        val today = LocalDate.now()
        if (today != lastLoadedDate) {
            lastLoadedDate = today
            refreshCalendarData()
            _uiState.value.defaultCity?.let { loadWeather(it, forceRefresh = true) }
        }
    }

    private fun refreshCalendarData() {
        val today = LocalDate.now()
        lastLoadedDate = today
        val info = container.lunarCalendarEngine.getDayInfo(today, true, today)
        val weekDays = container.lunarCalendarEngine.getWeekDays(today, today)
        val monthDays = container.lunarCalendarEngine.getMonthGrid(today.year, today.monthValue, today).days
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
                monthDays = monthDays,
                selectedDate = today,
                selectedDayInfo = info,
                nextHighlightHint = nextHighlight
            )
        }
    }

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now()
        val info = container.lunarCalendarEngine.getDayInfo(date, true, today)
        _uiState.update {
            it.copy(
                selectedDate = date,
                selectedDayInfo = info
            )
        }
    }

    fun setHomeCalendarRange(range: HomeCalendarRange) {
        viewModelScope.launch {
            container.preferencesRepository.setHomeCalendarRange(range)
        }
    }

    fun getWeekDaysForOffset(weekOffset: Int): List<CalendarDayInfo> {
        val today = LocalDate.now()
        val anchor = today.plusWeeks(weekOffset.toLong())
        return container.lunarCalendarEngine.getWeekDays(anchor, today)
    }

    fun getMonthDaysForOffset(monthOffset: Int): Pair<java.time.YearMonth, List<CalendarDayInfo>> {
        val today = LocalDate.now()
        val ym = java.time.YearMonth.from(today).plusMonths(monthOffset.toLong())
        return ym to container.lunarCalendarEngine.getMonthGrid(ym.year, ym.monthValue, today).days
    }

    fun getAnniversariesForDays(
        days: List<CalendarDayInfo>,
        anniversaries: List<Anniversary> = _uiState.value.allAnniversaries
    ): Map<LocalDate, List<Anniversary>> {
        val pairs = days.map { it.date.year to it.date.monthValue }.distinct()
        return buildMap {
            pairs.forEach { (y, m) ->
                putAll(container.anniversaryCalculator.mapAnniversariesToMonth(anniversaries, y, m))
            }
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

                val monthYearPairs = (_uiState.value.monthDays + _uiState.value.weekDays)
                    .map { it.date.year to it.date.monthValue }
                    .distinct()
                val mapped = buildMap<LocalDate, List<Anniversary>> {
                    monthYearPairs.forEach { (y, m) ->
                        putAll(container.anniversaryCalculator.mapAnniversariesToMonth(anniversaries, y, m))
                    }
                }

                val defaultCity = cities.firstOrNull { it.isDefault } ?: cities.firstOrNull()
                val cityChanged = defaultCity?.id != _uiState.value.defaultCity?.id
                val qSig = "${prefs.qweatherApiKey}|${prefs.qweatherApiHost}"
                val configChanged = lastQWeatherSignature != null && lastQWeatherSignature != qSig
                lastQWeatherSignature = qSig

                _uiState.update {
                    it.copy(
                        defaultCity = defaultCity,
                        temperatureUnit = prefs.temperatureUnit,
                        weatherAnimationEnabled = prefs.weatherAnimationEnabled,
                        homeCalendarRange = prefs.homeCalendarRange,
                        allAnniversaries = anniversaries,
                        homePinnedAnniversaries = homePinned,
                        homeOtherAnniversaries = homeOthers,
                        calendarAnniversaries = mapped,
                        totalAnniversaryCount = anniversaries.size
                    )
                }

                if (!autoLocateAttempted && cities.none { it.isCurrentLocation }) {
                    autoLocateAttempted = true
                    initialRefreshDone = true
                    locateCurrentCity(silent = true)
                } else if (defaultCity != null && (!initialRefreshDone || cityChanged || configChanged || _uiState.value.weather == null)) {
                    val shouldForce = !initialRefreshDone || configChanged
                    initialRefreshDone = true
                    loadWeather(defaultCity, forceRefresh = shouldForce)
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
                    if (silent) {
                        _uiState.value.defaultCity?.let { loadWeather(it, forceRefresh = true) }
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
                    com.chronoday.app.domain.weather.DynamicAppIconManager.scheduleIconForWeather(
                        condition = bundle.current.condition,
                        isDay = bundle.current.isDay,
                        enabled = prefs.dynamicWeatherIconEnabled
                    )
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
