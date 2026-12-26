package com.chronoday.app.ui.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.data.update.UpdateCheckResult
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.HistoricalDayWeather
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

data class WeatherUiState(
    val cities: List<City> = emptyList(),
    val selectedCity: City? = null,
    val weather: WeatherBundle? = null,
    val weatherByCityId: Map<Long, WeatherBundle> = emptyMap(),
    val isLoading: Boolean = false,
    val isLocating: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val weatherAnimationEnabled: Boolean = true,
    val isQWeatherConfigured: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<City> = emptyList(),
    val isSearching: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val showTimeMachine: Boolean = false,
    val selectedHistoryDate: LocalDate = LocalDate.now().minusDays(1),
    val historicalByDate: Map<LocalDate, HistoricalDayWeather> = emptyMap(),
    val loadingHistoryDates: Set<LocalDate> = emptySet(),
    val historyErrorsByDate: Map<LocalDate, String> = emptyMap(),
    val refreshTriggerId: Long = 0L,
    val scrollToTopTriggerId: Long = 0L,
    val lastRefreshedCityId: Long? = null
)

class WeatherViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(WeatherUiState())
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private var lastQWeatherSignature: String? = null
    private var autoLocateAttempted = false
    private val historyCache = mutableMapOf<String, HistoricalDayWeather>()

    init {
        checkUpdateSilently()
        viewModelScope.launch {
            combine(
                container.cityRepository.citiesFlow,
                container.preferencesRepository.preferencesFlow
            ) { cities, prefs -> cities to prefs }
                .collect { (cities, prefs) ->
                    val currentSelected = _uiState.value.selectedCity?.let { prev ->
                        cities.firstOrNull { it.id == prev.id }
                    } ?: cities.firstOrNull { it.isDefault } ?: cities.firstOrNull()

                    val qSig = "${prefs.qweatherApiKey}|${prefs.qweatherApiHost}"
                    val configChanged = lastQWeatherSignature != null && lastQWeatherSignature != qSig
                    lastQWeatherSignature = qSig

                    val needsFetch = currentSelected?.id != _uiState.value.selectedCity?.id ||
                        configChanged ||
                        _uiState.value.weather == null

                    _uiState.update {
                        it.copy(
                            cities = cities,
                            selectedCity = currentSelected,
                            temperatureUnit = prefs.temperatureUnit,
                            weatherAnimationEnabled = prefs.weatherAnimationEnabled,
                            isQWeatherConfigured = prefs.isQWeatherConfigured,
                            weather = currentSelected?.let { c -> it.weatherByCityId[c.id] } ?: if (currentSelected == null) null else it.weather
                        )
                    }

                    if (!autoLocateAttempted) {
                        autoLocateAttempted = true
                        viewModelScope.launch {
                            // 1. 冷启动先读本地 Room 缓存秒出首屏，零白屏等待
                            val cached = currentSelected?.let { city ->
                                _uiState.value.weatherByCityId[city.id]
                                    ?: container.weatherRepository.getCachedWeather(city.id)?.also { bundle ->
                                        _uiState.update { st ->
                                            if (st.weatherByCityId[city.id] != null) st
                                            else st.copy(
                                                weatherByCityId = st.weatherByCityId + (city.id to bundle),
                                                weather = if (st.selectedCity?.id == city.id) bundle else st.weather
                                            )
                                        }
                                    }
                            }
                            // 2. 仅当无本地缓存或距离上次更新超过间隔阈值（常规 30 分钟 / 雨天 15 分钟）时，才后台静默触发刷新
                            val isStale = if (cached == null) {
                                true
                            } else {
                                val isRainy = cached.minutelyPrecip?.points?.any { it.precipMm > 0.0 } == true ||
                                    cached.current.condition.name.contains("RAIN")
                                val thresholdMs = if (isRainy) AUTO_REFRESH_RAIN_TTL_MS else AUTO_REFRESH_TTL_MS
                                (System.currentTimeMillis() - cached.updatedAtEpochMs) >= thresholdMs
                            }
                            if (isStale) {
                                if ((currentSelected == null || currentSelected.isCurrentLocation) &&
                                    container.locationProvider.hasLocationPermission()
                                ) {
                                    locateCurrentCity(silent = cities.isNotEmpty(), forceRefresh = true)
                                } else if (currentSelected != null) {
                                    loadWeather(currentSelected, forceRefresh = true, showLoadingIndicator = false)
                                }
                            }
                        }
                    } else if (currentSelected != null && needsFetch) {
                        loadWeather(currentSelected, forceRefresh = configChanged)
                    }
                }
        }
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

    fun selectCity(city: City) {
        val cachedInMem = _uiState.value.weatherByCityId[city.id]
        _uiState.update { it.copy(selectedCity = city, weather = cachedInMem ?: it.weather) }
        loadWeather(city, forceRefresh = false)
    }

    fun selectCityByIndex(index: Int) {
        val city = _uiState.value.cities.getOrNull(index) ?: return
        if (city.id != _uiState.value.selectedCity?.id) {
            selectCity(city)
        }
    }

    fun refresh(scrollToTop: Boolean = false) {
        val state = _uiState.value
        val city = state.selectedCity ?: return
        _uiState.update {
            it.copy(
                refreshTriggerId = it.refreshTriggerId + 1L,
                scrollToTopTriggerId = if (scrollToTop) it.scrollToTopTriggerId + 1L else it.scrollToTopTriggerId,
                lastRefreshedCityId = city.id
            )
        }
        if (state.isLoading || state.isLocating) return
        if (city.isCurrentLocation && container.locationProvider.hasLocationPermission()) {
            // 定位城市页下拉刷新时联动静默重新定位；定位失败则自动回退用原坐标刷新天气
            locateCurrentCity(silent = true, forceRefresh = true)
        } else {
            loadWeather(city, forceRefresh = true)
        }
    }

    /**
     * App 从后台切回前台（ON_RESUME）时自动检查当前城市缓存是否过期（常规 30 分钟，降水 15 分钟），过期则静默刷新。
     */
    fun onAppResumed() {
        val state = _uiState.value
        if (state.isLoading || state.isLocating) return
        val city = state.selectedCity ?: return
        val currentWeather = state.weatherByCityId[city.id] ?: state.weather
        val ageMs = if (currentWeather != null) {
            System.currentTimeMillis() - currentWeather.updatedAtEpochMs
        } else {
            Long.MAX_VALUE
        }
        val isRainy = currentWeather?.minutelyPrecip?.points?.any { it.precipMm > 0.0 } == true
        val thresholdMs = if (isRainy) AUTO_REFRESH_RAIN_TTL_MS else AUTO_REFRESH_TTL_MS
        if (ageMs >= thresholdMs) {
            loadWeather(city, forceRefresh = false)
        }
    }

    fun locateCurrentCity(silent: Boolean = false, forceRefresh: Boolean = true) {
        if (_uiState.value.isLocating) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, errorMessage = null, statusMessage = null) }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.locationProvider.getCurrentCity(prefs = prefs, allowIpFallback = false)
            val baiduDiag = container.locationProvider.lastBaiduDiagnostic
            result.fold(
                onSuccess = { located ->
                    val saved = container.cityRepository.upsertCurrentLocationCity(located)
                    val successHint = buildString {
                        append("已定位至：${saved.name}")
                        if (saved.locationDetail.isNotBlank()) {
                            append(" · ${saved.locationDetail}")
                        }
                        if (!baiduDiag.isNullOrBlank()) {
                            append("（$baiduDiag，已自动降级）")
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isLocating = false,
                            isLoading = true,
                            selectedCity = saved,
                            statusMessage = if (silent) null else successHint
                        )
                    }
                    loadWeather(saved, forceRefresh = forceRefresh)
                },
                onFailure = { err ->
                    val msg = err.message ?: "定位失败，请检查定位开关与网络"
                    _uiState.update {
                        it.copy(
                            isLocating = false,
                            errorMessage = if (silent) null else msg,
                            statusMessage = if (silent) null else msg
                        )
                    }
                    if (silent) {
                        _uiState.value.selectedCity?.let { loadWeather(it, forceRefresh = forceRefresh) }
                    }
                }
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private var searchJob: kotlinx.coroutines.Job? = null

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            kotlinx.coroutines.delay(350L)
            _uiState.update { it.copy(isSearching = true) }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.weatherRepository.searchCities(trimmed, prefs)
            _uiState.update {
                it.copy(
                    isSearching = false,
                    searchResults = result.getOrDefault(emptyList())
                )
            }
        }
    }

    fun addCity(city: City, setAsDefault: Boolean = false) {
        viewModelScope.launch {
            val id = container.cityRepository.addCity(city, setAsDefault)
            val saved = city.copy(id = id, isDefault = setAsDefault)
            _uiState.update { state ->
                val updatedCities = if (state.cities.any { it.id == saved.id }) {
                    state.cities
                } else {
                    state.cities + saved
                }
                state.copy(
                    cities = updatedCities,
                    selectedCity = saved,
                    weather = state.weatherByCityId[saved.id],
                    searchQuery = "",
                    searchResults = emptyList()
                )
            }
            loadWeather(saved, forceRefresh = true)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setDefaultCity(cityId: Long) {
        viewModelScope.launch {
            container.cityRepository.setDefaultCity(cityId)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun moveCity(cityId: Long, moveUp: Boolean) {
        viewModelScope.launch {
            container.cityRepository.moveCity(cityId, moveUp)
        }
    }

    fun deleteCity(cityId: Long) {
        viewModelScope.launch {
            if (_uiState.value.cities.size <= 1) return@launch
            container.cityRepository.deleteCity(cityId)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun openTimeMachine() {
        val city = _uiState.value.selectedCity
        val initialDate = LocalDate.now().minusDays(1)
        val cachedForCity = if (city != null) {
            (1L..10L).mapNotNull { daysAgo ->
                val d = LocalDate.now().minusDays(daysAgo)
                historyCache["${city.id}|$d"]?.let { d to it }
            }.toMap()
        } else emptyMap()
        _uiState.update {
            it.copy(
                showTimeMachine = true,
                selectedHistoryDate = initialDate,
                historicalByDate = cachedForCity,
                loadingHistoryDates = emptySet(),
                historyErrorsByDate = emptyMap()
            )
        }
        loadHistoricalDay(initialDate)
        viewModelScope.launch {
            kotlinx.coroutines.delay(450L)
            if (_uiState.value.showTimeMachine) {
                prefetchHistoricalDates(listOf(LocalDate.now().minusDays(2), LocalDate.now().minusDays(3)))
            }
        }
    }

    fun selectHistoryDate(date: LocalDate) {
        _uiState.update { it.copy(selectedHistoryDate = date) }
        loadHistoricalDay(date)
        val oldestAllowed = LocalDate.now().minusDays(10)
        val nextOlder = date.minusDays(1)
        if (!nextOlder.isBefore(oldestAllowed)) {
            prefetchHistoricalDates(listOf(nextOlder))
        }
    }

    fun closeTimeMachine() {
        _uiState.update { it.copy(showTimeMachine = false) }
    }

    private fun prefetchHistoricalDates(dates: List<LocalDate>) {
        val city = _uiState.value.selectedCity ?: return
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getPreferencesOnce()
            if (!prefs.isQWeatherConfigured) return@launch
            dates.forEach { targetDate ->
                val cacheKey = "${city.id}|$targetDate"
                if (!historyCache.containsKey(cacheKey)) {
                    container.weatherRepository.getHistoricalWeather(city, targetDate, prefs)
                        .onSuccess { data ->
                            historyCache[cacheKey] = data
                            _uiState.update {
                                if (it.selectedCity?.id != city.id) return@update it
                                it.copy(
                                    historicalByDate = it.historicalByDate + (targetDate to data),
                                    loadingHistoryDates = it.loadingHistoryDates - targetDate,
                                    historyErrorsByDate = it.historyErrorsByDate - targetDate
                                )
                            }
                        }
                }
            }
        }
    }

    private fun loadHistoricalDay(date: LocalDate) {
        val city = _uiState.value.selectedCity ?: return
        val cacheKey = "${city.id}|$date"
        historyCache[cacheKey]?.let { cached ->
            _uiState.update {
                if (it.selectedCity?.id != city.id) return@update it
                it.copy(
                    historicalByDate = it.historicalByDate + (date to cached),
                    loadingHistoryDates = it.loadingHistoryDates - date,
                    historyErrorsByDate = it.historyErrorsByDate - date
                )
            }
            return
        }
        if (date in _uiState.value.loadingHistoryDates) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loadingHistoryDates = it.loadingHistoryDates + date,
                    historyErrorsByDate = it.historyErrorsByDate - date
                )
            }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.weatherRepository.getHistoricalWeather(city, date, prefs)
            result.fold(
                onSuccess = { data ->
                    historyCache[cacheKey] = data
                    _uiState.update {
                        if (it.selectedCity?.id != city.id) return@update it
                        it.copy(
                            historicalByDate = it.historicalByDate + (date to data),
                            loadingHistoryDates = it.loadingHistoryDates - date,
                            historyErrorsByDate = it.historyErrorsByDate - date
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        if (it.selectedCity?.id != city.id) return@update it
                        it.copy(
                            loadingHistoryDates = it.loadingHistoryDates - date,
                            historyErrorsByDate = it.historyErrorsByDate + (date to (err.message ?: "历史天气加载失败"))
                        )
                    }
                }
            )
        }
    }

    private fun loadWeather(
        city: City,
        forceRefresh: Boolean,
        showLoadingIndicator: Boolean = true
    ) {
        viewModelScope.launch {
            if (showLoadingIndicator) {
                _uiState.update {
                    if (it.selectedCity?.id == city.id) it.copy(isLoading = true, errorMessage = null) else it
                }
            }
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val result = container.weatherRepository.getWeather(city, prefs, forceRefresh)
            result.fold(
                onSuccess = { bundle ->
                    _uiState.update { state ->
                        val updatedMap = state.weatherByCityId + (city.id to bundle)
                        val isSelected = state.selectedCity?.id == city.id
                        state.copy(
                            weatherByCityId = updatedMap,
                            weather = if (isSelected) bundle else state.weather,
                            isLoading = if (isSelected) false else state.isLoading,
                            errorMessage = if (isSelected) null else state.errorMessage
                        )
                    }
                    WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
                    if (prefs.isQWeatherConfigured) {
                        preloadYesterdayIfNeeded(city, prefs)
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        if (state.selectedCity?.id == city.id) {
                            state.copy(isLoading = false, errorMessage = err.message ?: "获取天气失败，请稍后重试")
                        } else {
                            state
                        }
                    }
                }
            )
        }
    }

    /**
     * 静默预加载当前城市「昨天」的历史天气，用户点开天气时光机时可直接秒出内容、零等待。
     */
    private fun preloadYesterdayIfNeeded(city: City, prefs: com.chronoday.app.domain.model.UserPreferences) {
        val yesterday = LocalDate.now().minusDays(1)
        val cacheKey = "${city.id}|$yesterday"
        if (historyCache.containsKey(cacheKey)) return
        viewModelScope.launch {
            container.weatherRepository.getHistoricalWeather(city, yesterday, prefs)
                .onSuccess { data ->
                    historyCache[cacheKey] = data
                    _uiState.update {
                        if (it.selectedCity?.id != city.id) return@update it
                        it.copy(
                            historicalByDate = it.historicalByDate + (yesterday to data),
                            loadingHistoryDates = it.loadingHistoryDates - yesterday,
                            historyErrorsByDate = it.historyErrorsByDate - yesterday
                        )
                    }
                }
        }
    }

    companion object {
        private const val AUTO_REFRESH_TTL_MS = 30 * 60 * 1000L
        private const val AUTO_REFRESH_RAIN_TTL_MS = 15 * 60 * 1000L

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WeatherViewModel(container) as T
                }
            }
    }
}
