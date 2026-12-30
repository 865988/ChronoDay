package com.chronoday.app.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.chronoday.app.MainActivity
import com.chronoday.app.R

object NotificationHelper {
    const val CHANNEL_ANNIVERSARY = "chronoday_anniversary_v2"
    const val CHANNEL_NOTE = "chronoday_note_v2"
    const val CHANNEL_WEATHER = "chronoday_weather_silent_v3"
    private const val LEGACY_CHANNEL_WEATHER = "chronoday_weather_v2"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_WEATHER) }
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(
                CHANNEL_ANNIVERSARY,
                context.getString(R.string.notification_channel_anniversary),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_anniversary_desc)
                setSound(soundUri, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_NOTE,
                "记事本定时提醒",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "记事本周期与待办事项定时提醒"
                setSound(soundUri, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_WEATHER,
                "早安天气播报",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "随作息起床时间推送今日天气与降温提醒，无提示音、无震动"
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun sendAnniversaryNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean = sendHighPriorityNotification(
        context = context,
        channelId = CHANNEL_ANNIVERSARY,
        tabRoute = "anniversary",
        notificationId = notificationId,
        title = title,
        body = body
    )

    fun sendNoteNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean = sendHighPriorityNotification(
        context = context,
        channelId = CHANNEL_NOTE,
        tabRoute = "notes",
        notificationId = notificationId,
        title = title,
        body = body
    )

    fun todoNotificationId(noteId: Long, itemId: String): Int {
        val hash = (noteId * 31L + itemId.hashCode().toLong()) and 0x7FFFFFFFL
        return 40000 + (hash % 9000L).toInt()
    }

    fun cancelTodoNotification(context: Context, noteId: Long, itemId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(todoNotificationId(noteId, itemId))
        }
    }

    fun sendTodoNotification(
        context: Context,
        notificationId: Int,
        noteId: Long,
        itemId: String,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val openIntent = MainActivity.createOpenTabIntent(
            context = context,
            tabRoute = "notes",
            notifTitle = title,
            notifBody = body,
            notifType = "notes"
        )
        val openPending = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = android.content.Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_COMPLETE_NOTE_TODO
            putExtra(ReminderAlarmReceiver.EXTRA_NOTE_ID, noteId)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_ITEM_ID, itemId)
            putExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        val completePending = PendingIntent.getBroadcast(
            context,
            notificationId + 50000,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = android.content.Intent(context, ReminderAlarmReceiver::class.java).apply {
            action = ReminderAlarmReceiver.ACTION_SNOOZE_NOTE_TODO
            putExtra(ReminderAlarmReceiver.EXTRA_NOTE_ID, noteId)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_ITEM_ID, itemId)
            putExtra(ReminderAlarmReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_TITLE, title)
            putExtra(ReminderAlarmReceiver.EXTRA_TODO_BODY, body)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notificationId + 80000,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_NOTE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openPending)
            .addAction(0, "标记已完成", completePending)
            .addAction(0, "10分钟后", snoozePending)
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
        return true
    }

    fun sendWeatherNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val intent = MainActivity.createOpenTabIntent(
            context = context,
            tabRoute = "weather",
            notifTitle = title,
            notifBody = body,
            notifType = "weather"
        )
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_WEATHER)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
        return true
    }

    private fun sendHighPriorityNotification(
        context: Context,
        channelId: String,
        tabRoute: String,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val intent = MainActivity.createOpenTabIntent(
            context = context,
            tabRoute = tabRoute,
            notifTitle = title,
            notifBody = body,
            notifType = tabRoute
        )
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
        return true
    }
}
