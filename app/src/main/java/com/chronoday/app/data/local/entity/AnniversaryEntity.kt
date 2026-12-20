package com.chronoday.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryCategory
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.DisplayFormat
import com.chronoday.app.domain.model.RepeatType

@Entity(tableName = "anniversaries")
data class AnniversaryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    val targetDateIso: String,
    val isLunar: Boolean = false,
    val lunarYear: Int? = null,
    val lunarMonth: Int? = null,
    val lunarDay: Int? = null,
    val isLeapMonth: Boolean = false,
    val mode: String = AnniversaryMode.COUNTDOWN.name,
    val repeatType: String = RepeatType.NONE.name,
    val category: String = AnniversaryCategory.LIFE.name,
    val displayFormat: String = DisplayFormat.DAYS_ONLY.name,
    val isPinned: Boolean = false,
    val colorHex: Long = AnniversaryCategory.LIFE.defaultColorHex,
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 0,
    val reminderHour: Int? = null,
    val reminderMinute: Int? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

fun AnniversaryEntity.toDomain(): Anniversary = Anniversary(
    id = id,
    title = title,
    note = note,
    targetDateIso = targetDateIso,
    isLunar = isLunar,
    lunarYear = lunarYear,
    lunarMonth = lunarMonth,
    lunarDay = lunarDay,
    isLeapMonth = isLeapMonth,
    mode = runCatching { AnniversaryMode.valueOf(mode) }.getOrDefault(AnniversaryMode.COUNTDOWN),
    repeatType = runCatching { RepeatType.valueOf(repeatType) }.getOrDefault(RepeatType.NONE),
    category = runCatching { AnniversaryCategory.valueOf(category) }.getOrDefault(AnniversaryCategory.LIFE),
    displayFormat = runCatching { DisplayFormat.valueOf(displayFormat) }.getOrDefault(DisplayFormat.DAYS_ONLY),
    isPinned = isPinned,
    colorHex = colorHex,
    reminderEnabled = reminderEnabled,
    reminderDaysBefore = reminderDaysBefore,
    reminderHour = reminderHour,
    reminderMinute = reminderMinute,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun Anniversary.toEntity(): AnniversaryEntity = AnniversaryEntity(
    id = id,
    title = title,
    note = note,
    targetDateIso = targetDateIso,
    isLunar = isLunar,
    lunarYear = lunarYear,
    lunarMonth = lunarMonth,
    lunarDay = lunarDay,
    isLeapMonth = isLeapMonth,
    mode = mode.name,
    repeatType = repeatType.name,
    category = category.name,
    displayFormat = displayFormat.name,
    isPinned = isPinned,
    colorHex = colorHex,
    reminderEnabled = reminderEnabled,
    reminderDaysBefore = reminderDaysBefore,
    reminderHour = reminderHour,
    reminderMinute = reminderMinute,
    sortOrder = sortOrder,
    createdAt = createdAt,
    updatedAt = updatedAt
)
