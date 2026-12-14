package com.chronoday.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.data.update.UpdateCheckResult
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.ThemeMode
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.worker.NotificationHelper
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isTestingConnection: Boolean = false,
    val isSavingQWeather: Boolean = false,
    val isQWeatherLocked: Boolean = false,
    val qweatherError: String? = null,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadProgressText: String = "",
    val downloadError: String? = null,
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private var lockInitialized = false

    init {
        viewModelScope.launch {
            container.preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    val locked = if (!lockInitialized) {
                        lockInitialized = true
                        prefs.isQWeatherConfigured
                    } else {
                        state.isQWeatherLocked
                    }
                    state.copy(preferences = prefs, isQWeatherLocked = locked)
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferencesRepository.setThemeMode(mode)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setThemePreset(preset: com.chronoday.app.domain.model.AppThemePreset) {
        viewModelScope.launch {
            container.preferencesRepository.setThemePreset(preset)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setGlassBlurDp(blurDp: Float) {
        viewModelScope.launch {
            container.preferencesRepository.setGlassBlurDp(blurDp)
        }
    }

    fun setGlassCardOpacity(opacity: Float) {
        viewModelScope.launch {
            container.preferencesRepository.setGlassCardOpacity(opacity)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setCustomWallpaperFromUri(uri: android.net.Uri) {
        viewModelScope.launch {
            val saved = com.chronoday.app.ui.theme.WallpaperStorage.saveWallpaperFromUri(container.appContext, uri)
            saved.fold(
                onSuccess = { path ->
                    container.preferencesRepository.setCustomWallpaperPath(path)
                    _uiState.update { it.copy(statusMessage = "已应用自定义毛玻璃壁纸") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(statusMessage = "壁纸设置失败：${err.message ?: "请重试"}") }
                }
            )
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch {
            com.chronoday.app.ui.theme.WallpaperStorage.clearWallpaper(container.appContext)
            container.preferencesRepository.setCustomWallpaperPath("")
            _uiState.update { it.copy(statusMessage = "已恢复默认莫兰迪柔光背景") }
        }
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        viewModelScope.launch {
            container.preferencesRepository.setTemperatureUnit(unit)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setWeatherAnimationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferencesRepository.setWeatherAnimationEnabled(enabled)
        }
    }

    fun saveAndVerifyQWeatherConfig(apiKey: String, apiHost: String) {
        val cleanKey = apiKey.trim()
        val cleanHost = apiHost.trim()
        if (cleanKey.isBlank() || cleanHost.isBlank()) {
            val msg = "请完整填写和风天气 API Key 与 API Host"
            _uiState.update { it.copy(qweatherError = msg, statusMessage = msg) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingQWeather = true, qweatherError = null, statusMessage = null) }
            val result = container.weatherRepository.testQWeatherConnection(cleanKey, cleanHost)
            result.fold(
                onSuccess = { msg ->
                    container.preferencesRepository.updateQWeatherConfig(cleanKey, cleanHost)
                    _uiState.update {
                        it.copy(
                            isSavingQWeather = false,
                            isQWeatherLocked = true,
                            qweatherError = null,
                            statusMessage = "已保存并验证通过：$msg"
                        )
                    }
                    WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
                },
                onFailure = { err ->
                    val reason = err.message ?: "请检查 API Key 与专属 API Host 是否匹配"
                    _uiState.update {
                        it.copy(
                            isSavingQWeather = false,
                            isQWeatherLocked = false,
                            qweatherError = "连接验证失败：$reason",
                            statusMessage = "连接验证失败，配置未保存"
                        )
                    }
                }
            )
        }
    }

    fun unlockQWeatherEdit() {
        _uiState.update { it.copy(isQWeatherLocked = false, qweatherError = null) }
    }

    fun cancelQWeatherEdit() {
        _uiState.update {
            it.copy(
                isQWeatherLocked = it.preferences.isQWeatherConfigured,
                qweatherError = null
            )
        }
    }

    fun clearQWeatherError() {
        if (_uiState.value.qweatherError != null) {
            _uiState.update { it.copy(qweatherError = null) }
        }
    }

    fun testQWeatherConnection(apiKey: String, apiHost: String) {
        val cleanKey = apiKey.trim()
        val cleanHost = apiHost.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, qweatherError = null, statusMessage = null) }
            val result = container.weatherRepository.testQWeatherConnection(cleanKey, cleanHost)
            _uiState.update {
                result.fold(
                    onSuccess = { msg ->
                        it.copy(isTestingConnection = false, qweatherError = null, statusMessage = msg)
                    },
                    onFailure = { err ->
                        val reason = "连接失败：${err.message ?: "请检查 Key 与 Host"}"
                        it.copy(isTestingConnection = false, qweatherError = reason, statusMessage = reason)
                    }
                )
            }
        }
    }

    fun updateReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            container.preferencesRepository.updateReminderTime(hour, minute)
            WorkScheduler.scheduleDailyAnniversaryReminder(container.appContext, hour, minute)
            _uiState.update {
                it.copy(
                    statusMessage = "已更新每日提醒时间为 ${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                )
            }
        }
    }

    fun sendTestNotification() {
        val sent = NotificationHelper.sendAnniversaryNotification(
            context = container.appContext,
            notificationId = 9999,
            title = "时光天气 · 测试通知",
            body = "纪念日与倒计时本地通知运行正常！"
        )
        _uiState.update {
            it.copy(
                statusMessage = if (sent) "已发送测试通知" else "请先授予通知权限"
            )
        }
    }

    fun setMorningWeatherAlert(enabled: Boolean, hour: Int, minute: Int = 0) {
        viewModelScope.launch {
            container.preferencesRepository.setMorningWeatherAlert(enabled, hour, minute)
            WorkScheduler.scheduleMorningWeatherAlert(container.appContext, enabled, hour, minute)
            _uiState.update {
                it.copy(
                    statusMessage = if (enabled) {
                        "已开启每日 ${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')} 早安天气播报"
                    } else {
                        "已关闭早安天气播报"
                    }
                )
            }
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isCheckingUpdate = true, downloadError = null, statusMessage = null)
            }
            when (val result = container.appUpdateRepository.checkForUpdates()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(isCheckingUpdate = false, availableUpdate = result.release, downloadError = null)
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            statusMessage = "当前已是最新版本（${result.currentVersion}）"
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(isCheckingUpdate = false, statusMessage = result.message)
                    }
                }
            }
        }
    }

    private var downloadJob: kotlinx.coroutines.Job? = null

    fun startInAppUpdateDownload(url: String) {
        if (_uiState.value.isDownloadingUpdate) return
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    downloadProgress = 0f,
                    downloadProgressText = "正在连接下载服务器...",
                    downloadError = null
                )
            }
            val result = com.chronoday.app.data.update.ApkDownloadInstaller.downloadApk(
                context = container.appContext,
                okHttpClient = container.okHttpClient,
                url = url
            ) { downloaded, total ->
                val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                val mbDown = String.format(java.util.Locale.US, "%.1f", downloaded / (1024.0 * 1024.0))
                val text = if (total > 0L) {
                    val mbTotal = String.format(java.util.Locale.US, "%.1f", total / (1024.0 * 1024.0))
                    "${(progress * 100).toInt()}%（$mbDown / $mbTotal MB）"
                } else {
                    "已下载 $mbDown MB"
                }
                _uiState.update {
                    it.copy(downloadProgress = progress, downloadProgressText = text)
                }
            }

            result.fold(
                onSuccess = { apkFile ->
                    val launched = runCatching {
                        com.chronoday.app.data.update.ApkDownloadInstaller.launchInstall(container.appContext, apkFile)
                    }.getOrDefault(false)
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            downloadProgress = 1f,
                            downloadProgressText = "",
                            availableUpdate = if (launched) null else it.availableUpdate,
                            statusMessage = if (launched) "安装包已下载完成，正在打开安装界面" else "请先允许「时光天气」安装未知应用后再次点击安装"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isDownloadingUpdate = false,
                            downloadError = "下载失败：${err.message ?: "网络异常"}，可改用浏览器下载"
                        )
                    }
                }
            )
        }
    }

    fun dismissUpdateDialog() {
        downloadJob?.cancel()
        _uiState.update {
            it.copy(
                availableUpdate = null,
                isDownloadingUpdate = false,
                downloadProgress = 0f,
                downloadProgressText = "",
                downloadError = null
            )
        }
    }

    fun toggleOptionalTab(route: String, enabled: Boolean) {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val updatedHidden = if (enabled) {
                prefs.hiddenTabs - route
            } else {
                (prefs.hiddenTabs + route).distinct()
            }
            container.preferencesRepository.setOptionalTabConfig(prefs.optionalTabOrder, updatedHidden)
        }
    }

    fun moveOptionalTab(route: String, moveUp: Boolean) {
        viewModelScope.launch {
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val list = prefs.optionalTabOrder.toMutableList()
            val idx = list.indexOf(route)
            if (idx < 0) return@launch
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (targetIdx !in list.indices) return@launch
            val item = list.removeAt(idx)
            list.add(targetIdx, item)
            container.preferencesRepository.setOptionalTabConfig(list, prefs.hiddenTabs)
        }
    }

    suspend fun buildBackupJson(includeApiKey: Boolean = true): String {
        val anniversaries = container.anniversaryRepository.getAllOnce()
        val cities = container.cityRepository.getAllOnce()
        val notes = container.noteRepository.getAllNotesOnce()
        val customTemplates = container.noteRepository.getAllCustomTemplatesOnce()
        val alarms = container.alarmRepository.getAllOnce()
        val sleepSchedule = com.chronoday.app.alarm.SleepScheduleStore.get(container.appContext)
        val prefs = container.preferencesRepository.getPreferencesOnce()
        return container.backupManager.exportToJson(
            anniversaries = anniversaries,
            cities = cities,
            preferences = prefs,
            includeApiKey = includeApiKey,
            notes = notes,
            customNoteTemplates = customTemplates,
            alarms = alarms,
            sleepSchedule = sleepSchedule
        )
    }

    fun importBackupJson(rawJson: String, mode: RestoreMode = RestoreMode.OVERWRITE) {
        viewModelScope.launch {
            val parsed = container.backupManager.parseBackupJson(rawJson)
            parsed.fold(
                onSuccess = { payload ->
                    container.anniversaryRepository.restore(payload.anniversaries, mode)
                    container.cityRepository.restore(payload.cities, mode)
                    container.noteRepository.restoreNotes(payload.notes, mode)
                    container.noteRepository.restoreCustomTemplates(payload.customNoteTemplates, mode)
                    if (payload.alarms.isNotEmpty() || mode == RestoreMode.OVERWRITE) {
                        container.alarmRepository.restore(payload.alarms, mode)
                    }
                    payload.sleepSchedule?.let { restoredSleep ->
                        com.chronoday.app.alarm.SleepScheduleStore.save(container.appContext, restoredSleep)
                    }
                    com.chronoday.app.alarm.AlarmScheduler.rescheduleAllEnabled(container.appContext)
                    payload.preferences?.let { restoredPrefs ->
                        container.preferencesRepository.applyRestoredPreferences(restoredPrefs)
                        WorkScheduler.scheduleDailyAnniversaryReminder(
                            context = container.appContext,
                            hour = restoredPrefs.reminderHour,
                            minute = restoredPrefs.reminderMinute
                        )
                        WorkScheduler.scheduleMorningWeatherAlert(
                            context = container.appContext,
                            enabled = restoredPrefs.morningWeatherAlertEnabled,
                            hour = restoredPrefs.morningWeatherHour,
                            minute = restoredPrefs.morningWeatherMinute
                        )
                    }
                    WorkScheduler.triggerImmediateWidgetRefresh(container.appContext, forceRefresh = true)
                    val modeLabel = if (mode == RestoreMode.OVERWRITE) "覆盖还原" else "合并导入"
                    _uiState.update {
                        it.copy(
                            statusMessage = "${modeLabel}成功：恢复 ${payload.anniversaries.size} 条纪念日、${payload.notes.size} 条记事、${payload.alarms.size} 个闹钟、作息及全部设置"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(statusMessage = "导入失败：${err.message ?: "JSON 格式无效"}")
                    }
                }
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(container) as T
                }
            }
    }
}
