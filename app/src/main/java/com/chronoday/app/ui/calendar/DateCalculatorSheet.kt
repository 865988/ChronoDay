package com.chronoday.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chronoday.app.domain.anniversary.AnniversaryCalculator
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.ui.components.LunarDatePickerDialog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalculatorSheet(
    lunarEngine: LunarCalendarEngine,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by remember { mutableIntStateOf(0) } // 0 = 间隔天数, 1 = 日期推算

    // Mode 0 state
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusDays(100)) }
    var pickingFor by remember { mutableStateOf<String?>(null) }

    // Mode 1 state
    var baseDate by remember { mutableStateOf(LocalDate.now()) }
    var isForward by remember { mutableStateOf(true) }
    var byWorkdays by remember { mutableStateOf(false) }
    var daysInput by remember { mutableStateOf("100") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "日期计算器",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0 },
                    label = { Text("间隔天数计算") }
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1 },
                    label = { Text("前后日期推算") }
                )
            }

            if (mode == 0) {
                OutlinedButton(
                    onClick = { pickingFor = "start" },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val info = remember(startDate) { lunarEngine.getDayInfo(startDate) }
                    Text("开始日期：${startDate}（农历${info.lunarMonthDayText}）")
                }

                OutlinedButton(
                    onClick = { pickingFor = "end" },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val info = remember(endDate) { lunarEngine.getDayInfo(endDate) }
                    Text("结束日期：${endDate}（农历${info.lunarMonthDayText}）")
                }

                val diffDays = abs(ChronoUnit.DAYS.between(startDate, endDate))
                val ymd = AnniversaryCalculator.formatPeriodYmd(startDate, endDate)
                val weeks = diffDays / 7
                val remDays = diffDays % 7
                val workdayStats = remember(startDate, endDate) {
                    countWorkdaysBetween(startDate, endDate, lunarEngine)
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "相隔 $diffDays 天",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "约合：$ymd（${weeks} 周 ${remDays} 天）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Text(
                            text = "工作日 ${workdayStats.workdays} 天 · 休息日 ${workdayStats.restDays} 天" +
                                if (workdayStats.isExactHolidayAware) "（含法定节假日/调休）" else "（按周一至周五估算）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.92f)
                        )
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { pickingFor = "base" },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val info = remember(baseDate) { lunarEngine.getDayInfo(baseDate) }
                    Text("基准日期：${baseDate}（农历${info.lunarMonthDayText}）")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isForward,
                        onClick = { isForward = true },
                        label = { Text("往后 (+)") }
                    )
                    FilterChip(
                        selected = !isForward,
                        onClick = { isForward = false },
                        label = { Text("往前 (-)") }
                    )
                    FilterChip(
                        selected = !byWorkdays,
                        onClick = { byWorkdays = false },
                        label = { Text("自然日") }
                    )
                    FilterChip(
                        selected = byWorkdays,
                        onClick = { byWorkdays = true },
                        label = { Text("工作日") }
                    )
                }

                OutlinedTextField(
                    value = daysInput,
                    onValueChange = { txt -> daysInput = txt.filter { it.isDigit() }.take(5) },
                    label = { Text(if (byWorkdays) "工作日天数（含法定节假日/调休）" else "自然日天数（如 100、365）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                val offset = (daysInput.toLongOrNull() ?: 0L).coerceAtMost(if (byWorkdays) 3000L else 36500L)
                val target = remember(baseDate, isForward, byWorkdays, offset) {
                    if (byWorkdays) {
                        addWorkdays(baseDate, offset, isForward, lunarEngine)
                    } else {
                        if (isForward) baseDate.plusDays(offset) else baseDate.minusDays(offset)
                    }
                }
                val naturalSpan = abs(ChronoUnit.DAYS.between(baseDate, target))
                val targetInfo = remember(target) { lunarEngine.getDayInfo(target) }
                val holidayText = when (targetInfo.holidayBadge) {
                    HolidayBadge.REST -> " · ${targetInfo.holidayName ?: ""}放假"
                    HolidayBadge.WORK -> " · 调休上班"
                    HolidayBadge.NONE -> ""
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${target.year}年${target.monthValue}月${target.dayOfMonth}日 ${targetInfo.weekDayText}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${targetInfo.lunarYearText} · 农历 ${targetInfo.lunarMonthDayText}$holidayText",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f)
                        )
                        if (byWorkdays) {
                            Text(
                                text = "共跨越 $naturalSpan 个自然日（含休息日 ${naturalSpan - offset} 天）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                            )
                        }
                        val extra = listOfNotNull(targetInfo.solarTerm, targetInfo.festivals.firstOrNull())
                            .distinct().joinToString(" · ")
                        if (extra.isNotBlank()) {
                            Text(
                                text = extra,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    pickingFor?.let { targetKey ->
        val initial = when (targetKey) {
            "start" -> startDate
            "end" -> endDate
            else -> baseDate
        }
        LunarDatePickerDialog(
            initialDate = initial,
            lunarEngine = lunarEngine,
            onConfirm = { picked ->
                when (targetKey) {
                    "start" -> startDate = picked
                    "end" -> endDate = picked
                    else -> baseDate = picked
                }
                pickingFor = null
            },
            onDismiss = { pickingFor = null }
        )
    }
}

private data class WorkdayStats(
    val workdays: Long,
    val restDays: Long,
    val isExactHolidayAware: Boolean
)

/** 判断某日是否为中国工作日（优先遵循法定节假日放假与调休补班，否则按周一至周五）。 */
private fun isChinaWorkday(date: LocalDate, lunarEngine: LunarCalendarEngine): Boolean {
    return when (lunarEngine.getDayInfo(date).holidayBadge) {
        HolidayBadge.REST -> false
        HolidayBadge.WORK -> true
        HolidayBadge.NONE -> date.dayOfWeek != DayOfWeek.SATURDAY && date.dayOfWeek != DayOfWeek.SUNDAY
    }
}

/** 计算两个日期之间（不含起点、含终点，与相隔天数一致）的工作日与休息日数。 */
private fun countWorkdaysBetween(
    a: LocalDate,
    b: LocalDate,
    lunarEngine: LunarCalendarEngine
): WorkdayStats {
    val start = if (a <= b) a else b
    val end = if (a <= b) b else a
    val total = ChronoUnit.DAYS.between(start, end)
    if (total <= 0L) return WorkdayStats(0L, 0L, isExactHolidayAware = true)

    // 10 年以内逐日精确计算（含法定节假日与调休）；超长跨度按自然周快速估算
    if (total <= 3660L) {
        var work = 0L
        var cursor = start.plusDays(1)
        while (!cursor.isAfter(end)) {
            if (isChinaWorkday(cursor, lunarEngine)) work++
            cursor = cursor.plusDays(1)
        }
        return WorkdayStats(workdays = work, restDays = total - work, isExactHolidayAware = true)
    }

    val fullWeeks = total / 7L
    var work = fullWeeks * 5L
    var cursor = start.plusDays(fullWeeks * 7L + 1L)
    while (!cursor.isAfter(end)) {
        if (cursor.dayOfWeek != DayOfWeek.SATURDAY && cursor.dayOfWeek != DayOfWeek.SUNDAY) work++
        cursor = cursor.plusDays(1)
    }
    return WorkdayStats(workdays = work, restDays = total - work, isExactHolidayAware = false)
}

/** 从基准日期往前/往后推算指定数量的工作日。 */
private fun addWorkdays(
    base: LocalDate,
    workdays: Long,
    forward: Boolean,
    lunarEngine: LunarCalendarEngine
): LocalDate {
    if (workdays <= 0L) return base
    var remaining = workdays
    var cursor = base
    val step = if (forward) 1L else -1L
    while (remaining > 0L) {
        cursor = cursor.plusDays(step)
        if (isChinaWorkday(cursor, lunarEngine)) {
            remaining--
        }
    }
    return cursor
}
