package com.chronoday.app.domain.anniversary

import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.DisplayFormat
import com.chronoday.app.domain.model.RepeatType
import java.time.LocalDate
import java.time.Period
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * 纪念日 / 倒数日 / 正数日（如毕业天数）核心计算引擎。
 * 支持公历与农历日期、每年/每月重复、纯天数与年月日双格式以及月历映射。
 */
class AnniversaryCalculator(
    private val lunarEngine: LunarCalendarEngine
) {
    fun compute(
        anniversary: Anniversary,
        today: LocalDate = LocalDate.now()
    ): AnniversaryComputed {
        val baseDate = resolveBaseSolarDate(anniversary)
        val effectiveDate = when (anniversary.mode) {
            AnniversaryMode.COUNTUP -> baseDate
            AnniversaryMode.COUNTDOWN -> resolveNextOccurrence(anniversary, baseDate, today)
        }

        val daysBetween = ChronoUnit.DAYS.between(today, effectiveDate)
        val signedDays: Long
        val prefixLabel: String
        val isToday: Boolean

        when (anniversary.mode) {
            AnniversaryMode.COUNTUP -> {
                // 正数日：today - startDate，大于等于 0 表示已经过去多少天
                signedDays = ChronoUnit.DAYS.between(effectiveDate, today)
                isToday = signedDays == 0L
                prefixLabel = when {
                    signedDays > 0L -> "已经"
                    signedDays == 0L -> "就是今天"
                    else -> "距开始还有"
                }
            }

            AnniversaryMode.COUNTDOWN -> {
                // 倒数日：effectiveDate - today
                signedDays = daysBetween
                isToday = signedDays == 0L
                prefixLabel = when {
                    signedDays > 0L -> "还有"
                    signedDays == 0L -> "就是今天"
                    else -> "已过"
                }
            }
        }

        val absDays = abs(signedDays)
        val daysOnlyText = if (isToday) "0 天" else "$absDays 天"
        val ymdText = formatPeriodYmd(today, effectiveDate)

        val primaryText = when (anniversary.displayFormat) {
            DisplayFormat.DAYS_ONLY -> daysOnlyText
            DisplayFormat.YMD -> ymdText
        }
        val secondaryText = when (anniversary.displayFormat) {
            DisplayFormat.DAYS_ONLY -> ymdText
            DisplayFormat.YMD -> daysOnlyText
        }

        val dateDescription = buildDateDescription(anniversary, effectiveDate)
        val milestoneHint = if (anniversary.mode == AnniversaryMode.COUNTUP && signedDays >= 0L) {
            computeMilestoneHint(signedDays)
        } else {
            null
        }

        return AnniversaryComputed(
            anniversary = anniversary,
            effectiveDate = effectiveDate,
            signedDays = signedDays,
            absoluteDays = absDays,
            prefixLabel = prefixLabel,
            primaryDisplayText = primaryText,
            secondaryDisplayText = secondaryText,
            dateDescription = dateDescription,
            isToday = isToday,
            milestoneHint = milestoneHint
        )
    }

    private fun computeMilestoneHint(elapsedDays: Long): String? {
        if (elapsedDays <= 0L) return null
        if (elapsedDays % 100L == 0L) {
            return "今天正好满 $elapsedDays 天！"
        }
        val nextHundred = ((elapsedDays / 100L) + 1L) * 100L
        val remaining = nextHundred - elapsedDays
        return "再过 $remaining 天满 $nextHundred 天"
    }

    /**
     * 将纪念日列表映射到指定月份的每一天（用于在万年历月视图上高亮圆点）
     */
    fun mapAnniversariesToMonth(
        anniversaries: List<Anniversary>,
        year: Int,
        month: Int
    ): Map<LocalDate, List<Anniversary>> {
        val ym = YearMonth.of(year, month)
        val monthStart = ym.atDay(1)
        val monthEnd = ym.atEndOfMonth()
        val result = mutableMapOf<LocalDate, MutableList<Anniversary>>()

        for (item in anniversaries) {
            val hits = findOccurrencesInRange(item, monthStart, monthEnd)
            for (hit in hits) {
                result.getOrPut(hit) { mutableListOf() }.add(item)
            }
        }
        return result
    }

    /**
     * 判断该纪念日今天是否需要发送本地提醒
     */
    fun shouldRemindToday(
        anniversary: Anniversary,
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (!anniversary.reminderEnabled) return false
        val computed = compute(anniversary, today)
        val daysBefore = anniversary.reminderDaysBefore.coerceAtLeast(0).toLong()
        return when (anniversary.mode) {
            AnniversaryMode.COUNTDOWN ->
                computed.signedDays == daysBefore || (daysBefore > 0L && computed.signedDays == 0L)
            AnniversaryMode.COUNTUP -> {
                // 正数日：在提前 N 天以及周年当天（0 天）均触发提醒
                val checkDates = if (daysBefore > 0L) listOf(today.plusDays(daysBefore), today) else listOf(today)
                checkDates.any { targetTrigger ->
                    findOccurrencesInRange(
                        anniversary.copy(repeatType = RepeatType.YEARLY),
                        targetTrigger,
                        targetTrigger
                    ).isNotEmpty()
                }
            }
        }
    }

    private fun resolveBaseSolarDate(anniversary: Anniversary): LocalDate {
        if (anniversary.isLunar && anniversary.lunarYear != null && anniversary.lunarMonth != null && anniversary.lunarDay != null) {
            return runCatching {
                lunarEngine.lunarToSolar(
                    lunarYear = anniversary.lunarYear,
                    lunarMonth = anniversary.lunarMonth,
                    lunarDay = anniversary.lunarDay,
                    isLeapMonth = anniversary.isLeapMonth
                )
            }.getOrElse { parseIsoDateSafe(anniversary.targetDateIso) }
        }
        return parseIsoDateSafe(anniversary.targetDateIso)
    }

    private fun resolveNextOccurrence(
        anniversary: Anniversary,
        baseDate: LocalDate,
        today: LocalDate
    ): LocalDate {
        return when (anniversary.repeatType) {
            RepeatType.NONE -> baseDate

            RepeatType.YEARLY -> {
                if (anniversary.isLunar && anniversary.lunarMonth != null && anniversary.lunarDay != null) {
                    var candidateLunarYear = lunarEngine.solarToLunarParts(today).year - 1
                    repeat(4) {
                        val candidate = lunarEngine.lunarToSolar(
                            lunarYear = candidateLunarYear,
                            lunarMonth = anniversary.lunarMonth,
                            lunarDay = anniversary.lunarDay,
                            isLeapMonth = anniversary.isLeapMonth
                        )
                        if (!candidate.isBefore(today)) return candidate
                        candidateLunarYear++
                    }
                    baseDate
                } else {
                    var year = today.year
                    var candidate = clampGregorianDate(year, baseDate.monthValue, baseDate.dayOfMonth)
                    if (candidate.isBefore(today)) {
                        year += 1
                        candidate = clampGregorianDate(year, baseDate.monthValue, baseDate.dayOfMonth)
                    }
                    candidate
                }
            }

            RepeatType.MONTHLY -> {
                var ym = YearMonth.from(today)
                var candidate = clampGregorianDate(ym.year, ym.monthValue, baseDate.dayOfMonth)
                if (candidate.isBefore(today)) {
                    ym = ym.plusMonths(1)
                    candidate = clampGregorianDate(ym.year, ym.monthValue, baseDate.dayOfMonth)
                }
                candidate
            }
        }
    }

    private fun findOccurrencesInRange(
        anniversary: Anniversary,
        start: LocalDate,
        end: LocalDate
    ): List<LocalDate> {
        val baseDate = resolveBaseSolarDate(anniversary)
        val hits = mutableListOf<LocalDate>()

        when (anniversary.repeatType) {
            RepeatType.NONE -> {
                if (!baseDate.isBefore(start) && !baseDate.isAfter(end)) {
                    hits.add(baseDate)
                }
            }

            RepeatType.YEARLY -> {
                if (anniversary.isLunar && anniversary.lunarMonth != null && anniversary.lunarDay != null) {
                    for (lunarYear in (start.year - 1)..(end.year + 1)) {
                        val solar = runCatching {
                            lunarEngine.lunarToSolar(
                                lunarYear = lunarYear,
                                lunarMonth = anniversary.lunarMonth,
                                lunarDay = anniversary.lunarDay,
                                isLeapMonth = anniversary.isLeapMonth
                            )
                        }.getOrNull() ?: continue
                        if (!solar.isBefore(start) && !solar.isAfter(end)) {
                            hits.add(solar)
                        }
                    }
                } else {
                    for (y in start.year..end.year) {
                        val candidate = clampGregorianDate(y, baseDate.monthValue, baseDate.dayOfMonth)
                        if (!candidate.isBefore(start) && !candidate.isAfter(end)) {
                            hits.add(candidate)
                        }
                    }
                }
            }

            RepeatType.MONTHLY -> {
                var ym = YearMonth.from(start)
                val endYm = YearMonth.from(end)
                while (!ym.isAfter(endYm)) {
                    val candidate = clampGregorianDate(ym.year, ym.monthValue, baseDate.dayOfMonth)
                    if (!candidate.isBefore(start) && !candidate.isAfter(end)) {
                        hits.add(candidate)
                    }
                    ym = ym.plusMonths(1)
                }
            }
        }
        return hits.distinct()
    }

    private fun buildDateDescription(anniversary: Anniversary, effectiveDate: LocalDate): String {
        val solarStr = "${effectiveDate.year}-${effectiveDate.monthValue.toString().padStart(2, '0')}-${effectiveDate.dayOfMonth.toString().padStart(2, '0')}"
        return if (anniversary.isLunar && anniversary.lunarMonth != null && anniversary.lunarDay != null) {
            val lunarLabel = lunarEngine.formatLunarMonthDay(
                anniversary.lunarMonth,
                anniversary.lunarDay,
                anniversary.isLeapMonth
            )
            "农历 $lunarLabel ($solarStr)"
        } else {
            solarStr
        }
    }

    companion object {
        fun clampGregorianDate(year: Int, month: Int, day: Int): LocalDate {
            val maxDay = YearMonth.of(year, month).lengthOfMonth()
            return LocalDate.of(year, month, day.coerceIn(1, maxDay))
        }

        fun parseIsoDateSafe(iso: String): LocalDate {
            return runCatching { LocalDate.parse(iso) }.getOrElse { LocalDate.now() }
        }

        fun formatPeriodYmd(dateA: LocalDate, dateB: LocalDate): String {
            if (dateA == dateB) return "就是今天"
            val earlier = if (dateA.isBefore(dateB)) dateA else dateB
            val later = if (dateA.isBefore(dateB)) dateB else dateA
            val period = Period.between(earlier, later)
            val parts = buildList {
                if (period.years > 0) add("${period.years} 年")
                if (period.months > 0) add("${period.months} 个月")
                if (period.days > 0) add("${period.days} 天")
            }
            return parts.joinToString(" ").ifBlank { "0 天" }
        }
    }
}
