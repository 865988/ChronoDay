package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.alarm.SleepScheduleStore
import com.chronoday.app.data.sync.WebDavConfigStore

/**
 * 每日静默 WebDAV 自动备份任务（依赖网络连接，自动保留云端最近 5 份历史快照）。
 */
class WebDavSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ChronoDayApplication ?: return Result.success()
        val config = WebDavConfigStore.get(applicationContext)
        if (!config.autoSyncEnabled || !config.isConfigured) {
            return Result.success()
        }

        val container = app.container
        return runCatching {
            val anniversaries = container.anniversaryRepository.getAllOnce()
            val cities = container.cityRepository.getAllOnce()
            val notes = container.noteRepository.getAllNotesOnce()
            val templates = container.noteRepository.getAllCustomTemplatesOnce()
            val alarms = container.alarmRepository.getAllOnce()
            val sleepSchedule = SleepScheduleStore.get(applicationContext)
            val prefs = container.preferencesRepository.getPreferencesOnce()
            val json = container.backupManager.exportToJson(
                anniversaries = anniversaries,
                cities = cities,
                preferences = prefs,
                includeApiKey = config.includeApiKey,
                notes = notes,
                customNoteTemplates = templates,
                alarms = alarms,
                sleepSchedule = sleepSchedule
            )
            container.webDavSyncClient.uploadBackup(config, json).fold(
                onSuccess = { fileName ->
                    WebDavConfigStore.recordSyncResult(applicationContext, "自动备份成功（$fileName）")
                    Result.success()
                },
                onFailure = { err ->
                    WebDavConfigStore.recordSyncResult(
                        applicationContext,
                        "自动备份失败：${err.message ?: "网络异常"}"
                    )
                    Result.retry()
                }
            )
        }.getOrElse {
            Result.retry()
        }
    }
}
