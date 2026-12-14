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
    const val CHANNEL_WEATHER = "chronoday_weather_v2"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
                description = "记事本单次与每日清单定时提醒"
                setSound(soundUri, audioAttrs)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_WEATHER,
                "早安天气播报",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "每日早安天气、降温与气象预警播报"
                setSound(soundUri, audioAttrs)
                enableVibration(true)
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

    fun sendWeatherNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ): Boolean = sendHighPriorityNotification(
        context = context,
        channelId = CHANNEL_WEATHER,
        tabRoute = "weather",
        notificationId = notificationId,
        title = title,
        body = body
    )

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

        val intent = MainActivity.createOpenTabIntent(context, tabRoute)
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
