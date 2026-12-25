package com.chronoday.app.domain.calendar

import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.HolidayOverrideEntry
import com.chronoday.app.domain.model.HolidayOverrideFile
import com.chronoday.app.domain.model.MonthGrid
import com.nlf.calendar.Lunar
import com.nlf.calendar.LunarYear
import com.nlf.calendar.Solar
import com.nlf.calendar.util.HolidayUtil
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/**
 * 现代清爽万年历核心引擎：
 * 基于 cn.6tail:lunar 提供公农历互转、二十四节气、传统与公历节日、以及中国法定节假日/调休角标。
 * 不包含老黄历宜忌/冲煞等择吉内容。
 */
class LunarCalendarEngine(
    holidayOverrides: List<HolidayOverrideEntry> = emptyList()
) {
    private val overrideMap: Map<LocalDate, HolidayOverrideEntry> = holidayOverrides.mapNotNull { entry ->
        runCatching { LocalDate.parse(entry.date) to entry }.getOrNull()
    }.toMap()

    private val monthGridCache = java.util.concurrent.ConcurrentHashMap<Triple<Int, Int, LocalDate>, MonthGrid>()

    fun getDayInfo(
        date: LocalDate,
        isCurrentMonth: Boolean = true,
        today: LocalDate = LocalDate.now()
    ): CalendarDayInfo {
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = solar.lunar

        val lunarMonthStr = "${lunar.monthInChinese}月"
        val lunarDayStr = lunar.dayInChinese
        val lunarMonthDayText = "$lunarMonthStr$lunarDayStr"
        val lunarYearText = "${lunar.yearInGanZhi}年(${lunar.yearShengXiao})"

        val solarTerm = lunar.jieQi?.takeIf { it.isNotBlank() }

        val combinedFestivals = buildList {
            lunar.festivals?.filter { it.isNotBlank() }?.forEach { add(it) }
            solar.festivals?.filter { it.isNotBlank() }?.forEach { fest ->
                if (!contains(fest)) add(fest)
            }
        }

        val (holidayBadge, holidayName) = resolveHoliday(date)

        val primaryFestival = combinedFestivals.firstOrNull()
        val shortLabel: String
        val isHighlightLabel: Boolean
        when {
            primaryFestival != null -> {
                shortLabel = primaryFestival.take(4)
                isHighlightLabel = true
            }
            solarTerm != null -> {
                shortLabel = solarTerm
                isHighlightLabel = true
            }
            lunar.day == 1 -> {
                shortLabel = lunarMonthStr
                isHighlightLabel = false
            }
            else -> {
                shortLabel = lunarDayStr
                isHighlightLabel = false
            }
        }

        val isWeekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY

        return CalendarDayInfo(
            date = date,
            isCurrentMonth = isCurrentMonth,
            isToday = date == today,
            isWeekend = isWeekend,
            shortLabel = shortLabel,
            isHighlightLabel = isHighlightLabel,
            lunarMonthDayText = lunarMonthDayText,
            lunarYearText = lunarYearText,
            weekDayText = formatChineseWeekDay(date.dayOfWeek),
            solarTerm = solarTerm,
            festivals = combinedFestivals,
            holidayBadge = holidayBadge,
            holidayName = holidayName
        )
    }

    /**
     * 按需计算单日的完整传统黄历与十二时辰吉凶（仅对当前选中日调用，不影响月历 42 格滑动性能）
     */
    fun getAlmanacInfo(date: LocalDate): com.chronoday.app.domain.model.DayAlmanacInfo {
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = solar.lunar

        val ganZhiText = "${lunar.yearInGanZhi}年 · ${lunar.monthInGanZhi}月 · ${lunar.dayInGanZhi}日"
        val naYin = lunar.dayNaYin.orEmpty()
        val tianShen = lunar.dayTianShen.orEmpty()
        val tianShenType = lunar.dayTianShenType.orEmpty()
        val tianShenLuck = lunar.dayTianShenLuck.orEmpty()
        val zhiXing = lunar.zhiXing.orEmpty()

        val yi = lunar.dayYi?.filter { it.isNotBlank() }.orEmpty()
        val ji = lunar.dayJi?.filter { it.isNotBlank() }.orEmpty()
        val chongSha = "冲${lunar.dayChongDesc.orEmpty()} 煞${lunar.daySha.orEmpty()}".trim()

        val positionCai = lunar.dayPositionCaiDesc.orEmpty()
        val positionXi = lunar.dayPositionXiDesc.orEmpty()
        val positionFu = lunar.dayPositionFuDesc.orEmpty()

        val pengZu = listOfNotNull(
            lunar.pengZuGan?.takeIf { it.isNotBlank() },
            lunar.pengZuZhi?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")

        val xiuText = "${lunar.xiu.orEmpty()}${lunar.zheng.orEmpty()}${lunar.animal.orEmpty()}" +
            (lunar.xiuLuck?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: "")

        val jiShen = lunar.dayJiShen?.filter { it.isNotBlank() }.orEmpty()
        val xiongSha = lunar.dayXiongSha?.filter { it.isNotBlank() }.orEmpty()
        val taiShen = lunar.dayPositionTai.orEmpty()

        val shichens = lunar.times.orEmpty().take(12).map { t ->
            com.chronoday.app.domain.model.ShichenAlmanac(
                zhi = t.zhi.orEmpty(),
                timeRange = "${t.minHm.orEmpty()}-${t.maxHm.orEmpty()}",
                ganZhi = t.ganZhi.orEmpty(),
                luck = t.tianShenLuck.orEmpty(),
                tianShen = t.tianShen.orEmpty(),
                yi = t.yi?.filter { it.isNotBlank() }.orEmpty(),
                ji = t.ji?.filter { it.isNotBlank() }.orEmpty(),
                chongSha = "冲${t.chongDesc.orEmpty()} 煞${t.sha.orEmpty()}".trim()
            )
        }

        return com.chronoday.app.domain.model.DayAlmanacInfo(
            ganZhiText = ganZhiText,
            naYin = naYin,
            tianShen = tianShen,
            tianShenType = tianShenType,
            tianShenLuck = tianShenLuck,
            zhiXing = zhiXing,
            yi = yi,
            ji = ji,
            chongSha = chongSha,
            positionCai = positionCai,
            positionXi = positionXi,
            positionFu = positionFu,
            pengZu = pengZu,
            xiuText = xiuText,
            jiShen = jiShen,
            xiongSha = xiongSha,
            taiShen = taiShen,
            shichens = shichens
        )
    }

    /**
     * 生成 6×7 = 42 天的月视图网格（周一起始：一二三四五六日）
     */
    fun getMonthGrid(
        year: Int,
        month: Int,
        today: LocalDate = LocalDate.now()
    ): MonthGrid {
        val key = Triple(year, month, today)
        monthGridCache[key]?.let { return it }

        val ym = YearMonth.of(year, month)
        val firstOfMonth = ym.atDay(1)
        // DayOfWeek.MONDAY.value == 1 -> offset 0; SUNDAY.value == 7 -> offset 6
        val leadingDays = firstOfMonth.dayOfWeek.value - 1
        val gridStart = firstOfMonth.minusDays(leadingDays.toLong())

        val days = (0 until 42).map { index ->
            val current = gridStart.plusDays(index.toLong())
            getDayInfo(
                date = current,
                isCurrentMonth = current.year == year && current.monthValue == month,
                today = today
            )
        }
        val grid = MonthGrid(year = year, month = month, days = days)
        if (monthGridCache.size >= 36) {
            monthGridCache.clear()
        }
        monthGridCache[key] = grid
        return grid
    }

    /**
     * 获取包含 anchorDate 所在自然周（周一至周日，共 7 天）的日历信息，用于首页周视图卡片
     */
    fun getWeekDays(
        anchorDate: LocalDate = LocalDate.now(),
        today: LocalDate = LocalDate.now()
    ): List<CalendarDayInfo> {
        val monday = anchorDate.minusDays((anchorDate.dayOfWeek.value - 1).toLong())
        return (0 until 7).map { offset ->
            val current = monday.plusDays(offset.toLong())
            getDayInfo(
                date = current,
                isCurrentMonth = current.monthValue == anchorDate.monthValue,
                today = today
            )
        }
    }

    /**
     * 查找未来 lookaheadDays 天内最近的节气或法定放假日（用于首页日历头部提示）
     */
    fun getNextHighlightDay(
        fromDate: LocalDate = LocalDate.now(),
        lookaheadDays: Int = 60
    ): Pair<String, Long>? {
        for (offset in 0L..lookaheadDays.toLong()) {
            val date = fromDate.plusDays(offset)
            val info = getDayInfo(date, true, fromDate)
            if (info.holidayBadge == HolidayBadge.REST && !info.holidayName.isNullOrBlank()) {
                return info.holidayName to offset
            }
            if (!info.solarTerm.isNullOrBlank()) {
                return info.solarTerm to offset
            }
        }
        return null
    }

    /**
     * 将农历年月日转换为公历 LocalDate（自动处理闰月与大小月边界）
     */
    fun lunarToSolar(
        lunarYear: Int,
        lunarMonth: Int,
        lunarDay: Int,
        isLeapMonth: Boolean = false
    ): LocalDate {
        val ly = LunarYear.fromYear(lunarYear)
        val actualLeap = ly.leapMonth
        val signedMonth = if (isLeapMonth && actualLeap == lunarMonth) -lunarMonth else lunarMonth
        val monthObj = ly.getMonth(signedMonth)
        val maxDay = monthObj?.dayCount ?: 29
        val clampedDay = lunarDay.coerceIn(1, maxDay)
        val lunar = Lunar.fromYmd(lunarYear, signedMonth, clampedDay)
        val solar = lunar.solar
        return LocalDate.of(solar.year, solar.month, solar.day)
    }

    /**
     * 获取公历日期对应的农历年月日四元组 (lunarYear, absMonth, day, isLeap)
     */
    fun solarToLunarParts(date: LocalDate): LunarParts {
        val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
        val rawMonth = lunar.month
        return LunarParts(
            year = lunar.year,
            month = kotlin.math.abs(rawMonth),
            day = lunar.day,
            isLeapMonth = rawMonth < 0,
            displayText = "${lunar.yearInGanZhi}年 ${lunar.monthInChinese}月${lunar.dayInChinese}"
        )
    }

    fun formatLunarMonthDay(month: Int, day: Int, isLeapMonth: Boolean = false): String {
        val prefix = if (isLeapMonth) "闰" else ""
        val monthNames = arrayOf("", "正", "二", "三", "四", "五", "六", "七", "八", "九", "十", "冬", "腊")
        val dayNames = arrayOf(
            "", "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
            "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
            "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十"
        )
        val mStr = monthNames.getOrElse(month.coerceIn(1, 12)) { month.toString() }
        val dStr = dayNames.getOrElse(day.coerceIn(1, 30)) { day.toString() }
        return "$prefix${mStr}月$dStr"
    }

    /**
     * 轻量查询单日法定节假日/调休角标（不计算公农历与节气，适用于全年假期扫描）
     */
    fun getHolidayInfo(date: LocalDate): Pair<HolidayBadge, String?> = resolveHoliday(date)

    private fun resolveHoliday(date: LocalDate): Pair<HolidayBadge, String?> {
        overrideMap[date]?.let { entry ->
            return (if (entry.isOffDay) HolidayBadge.REST else HolidayBadge.WORK) to entry.name
        }
        val builtin = HolidayUtil.getHoliday(date.year, date.monthValue, date.dayOfMonth)
        if (builtin != null) {
            val badge = if (builtin.isWork) HolidayBadge.WORK else HolidayBadge.REST
            return badge to builtin.name
        }
        return HolidayBadge.NONE to null
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun fromHolidayJson(rawJson: String?): LunarCalendarEngine {
            val entries = if (rawJson.isNullOrBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<HolidayOverrideFile>(rawJson).entries }
                    .getOrDefault(emptyList())
            }
            return LunarCalendarEngine(entries)
        }

        fun formatChineseWeekDay(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
            DayOfWeek.MONDAY -> "星期一"
            DayOfWeek.TUESDAY -> "星期二"
            DayOfWeek.WEDNESDAY -> "星期三"
            DayOfWeek.THURSDAY -> "星期四"
            DayOfWeek.FRIDAY -> "星期五"
            DayOfWeek.SATURDAY -> "星期六"
            DayOfWeek.SUNDAY -> "星期日"
        }
    }
}

data class LunarParts(
    val year: Int,
    val month: Int,
    val day: Int,
    val isLeapMonth: Boolean,
    val displayText: String
)
