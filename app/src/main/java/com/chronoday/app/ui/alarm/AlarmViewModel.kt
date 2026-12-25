package com.chronoday.app.ui.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.chronoday.app.alarm.AlarmScheduler
import com.chronoday.app.alarm.SleepScheduleStore
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.NextAlarmResult
import com.chronoday.app.domain.model.SleepSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

data class AlarmDisplayItem(
    val alarm: AlarmItem,
    val nextTrigger: NextAlarmResult?,
    val snoozeTriggerAtMillis: Long? = null
)

data class SleepScheduleDisplay(
    val schedule: SleepSchedule = SleepSchedule(),
    val nextWakeTrigger: NextAlarmResult? = null,
    val nextBedtimeReminder: LocalDateTime? = null,
    val wakeSnoozeTriggerAtMillis: Long? = null
)

data class AlarmUiState(
    val items: List<AlarmDisplayItem> = emptyList(),
    val soonestAlarm: AlarmDisplayItem? = null,
    val sleepDisplay: SleepScheduleDisplay = SleepScheduleDisplay(),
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
    private var latestSleep: SleepSchedule = SleepScheduleStore.get(container.appContext)

    init {
        viewModelScope.launch {
            combine(
                container.alarmRepository.alarmsFlow,
                com.chronoday.app.alarm.AlarmSnoozeStore.observe(container.appContext),
                SleepScheduleStore.observe(container.appContext)
            ) { alarms, snoozes, sleep ->
                Triple(alarms, snoozes, sleep)
            }.collect { (alarms, snoozes, sleep) ->
                latestAlarms = alarms
                latestSnoozes = snoozes
                latestSleep = sleep
                recomputeDisplay(alarms, snoozes, sleep)
            }
        }
        // 每 30 秒刷新一次倒计时文本，保持精准
        viewModelScope.launch {
            while (true) {
                delay(30_000L)
                if (latestAlarms.isNotEmpty() || latestSleep.enabled) {
                    recomputeDisplay(latestAlarms, latestSnoozes, latestSleep)
                }
            }
        }
    }

    private suspend fun recomputeDisplay(
        alarms: List<AlarmItem>,
        snoozes: Map<Long, Long>,
        sleep: SleepSchedule
    ) {
        val (displayItems, soonest, sleepDisplay) = withContext(Dispatchers.Default) {
            val now = LocalDateTime.now()
            val nowMs = System.currentTimeMillis()
            val computedItems = alarms.map { alarm ->
                val snoozeMs = snoozes[alarm.id]?.takeIf { it > nowMs }
                val next = if (snoozeMs != null) {
                    val snoozeDt = java.time.Instant.ofEpochMilli(snoozeMs)
                        .atZone(java.time.ZoneId.systemDefault())
                        .toLocalDateTime()
                    val timeStr = snoozeDt.format(SNOOZE_TIME_FORMATTER)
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

            // 计算作息起床闹钟与就寝提醒
            val wakeSnoozeMs = snoozes[SleepSchedule.SLEEP_WAKE_ALARM_ID]?.takeIf { it > nowMs }
            val nextWake = if (wakeSnoozeMs != null) {
                val snoozeDt = java.time.Instant.ofEpochMilli(wakeSnoozeMs)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime()
                val timeStr = snoozeDt.format(SNOOZE_TIME_FORMATTER)
                NextAlarmResult(
                    triggerDateTime = snoozeDt,
                    countdownText = com.chronoday.app.domain.alarm.AlarmScheduleCalculator.formatCountdown(now, snoozeDt),
                    holidayNote = "稍后提醒中 · 将于 $timeStr 再次响铃"
                )
            } else {
                container.alarmScheduleCalculator.computeNextWakeAlarm(sleep, now)
            }
            val nextBedtime = container.alarmScheduleCalculator.computeNextBedtimeReminder(sleep, now)
            val computedSleep = SleepScheduleDisplay(
                schedule = sleep,
                nextWakeTrigger = nextWake,
                nextBedtimeReminder = nextBedtime,
                wakeSnoozeTriggerAtMillis = wakeSnoozeMs
            )

            val sleepCandidate = if (nextWake != null) {
                AlarmDisplayItem(
                    alarm = sleep.toVirtualWakeAlarm(),
                    nextTrigger = nextWake,
                    snoozeTriggerAtMillis = wakeSnoozeMs
                )
            } else {
                null
            }

            val computedSoonest = (computedItems + listOfNotNull(sleepCandidate))
                .filter { (it.alarm.enabled || it.snoozeTriggerAtMillis != null) && it.nextTrigger != null }
                .minByOrNull { it.nextTrigger!!.triggerDateTime }

            Triple(computedItems, computedSoonest, computedSleep)
        }

        _uiState.update {
            it.copy(
                items = displayItems,
                soonestAlarm = soonest,
                sleepDisplay = sleepDisplay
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

    fun reorderAlarms(orderedIds: List<Long>) {
        if (orderedIds.size <= 1) return
        viewModelScope.launch {
            container.alarmRepository.updateOrder(orderedIds)
        }
    }

    fun onExactAlarmPermissionGranted() {
        viewModelScope.launch {
            AlarmScheduler.rescheduleAllEnabled(container.appContext)
            _uiState.update { it.copy(statusMessage = "已获得精准闹钟权限，闹钟将按时精准响铃") }
        }
    }

    fun saveSleepSchedule(schedule: SleepSchedule, customToast: String? = null) {
        SleepScheduleStore.save(container.appContext, schedule)
        AlarmScheduler.scheduleSleepSchedule(container.appContext, schedule)
        val msg = customToast ?: buildSleepToast(schedule)
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun toggleSleepWakeAlarm(enabled: Boolean) {
        val current = latestSleep
        val updated = if (enabled) {
            current.copy(enabled = true, wakeAlarmEnabled = true)
        } else {
            current.copy(wakeAlarmEnabled = false)
        }
        saveSleepSchedule(
            schedule = updated,
            customToast = if (enabled) buildSleepToast(updated) else "已关闭起床响铃"
        )
    }

    fun quickUpdateSleepBedtime(hour: Int, minute: Int) {
        val updated = latestSleep.copy(
            enabled = true,
            bedtimeHour = hour.coerceIn(0, 23),
            bedtimeMinute = minute.coerceIn(0, 59)
        )
        saveSleepSchedule(updated)
    }

    fun quickUpdateSleepWakeTime(hour: Int, minute: Int) {
        val updated = latestSleep.copy(
            enabled = true,
            wakeAlarmEnabled = true,
            wakeHour = hour.coerceIn(0, 23),
            wakeMinute = minute.coerceIn(0, 59)
        )
        saveSleepSchedule(updated)
    }

    fun cancelSleepSnooze() {
        AlarmScheduler.cancelSnooze(container.appContext, SleepSchedule.SLEEP_WAKE_ALARM_ID)
        _uiState.update { it.copy(statusMessage = "已取消稍后提醒") }
    }

    fun toggleSleepSkipNext() {
        val current = latestSleep
        if (!current.enabled) return
        val newSkipIso = if (current.skipNextWakeDateIso != null) {
            null
        } else {
            container.alarmScheduleCalculator.computeRawNextWakeDate(current)?.toString()
        }
        val updated = current.copy(skipNextWakeDateIso = newSkipIso)
        saveSleepSchedule(
            schedule = updated,
            customToast = if (newSkipIso != null) {
                "已跳过 $newSkipIso 的就寝与起床"
            } else {
                "已恢复正常作息提醒"
            }
        )
    }

    fun sendTestBedtimeReminder(schedule: SleepSchedule) {
        com.chronoday.app.alarm.AlarmTriggerReceiver.sendTestBedtimeNotification(container.appContext, schedule)
        _uiState.update { it.copy(statusMessage = "已发送一条测试就寝提醒") }
    }

    private fun buildSleepToast(schedule: SleepSchedule): String {
        if (!schedule.enabled) return "已关闭作息管理"
        val nextWake = container.alarmScheduleCalculator.computeNextWakeAlarm(schedule)
        return when {
            nextWake != null -> "作息已开启 · ${nextWake.countdownText}"
            schedule.bedtimeRemindMinutesBefore >= 0 -> "已开启就寝提醒（${schedule.formattedBedtime()}）"
            else -> "作息设置已保存"
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun previewNextTrigger(draft: AlarmItem): NextAlarmResult? {
        return container.alarmScheduleCalculator.computeNextTrigger(draft)
    }

    companion object {
        private val SNOOZE_TIME_FORMATTER: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm")

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AlarmViewModel(container) as T
                }
            }
    }
}
