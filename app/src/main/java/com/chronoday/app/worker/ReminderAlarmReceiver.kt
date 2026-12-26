package com.chronoday.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.NoteReminderType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * 接收纪念日每日提醒、记事本定时提醒、早安天气播报的精准 AlarmManager 广播。
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_ANNIVERSARY_REMINDER -> {
                        runAnniversaryCheck(context)
                        val app = context.applicationContext as? ChronoDayApplication
                        val prefs = app?.container?.preferencesRepository?.getPreferencesOnce()
                        if (prefs != null) {
                            ReminderAlarmScheduler.scheduleAnniversaryReminder(
                                context = context,
                                hour = prefs.reminderHour,
                                minute = prefs.reminderMinute,
                                forceNextDay = true
                            )
                        }
                    }
                    ACTION_NOTE_REMINDER -> {
                        runNoteReminderCheck(context)
                        val nextBase = LocalDateTime.now()
                            .truncatedTo(java.time.temporal.ChronoUnit.MINUTES)
                            .plusSeconds(1)
                        ReminderAlarmScheduler.scheduleNextNoteReminder(
                            context = context,
                            now = nextBase
                        )
                    }
                    ACTION_MORNING_WEATHER -> {
                        runMorningWeatherBriefing(context)
                        val app = context.applicationContext as? ChronoDayApplication
                        val prefs = app?.container?.preferencesRepository?.getPreferencesOnce()
                        if (prefs != null) {
                            ReminderAlarmScheduler.scheduleMorningWeather(
                                context = context,
                                enabled = prefs.morningWeatherAlertEnabled,
                                hour = prefs.morningWeatherHour,
                                minute = prefs.morningWeatherMinute,
                                forceNextDay = true
                            )
                        }
                    }
                    ACTION_COMPLETE_NOTE_TODO -> {
                        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, -1L)
                        val itemId = intent.getStringExtra(EXTRA_TODO_ITEM_ID).orEmpty()
                        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                        if (noteId > 0L && itemId.isNotBlank()) {
                            completeNoteTodoItem(context, noteId, itemId)
                            ReminderAlarmScheduler.cancelSnoozedTodoNotification(context, noteId, itemId)
                        }
                        if (notifId > 0) {
                            runCatching {
                                androidx.core.app.NotificationManagerCompat.from(context).cancel(notifId)
                            }
                        }
                    }
                    ACTION_SNOOZE_NOTE_TODO -> {
                        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, -1L)
                        val itemId = intent.getStringExtra(EXTRA_TODO_ITEM_ID).orEmpty()
                        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
                        val title = intent.getStringExtra(EXTRA_TODO_TITLE).orEmpty()
                        val body = intent.getStringExtra(EXTRA_TODO_BODY).orEmpty()
                        if (notifId > 0) {
                            runCatching {
                                androidx.core.app.NotificationManagerCompat.from(context).cancel(notifId)
                            }
                        }
                        if (noteId > 0L && itemId.isNotBlank()) {
                            ReminderAlarmScheduler.scheduleSnoozedTodoNotification(
                                context = context,
                                noteId = noteId,
                                itemId = itemId,
                                title = title,
                                body = body,
                                delayMinutes = 10
                            )
                        }
                    }
                    ACTION_FIRE_SNOOZED_TODO -> {
                        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, -1L)
                        val itemId = intent.getStringExtra(EXTRA_TODO_ITEM_ID).orEmpty()
                        val title = intent.getStringExtra(EXTRA_TODO_TITLE).orEmpty()
                        val body = intent.getStringExtra(EXTRA_TODO_BODY).orEmpty()
                        if (noteId > 0L && itemId.isNotBlank()) {
                            val app = context.applicationContext as? ChronoDayApplication
                            val notes = runCatching { app?.container?.noteRepository?.getAllNotesOnce() }
                                .getOrNull().orEmpty()
                            val targetNote = notes.firstOrNull { it.id == noteId }
                            val targetItem = targetNote?.checklist?.firstOrNull { it.id == itemId }
                            if (targetNote != null && targetItem != null && !targetItem.isChecked) {
                                val resolvedTitle = title.ifBlank { targetItem.text }
                                val resolvedBody = body.ifBlank {
                                    targetNote.content.trim().ifBlank { "点击「标记已完成」即可关闭提醒" }
                                }
                                NotificationHelper.sendTodoNotification(
                                    context = context,
                                    notificationId = NotificationHelper.todoNotificationId(noteId, itemId),
                                    noteId = noteId,
                                    itemId = itemId,
                                    title = resolvedTitle,
                                    body = resolvedBody
                                )
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_ANNIVERSARY_REMINDER = "com.chronoday.app.ACTION_ANNIVERSARY_REMINDER"
        const val ACTION_NOTE_REMINDER = "com.chronoday.app.ACTION_NOTE_REMINDER"
        const val ACTION_MORNING_WEATHER = "com.chronoday.app.ACTION_MORNING_WEATHER"
        const val ACTION_COMPLETE_NOTE_TODO = "com.chronoday.app.ACTION_COMPLETE_NOTE_TODO"
        const val ACTION_SNOOZE_NOTE_TODO = "com.chronoday.app.ACTION_SNOOZE_NOTE_TODO"
        const val ACTION_FIRE_SNOOZED_TODO = "com.chronoday.app.ACTION_FIRE_SNOOZED_TODO"
        const val EXTRA_NOTE_ID = "extra_note_id"
        const val EXTRA_TODO_ITEM_ID = "extra_todo_item_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_TODO_TITLE = "extra_todo_title"
        const val EXTRA_TODO_BODY = "extra_todo_body"
        private const val NOTE_FIRED_PREFS = "chronoday_note_reminder_fired"

        suspend fun runAnniversaryCheck(context: Context) {
            val app = context.applicationContext as? ChronoDayApplication ?: return
            val container = app.container
            val today = LocalDate.now()
            val now = LocalTime.now()
            val nowMinutes = now.hour * 60 + now.minute

            runCatching {
                ReminderAlarmScheduler.cleanupStaleAnniversaryKeys(context, today)
                val prefs = container.preferencesRepository.getPreferencesOnce()
                val items = container.anniversaryRepository.getAllOnce()
                for (item in items) {
                    if (!container.anniversaryCalculator.shouldRemindToday(item, today)) continue
                    if (ReminderAlarmScheduler.hasAnniversaryItemFiredToday(context, item.id, today)) continue

                    val targetHour = (item.reminderHour ?: prefs.reminderHour).coerceIn(0, 23)
                    val targetMinute = (item.reminderMinute ?: prefs.reminderMinute).coerceIn(0, 59)
                    val targetMinutes = targetHour * 60 + targetMinute
                    // 允许 1 分钟提前容差（兼容系统 AlarmManager 毫秒抖动），未到点则留待后续触发
                    if (nowMinutes < targetMinutes - 1) continue

                    val computed = container.anniversaryCalculator.compute(item, today)
                    val title = "时光天气 · ${item.title}"
                    val body = when (item.mode) {
                        AnniversaryMode.COUNTDOWN -> {
                            if (computed.isToday) {
                                "今天就是「${item.title}」！（${computed.dateDescription}）"
                            } else {
                                "距离「${item.title}」还有 ${computed.absoluteDays} 天（${computed.dateDescription}）"
                            }
                        }
                        AnniversaryMode.COUNTUP -> {
                            if (computed.isToday) {
                                "今天是「${item.title}」周年纪念日（已过 ${computed.primaryDisplayText}）"
                            } else {
                                "「${item.title}」已过 ${computed.primaryDisplayText}，周年纪念日将至！"
                            }
                        }
                    }
                    if (NotificationHelper.sendAnniversaryNotification(
                            context = context,
                            notificationId = 10000 + item.id.toInt(),
                            title = title,
                            body = body
                        )
                    ) {
                        ReminderAlarmScheduler.markAnniversaryItemFiredToday(context, item.id, today)
                    }
                }
            }
        }

        suspend fun runNoteReminderCheck(context: Context) {
            val app = context.applicationContext as? ChronoDayApplication ?: return
            val container = app.container
            val today = LocalDate.now()
            val todayEpoch = today.toEpochDay()

            // 若跨天，先执行每日清单自动重置
            resetDailyChecklistsIfNeeded(context, container, today)

            val notes = runCatching { container.noteRepository.getAllNotesOnce() }.getOrDefault(emptyList())
            if (notes.isEmpty()) return

            val now = LocalTime.now()
            val nowMinutes = now.hour * 60 + now.minute
            val sp = context.applicationContext.getSharedPreferences(NOTE_FIRED_PREFS, Context.MODE_PRIVATE)
            val staleKeys = sp.all.keys.filter { key ->
                val day = key.split("_").getOrNull(2)?.toLongOrNull()
                day != null && day < todayEpoch
            }
            if (staleKeys.isNotEmpty()) {
                sp.edit().apply { staleKeys.forEach { remove(it) } }.apply()
            }

            notes.forEach { note ->
                if (note.reminderType == NoteReminderType.NONE || !note.hasAnyReminderTime()) return@forEach
                if (!note.matchesDate(today)) return@forEach

                val hasTimedTodos = note.checklist.any { it.hasReminderTime }

                // 1. 整体提醒时间（仅在未给单条待办单独设时间时生效）
                if (!hasTimedTodos) {
                    note.reminderTimes.forEachIndexed { idx, time ->
                        val targetMinutes = time.hour * 60 + time.minute
                        val inWindow = nowMinutes in targetMinutes..(targetMinutes + 2)
                        if (!inWindow) return@forEachIndexed

                        val fireKey = "note_${note.id}_${todayEpoch}_${time.hour}_${time.minute}"
                        if (sp.getBoolean(fireKey, false)) return@forEachIndexed

                        val uncheckedCount = note.checklist.count { !it.isChecked }
                        val body = when {
                            note.checklist.isNotEmpty() && uncheckedCount > 0 ->
                                "${time.formatted()} · 还有 $uncheckedCount 项待完成（${note.checklist.firstOrNull { !it.isChecked }?.text.orEmpty()}）"
                            note.content.isNotBlank() ->
                                "${time.formatted()} · ${note.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(60).orEmpty()}"
                            else -> "${time.formatted()} · 点击打开记事本查看详情"
                        }
                        val sent = NotificationHelper.sendNoteNotification(
                            context = context,
                            notificationId = 30000 + ((note.id * 17 + idx) % 9000).toInt(),
                            title = "记事提醒",
                            body = body
                        )
                        if (sent) {
                            sp.edit().putBoolean(fireKey, true).apply()
                        }
                    }
                }

                // 2. 每条待办事项的独立提醒时间（严格到点触发、不提前抢跑；常驻通知栏直到勾选完成才消失）
                note.checklist.forEach { item ->
                    if (item.isChecked) return@forEach
                    val h = item.reminderHour ?: return@forEach
                    val m = item.reminderMinute ?: return@forEach
                    val targetMinutes = h * 60 + m
                    val inWindow = nowMinutes in targetMinutes..(targetMinutes + 2)
                    if (!inWindow) return@forEach

                    val fireKey = "todo_${note.id}_${todayEpoch}_${item.id}_${h}_${m}"
                    if (sp.getBoolean(fireKey, false)) return@forEach

                    val formattedTime = item.formattedReminderTime().orEmpty()
                    val remarks = note.content.trim()
                    val notifTitle = "$formattedTime · ${item.text}"
                    val notifBody = remarks.ifBlank { "点击「标记已完成」即可关闭提醒" }
                    val sent = NotificationHelper.sendTodoNotification(
                        context = context,
                        notificationId = NotificationHelper.todoNotificationId(note.id, item.id),
                        noteId = note.id,
                        itemId = item.id,
                        title = notifTitle,
                        body = notifBody
                    )
                    if (sent) {
                        sp.edit().putBoolean(fireKey, true).apply()
                    }
                }
            }
        }

        private suspend fun completeNoteTodoItem(context: Context, noteId: Long, itemId: String) {
            val app = context.applicationContext as? ChronoDayApplication ?: return
            val notes = runCatching { app.container.noteRepository.getAllNotesOnce() }.getOrDefault(emptyList())
            val target = notes.firstOrNull { it.id == noteId } ?: return
            val alreadyChecked = target.checklist.firstOrNull { it.id == itemId }?.isChecked == true
            if (!alreadyChecked) {
                runCatching { app.container.noteRepository.toggleChecklistItem(target, itemId) }
            }
        }

        suspend fun resetDailyChecklistsIfNeeded(
            context: Context,
            container: com.chronoday.app.di.AppContainer,
            today: LocalDate = LocalDate.now()
        ) {
            if (!NoteChecklistResetStore.shouldResetToday(context, today)) return
            val enabledIds = NoteChecklistResetStore.getEnabledIds(context)
            if (enabledIds.isNotEmpty()) {
                val notes = runCatching { container.noteRepository.getAllNotesOnce() }.getOrDefault(emptyList())
                notes.forEach { note ->
                    if (note.id in enabledIds &&
                        note.isPeriodic() &&
                        note.matchesDate(today) &&
                        note.checklist.any { it.isChecked }
                    ) {
                        val resetChecklist = note.checklist.map { it.copy(isChecked = false) }
                        runCatching { container.noteRepository.saveNote(note.copy(checklist = resetChecklist)) }
                    }
                }
            }
            NoteChecklistResetStore.markResetDone(context, today)
        }

        suspend fun runMorningWeatherBriefing(context: Context) {
            val app = context.applicationContext as? ChronoDayApplication ?: return
            val container = app.container
            val prefs = container.preferencesRepository.getPreferencesOnce()
            if (!prefs.morningWeatherAlertEnabled) return
            val today = LocalDate.now()
            if (ReminderAlarmScheduler.hasWeatherFiredToday(context, today)) return

            runCatching {
                val city = container.cityRepository.getDefaultCityOrNull() ?: return@runCatching
                val weather = container.weatherRepository.getWeather(city, prefs, forceRefresh = true).getOrNull()
                    ?: return@runCatching
                val todayDaily = weather.daily.firstOrNull()
                val range = if (todayDaily != null) {
                    "${todayDaily.tempMinC.roundToInt()}°~${todayDaily.tempMaxC.roundToInt()}°"
                } else {
                    "${weather.current.tempC.roundToInt()}°"
                }
                val title = "时光天气 · ${weather.cityName}今日 ${weather.current.conditionText} $range"
                val parts = buildList {
                    weather.alerts.firstOrNull()?.let { add("⚠️ ${it.title}") }
                    weather.yesterdayComparison?.let { cmp ->
                        if (cmp.diffMaxC <= -4.0 || cmp.diffMaxC >= 4.0) add(cmp.summary)
                    }
                    weather.minutelyPrecip?.summary?.takeIf { it.isNotBlank() && !it.contains("无降水") }?.let { add(it) }
                    weather.lifeIndices.firstOrNull { it.type == "3" }?.let { idx ->
                        add("穿衣：${idx.category}，${idx.description}")
                    }
                }
                val body = parts.joinToString("；").ifBlank {
                    "当前 ${weather.current.tempC.roundToInt()}°C，体感 ${weather.current.feelsLikeC.roundToInt()}°C，湿度 ${weather.current.humidityPercent}%。"
                }
                if (NotificationHelper.sendWeatherNotification(
                        context = context,
                        notificationId = 20001,
                        title = title,
                        body = body
                    )
                ) {
                    ReminderAlarmScheduler.markWeatherFiredToday(context, today)
                }
            }
        }
    }
}
