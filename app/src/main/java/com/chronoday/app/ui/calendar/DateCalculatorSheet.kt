package com.chronoday.app.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
    var daysInput by remember { mutableStateOf("100") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("日期计算器", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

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
                    val info = lunarEngine.getDayInfo(startDate)
                    Text("开始日期：${startDate}（农历${info.lunarMonthDayText}）")
                }

                OutlinedButton(
                    onClick = { pickingFor = "end" },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val info = lunarEngine.getDayInfo(endDate)
                    Text("结束日期：${endDate}（农历${info.lunarMonthDayText}）")
                }

                val diffDays = abs(ChronoUnit.DAYS.between(startDate, endDate))
                val ymd = AnniversaryCalculator.formatPeriodYmd(startDate, endDate)
                val weeks = diffDays / 7
                val remDays = diffDays % 7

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
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { pickingFor = "base" },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    val info = lunarEngine.getDayInfo(baseDate)
                    Text("基准日期：${baseDate}（农历${info.lunarMonthDayText}）")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = isForward,
                        onClick = { isForward = true },
                        label = { Text("往后推算 (+)") }
                    )
                    FilterChip(
                        selected = !isForward,
                        onClick = { isForward = false },
                        label = { Text("往前推算 (-)") }
                    )
                }

                OutlinedTextField(
                    value = daysInput,
                    onValueChange = { txt -> daysInput = txt.filter { it.isDigit() }.take(5) },
                    label = { Text("天数（如 100、365）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                val offset = (daysInput.toLongOrNull() ?: 0L).coerceAtMost(36500L)
                val target = if (isForward) baseDate.plusDays(offset) else baseDate.minusDays(offset)
                val targetInfo = lunarEngine.getDayInfo(target)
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
