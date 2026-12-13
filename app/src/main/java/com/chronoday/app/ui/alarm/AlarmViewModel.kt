package com.chronoday.app.ui.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.alarm.AlarmScheduler
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.NextAlarmResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class AlarmDisplayItem(
    val alarm: AlarmItem,
    val nextTrigger: NextAlarmResult?,
    val snoozeTriggerAtMillis: Long? = null
)

data class AlarmUiState(
    val items: List<AlarmDisplayItem> = emptyList(),
    val soonestAlarm: AlarmDisplayItem? = null,
    val editingAlarm: AlarmItem? = null,
    val isEditorOpen: Boolean = false,
    val statusMessage: String? = null
)

class AlarmViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _uiState = MutableStateFlow(AlarmUiState())
    val uiState: StateFlow<AlarmUiState> = _uiState.asStateFlow()

    private var latestAlarms: List<AlarmItem> = emptyList()
    private var latestSnoozes: Map<Long, Long> = emptyMap()

    init {
        viewModelScope.launch {
            container.alarmRepository.alarmsFlow.collect { alarms ->
                latestAlarms = alarms
                recomputeDisplay(alarms, latestSnoozes)
            }
        }
        viewModelScope.launch {
            com.chronoday.app.alarm.AlarmSnoozeStore.observe(container.appContext).collect { snoozes ->
                latestSnoozes = snoozes
                recomputeDisplay(latestAlarms, snoozes)
            }
        }
        // 每 30 秒刷新一次倒计时文本，保持精准
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                if (latestAlarms.isNotEmpty()) {
                    recomputeDisplay(latestAlarms, latestSnoozes)
                }
            }
        }
    }

    private fun recomputeDisplay(alarms: List<AlarmItem>, snoozes: Map<Long, Long>) {
        val now = LocalDateTime.now()
        val nowMs = System.currentTimeMillis()
        val displayItems = alarms.map { alarm ->
            val snoozeMs = snoozes[alarm.id]?.takeIf { it > nowMs }
            val next = if (snoozeMs != null) {
                val snoozeDt = java.time.Instant.ofEpochMilli(snoozeMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime()
                val timeStr = snoozeDt.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                NextAlarmResult(
                    triggerDateTime = snoozeDt,
                    countdownText = com.chronoday.app.domain.alarm.AlarmScheduleCalculator.formatCountdown(now, snoozeDt),
                    holidayNote = "稍后提醒中 · 将于 $timeStr 再次响铃"
                )
            } else if (alarm.enabled) {
                container.alarmScheduleCalculator.computeNextTrigger(alarm, now)
            } else {
                null
            }
            AlarmDisplayItem(alarm = alarm, nextTrigger = next, snoozeTriggerAtMillis = snoozeMs)
        }
        val soonest = displayItems
            .filter { (it.alarm.enabled || it.snoozeTriggerAtMillis != null) && it.nextTrigger != null }
            .minByOrNull { it.nextTrigger!!.triggerDateTime }

        _uiState.update {
            it.copy(
                items = displayItems,
                soonestAlarm = soonest
            )
        }
    }

    fun openNewEditor() {
        _uiState.update {
            it.copy(
                editingAlarm = AlarmItem(
                    hour = 7,
                    minute = 30,
                    label = "起床闹钟",
                    repeatMode = AlarmRepeatMode.CHINA_WORKDAY
                ),
                isEditorOpen = true
            )
        }
    }

    fun openEditEditor(alarm: AlarmItem) {
        _uiState.update {
            it.copy(editingAlarm = alarm, isEditorOpen = true)
        }
    }

    fun closeEditor() {
        _uiState.update { it.copy(isEditorOpen = false, editingAlarm = null) }
    }

    fun saveAlarm(alarm: AlarmItem) {
        viewModelScope.launch {
            val savedId = container.alarmRepository.upsert(alarm)
            val persisted = alarm.copy(id = savedId)
            if (persisted.enabled) {
                AlarmScheduler.scheduleAlarm(container.appContext, persisted)
                val next = container.alarmScheduleCalculator.computeNextTrigger(persisted)
                val msg = if (next != null) {
                    val note = next.holidayNote?.let { " · $it" }.orEmpty()
                    "${next.countdownText}$note"
                } else {
                    "闹钟已保存"
                }
                _uiState.update { it.copy(isEditorOpen = false, editingAlarm = null, statusMessage = msg) }
            } else {
                AlarmScheduler.cancelAlarm(container.appContext, savedId)
                _uiState.update { it.copy(isEditorOpen = false, editingAlarm = null, statusMessage = "闹钟已保存（未开启）") }
            }
        }
    }

    fun quickUpdateTime(alarm: AlarmItem, hour: Int, minute: Int, second: Int) {
        saveAlarm(
            alarm.copy(
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                second = second.coerceIn(0, 59),
                enabled = true,
                skipNextDateIso = null
            )
        )
    }

    fun toggleEnabled(alarm: AlarmItem, enabled: Boolean) {
        viewModelScope.launch {
            val updated = alarm.copy(
                enabled = enabled,
                skipNextDateIso = if (!enabled) null else alarm.skipNextDateIso
            )
            container.alarmRepository.upsert(updated)
            if (enabled) {
                AlarmScheduler.scheduleAlarm(container.appContext, updated)
                val next = container.alarmScheduleCalculator.computeNextTrigger(updated)
                val msg = if (next != null) {
                    val note = next.holidayNote?.let { " · $it" }.orEmpty()
                    "${next.countdownText}$note"
                } else {
                    "已开启闹钟"
                }
                _uiState.update { it.copy(statusMessage = msg) }
            } else {
                AlarmScheduler.cancelAlarm(container.appContext, updated.id)
                _uiState.update { it.copy(statusMessage = "已关闭 ${updated.formattedTime()} 闹钟") }
            }
        }
    }

    fun cancelSnooze(alarm: AlarmItem) {
        AlarmScheduler.cancelSnooze(container.appContext, alarm.id)
        _uiState.update { it.copy(statusMessage = "已取消稍后提醒") }
    }

    fun toggleSkipNext(alarm: AlarmItem) {
        if (alarm.repeatMode == AlarmRepeatMode.ONCE) return
        viewModelScope.launch {
            val newSkipIso = if (alarm.skipNextDateIso != null) {
                null
            } else {
                container.alarmScheduleCalculator.computeRawNextTriggerDate(alarm)?.toString()
            }
            val updated = alarm.copy(skipNextDateIso = newSkipIso)
            container.alarmRepository.setSkipNextDate(alarm.id, newSkipIso)
            if (updated.enabled) {
                AlarmScheduler.scheduleAlarm(container.appContext, updated)
            }
            val msg = if (newSkipIso != null) {
                "已跳过 $newSkipIso 的响铃"
            } else {
                "已恢复正常响铃"
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun deleteAlarm(alarmId: Long) {
        viewModelScope.launch {
            AlarmScheduler.cancelAlarm(container.appContext, alarmId)
            container.alarmRepository.deleteById(alarmId)
            _uiState.update { it.copy(statusMessage = "已删除闹钟") }
        }
    }

    fun onExactAlarmPermissionGranted() {
        viewModelScope.launch {
            AlarmScheduler.rescheduleAllEnabled(container.appContext)
            _uiState.update { it.copy(statusMessage = "已获得精准闹钟权限，闹钟将按时精准响铃") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun previewNextTrigger(draft: AlarmItem): NextAlarmResult? {
        return container.alarmScheduleCalculator.computeNextTrigger(draft)
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AlarmViewModel(container) as T
                }
            }
    }
}
