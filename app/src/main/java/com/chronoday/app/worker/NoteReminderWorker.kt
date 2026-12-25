package com.chronoday.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 兜底检查记事本的周期性整体提醒与每条待办独立提醒（主链路已由精确闹钟调度器驱动）。
 */
class NoteReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        ReminderAlarmReceiver.runNoteReminderCheck(applicationContext)
        return Result.success()
    }
}
