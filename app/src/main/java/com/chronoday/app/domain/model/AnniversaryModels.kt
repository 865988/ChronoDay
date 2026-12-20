package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
enum class AnniversaryMode(val label: String) {
    COUNTDOWN("倒数日"),
    COUNTUP("正数日")
}

@Serializable
enum class RepeatType(val label: String) {
    NONE("不重复"),
    YEARLY("每年"),
    MONTHLY("每月")
}

@Serializable
enum class AnniversaryCategory(val label: String, val defaultColorHex: Long) {
    GRADUATION("毕业", 0xFF6B8BA4),
    LOVE("恋爱婚姻", 0xFFC48B9F),
    BIRTHDAY("生日", 0xFFC49A76),
    WORK("工作学习", 0xFF7A9E87),
    LIFE("生活", 0xFF9A8EB8),
    CUSTOM("自定义", 0xFF7E8794)
}

@Serializable
enum class DisplayFormat(val label: String) {
    DAYS_ONLY("纯天数"),
    YMD("年月日")
}

@Serializable
data class Anniversary(
    val id: Long = 0L,
    val title: String,
    val note: String = "",
    /** ISO yyyy-MM-dd: 基准公历日期（农历模式下为首次对应的公历日期） */
    val targetDateIso: String,
    val isLunar: Boolean = false,
    val lunarYear: Int? = null,
    val lunarMonth: Int? = null,
    val lunarDay: Int? = null,
    val isLeapMonth: Boolean = false,
    val mode: AnniversaryMode = AnniversaryMode.COUNTDOWN,
    val repeatType: RepeatType = RepeatType.NONE,
    val category: AnniversaryCategory = AnniversaryCategory.LIFE,
    val displayFormat: DisplayFormat = DisplayFormat.DAYS_ONLY,
    val isPinned: Boolean = false,
    val colorHex: Long = category.defaultColorHex,
    val reminderEnabled: Boolean = false,
    val reminderDaysBefore: Int = 0,
    /** 单独设置的提醒时分；为 null 时跟随全局设置中的默认纪念日提醒时间 */
    val reminderHour: Int? = null,
    val reminderMinute: Int? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class AnniversaryComputed(
    val anniversary: Anniversary,
    /** 当前有效目标/起始公历日期（对于重复事件为下一次触发日） */
    val effectiveDate: LocalDate,
    /** 有符号天数：正数日时为已过天数(>=0)，倒数日时为剩余天数(>=0表示未来，<0表示已过) */
    val signedDays: Long,
    /** 绝对天数 */
    val absoluteDays: Long,
    /** 前缀标签，例如 "还有" / "已经" / "已过" / "就是今天" */
    val prefixLabel: String,
    /** 主数值显示文本，例如 "128 天" 或 "3 年 5 个月 2 天" */
    val primaryDisplayText: String,
    /** 副格式展示（如果主格式是纯天数则副格式是年月日，反之亦然） */
    val secondaryDisplayText: String,
    /** 日期描述（含农历标注） */
    val dateDescription: String,
    val isToday: Boolean,
    /** 正数日里程碑预告（如「再过 36 天满 1300 天」） */
    val milestoneHint: String? = null
)
