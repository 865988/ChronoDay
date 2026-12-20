package com.chronoday.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val hour: Int,
    val minute: Int,
    val second: Int = 0,
    val label: String,
    val enabled: Boolean,
    val repeatMode: String,
    val weekdaysMask: Int,
    val bigWeekAnchorEpochDay: Long,
    val ringtoneUri: String,
    val ringtoneTitle: String,
    val vibrate: Boolean,
    val crescendo: Boolean,
    val snoozeMinutes: Int,
    val skipNextDateIso: String?,
    val sortOrder: Int = 0
) {
    fun toDomain(): AlarmItem = AlarmItem(
        id = id,
        hour = hour,
        minute = minute,
        second = second,
        label = label,
        enabled = enabled,
        repeatMode = runCatching { AlarmRepeatMode.valueOf(repeatMode) }
            .getOrDefault(AlarmRepeatMode.CHINA_WORKDAY),
        weekdaysMask = weekdaysMask,
        bigWeekAnchorEpochDay = bigWeekAnchorEpochDay,
        ringtoneUri = ringtoneUri,
        ringtoneTitle = ringtoneTitle,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        skipNextDateIso = skipNextDateIso,
        sortOrder = sortOrder
    )

    companion object {
        fun fromDomain(item: AlarmItem): AlarmEntity = AlarmEntity(
            id = item.id,
            hour = item.hour,
            minute = item.minute,
            second = item.second,
            label = item.label,
            enabled = item.enabled,
            repeatMode = item.repeatMode.name,
            weekdaysMask = item.weekdaysMask,
            bigWeekAnchorEpochDay = item.bigWeekAnchorEpochDay,
            ringtoneUri = item.ringtoneUri,
            ringtoneTitle = item.ringtoneTitle,
            vibrate = item.vibrate,
            crescendo = item.crescendo,
            snoozeMinutes = item.snoozeMinutes,
            skipNextDateIso = item.skipNextDateIso,
            sortOrder = item.sortOrder
        )
    }
}
