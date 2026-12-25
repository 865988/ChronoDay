package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable
import java.time.LocalDate

enum class HolidayBadge {
    NONE,
    REST, // 休
    WORK  // 班
}

@Serializable
data class HolidayOverrideEntry(
    val date: String,
    val name: String,
    val isOffDay: Boolean
)

@Serializable
data class HolidayOverrideFile(
    val schemaVersion: Int = 1,
    val entries: List<HolidayOverrideEntry> = emptyList()
)

data class CalendarDayInfo(
    val date: LocalDate,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val isWeekend: Boolean,
    /** 网格格子下方的精简显示文本：优先节日 > 节气 > 农历初一月份 > 农历日 */
    val shortLabel: String,
    /** 是否为突出显示标签（节日或节气） */
    val isHighlightLabel: Boolean,
    /** 农历完整文本，例如 "冬月廿六" */
    val lunarMonthDayText: String,
    /** 农历年份干支与生肖，例如 "丙午年(马)" */
    val lunarYearText: String,
    /** 星期文本，例如 "星期六" */
    val weekDayText: String,
    /** 二十四节气（当天无节气则 null） */
    val solarTerm: String?,
    /** 传统节日/公历节日列表 */
    val festivals: List<String>,
    /** 法定节假日或调休角标 */
    val holidayBadge: HolidayBadge,
    /** 法定节假日名称（若有） */
    val holidayName: String?
)

data class MonthGrid(
    val year: Int,
    val month: Int,
    val days: List<CalendarDayInfo>
)

data class ShichenAlmanac(
    val zhi: String,
    val timeRange: String,
    val ganZhi: String,
    val luck: String,
    val tianShen: String,
    val yi: List<String>,
    val ji: List<String>,
    val chongSha: String
)

data class DayAlmanacInfo(
    val ganZhiText: String,
    val naYin: String,
    val tianShen: String,
    val tianShenType: String,
    val tianShenLuck: String,
    val zhiXing: String,
    val yi: List<String>,
    val ji: List<String>,
    val chongSha: String,
    val positionCai: String,
    val positionXi: String,
    val positionFu: String,
    val pengZu: String,
    val xiuText: String,
    val jiShen: List<String>,
    val xiongSha: List<String>,
    val taiShen: String,
    val shichens: List<ShichenAlmanac>
)

