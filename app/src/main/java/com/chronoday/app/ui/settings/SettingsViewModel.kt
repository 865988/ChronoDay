package com.chronoday.app.ui.settings

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.data.update.ApkDownloadState
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.data.update.UpdateCheckResult
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.ThemeMode
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.worker.NotificationHelper
import com.chronoday.app.worker.WorkScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val isTestingConnection: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppReleaseInfo? = null,
    val downloadState: ApkDownloadState = ApkDownloadState.Idle,
    val statusMessage: String? = null
)

class SettingsViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            container.preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            container.preferencesRepository.setThemeMode(mode)
        }
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        viewModelScope.launch {
            container.preferencesRepository.setTemperatureUnit(unit)
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun setHomeCalendarRange(range: com.chronoday.app.domain.model.HomeCalendarRange) {
        viewModelScope.launch {
            container.preferencesRepository.setHomeCalendarRange(range)
        }
    }

    fun saveQWeatherConfig(apiKey: String, apiHost: String) {
        viewModelScope.launch {
            container.preferencesRepository.updateQWeatherConfig(apiKey, apiHost)
            _uiState.update {
                it.copy(
                    statusMessage = if (apiKey.isBlank()) {
                        "已清除和风天气配置，将自动使用 Open-Meteo 免费接口"
                    } else {
                        "已保存和风天气配置"
                    }
                )
            }
            WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
        }
    }

    fun testQWeatherConnection(apiKey: String, apiHost: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, statusMessage = null) }
            val result = container.weatherRepository.testQWeatherConnection(apiKey, apiHost)
            _uiState.update {
                it.copy(
                    isTestingConnection = false,
                    statusMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> "连接失败：${err.message ?: "请检查 Key 与 Host"}" }
                    )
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

    fun checkForUpdates() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    statusMessage = null,
                    downloadState = ApkDownloadState.Idle
                )
            }
            when (val result = container.appUpdateRepository.checkForUpdates()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = result.release
                        )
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
                        it.copy(
                            isCheckingUpdate = false,
                            statusMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun startApkDownload(release: AppReleaseInfo) {
        val url = release.apkDownloadUrl ?: run {
            _uiState.update { it.copy(statusMessage = "该版本未附带 APK 文件，请点击浏览器打开查看") }
            return
        }
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            container.appUpdateRepository.downloadApk(
                downloadUrl = url,
                fileName = release.apkFileName ?: "ChronoDay-${release.tagName}.apk"
            ).collect { progress ->
                _uiState.update { it.copy(downloadState = progress) }
            }
        }
    }

    fun dismissUpdateDialog() {
        downloadJob?.cancel()
        _uiState.update {
            it.copy(availableUpdate = null, downloadState = ApkDownloadState.Idle)
        }
    }

    fun canInstallApk(): Boolean = container.appUpdateRepository.canRequestPackageInstalls()

    fun buildInstallPermissionIntent(): Intent = container.appUpdateRepository.buildInstallPermissionIntent()

    fun buildInstallApkIntent(apkFile: File): Intent = container.appUpdateRepository.buildInstallApkIntent(apkFile)

    suspend fun buildBackupJson(): String {
        val anniversaries = container.anniversaryRepository.getAllOnce()
        val cities = container.cityRepository.getAllOnce()
        val prefs = container.preferencesRepository.getPreferencesOnce()
        return container.backupManager.exportToJson(
            anniversaries = anniversaries,
            cities = cities,
            preferences = prefs,
            includeApiKey = false
        )
    }

    fun importBackupJson(rawJson: String, mode: RestoreMode = RestoreMode.MERGE) {
        viewModelScope.launch {
            val parsed = container.backupManager.parseBackupJson(rawJson)
            parsed.fold(
                onSuccess = { payload ->
                    container.anniversaryRepository.restore(payload.anniversaries, mode)
                    container.cityRepository.restore(payload.cities, mode)
                    payload.preferences?.let {
                        container.preferencesRepository.applyRestoredPreferences(it)
                    }
                    WorkScheduler.triggerImmediateWidgetRefresh(container.appContext)
                    _uiState.update {
                        it.copy(
                            statusMessage = "恢复成功：导入 ${payload.anniversaries.size} 条纪念日与 ${payload.cities.size} 个城市"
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
