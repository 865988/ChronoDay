package com.chronoday.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.ui.theme.HolidayRestColor
import com.chronoday.app.ui.theme.HolidayWorkColor
import com.chronoday.app.ui.theme.WeekendTextColor
import java.time.LocalDate
import java.time.YearMonth

/**
 * 美化版万年历日期选择弹窗：
 * 完整展示公历、农历、二十四节气、传统节日与法定放假/调休（休/班）角标，
 * 支持快速切换年份/月份与一键回到今天。
 */
@Composable
fun LunarDatePickerDialog(
    initialDate: LocalDate,
    lunarEngine: LunarCalendarEngine,
    onConfirm: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var displayYear by remember { mutableIntStateOf(initialDate.year) }
    var displayMonth by remember { mutableIntStateOf(initialDate.monthValue) }

    val monthGrid = remember(displayYear, displayMonth) {
        lunarEngine.getMonthGrid(displayYear, displayMonth, today)
    }
    val selectedInfo = remember(selectedDate) {
        lunarEngine.getDayInfo(selectedDate, true, today)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 顶部晴空渐变预览头
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1D7AFC), Color(0xFF2CA8FF), Color(0xFF38D9F5))
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "选择日期",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedDate = today
                                        displayYear = today.year
                                        displayMonth = today.monthValue
                                    }
                            ) {
                                Text(
                                    text = "回到今天",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 ${selectedInfo.weekDayText}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${selectedInfo.lunarYearText} · 农历 ${selectedInfo.lunarMonthDayText}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            if (selectedInfo.holidayBadge != HolidayBadge.NONE) {
                                val isRest = selectedInfo.holidayBadge == HolidayBadge.REST
                                Surface(
                                    color = if (isRest) HolidayRestColor else HolidayWorkColor,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (isRest) "${selectedInfo.holidayName ?: ""} 休".trim() else "调休上班",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (selectedInfo.solarTerm != null || selectedInfo.festivals.isNotEmpty()) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = selectedInfo.festivals.firstOrNull() ?: selectedInfo.solarTerm.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    // 年月切换栏（含年份快速增减与月份翻页）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { displayYear = (displayYear - 1).coerceAtLeast(1901) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("«年", style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(
                                onClick = {
                                    val prev = YearMonth.of(displayYear, displayMonth).minusMonths(1)
                                    displayYear = prev.year
                                    displayMonth = prev.monthValue
                                }
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上个月")
                            }
                        }

                        Text(
                            text = "${displayYear}年 ${displayMonth}月",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val next = YearMonth.of(displayYear, displayMonth).plusMonths(1)
                                    displayYear = next.year
                                    displayMonth = next.monthValue
                                }
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "下个月")
                            }
                            TextButton(
                                onClick = { displayYear = (displayYear + 1).coerceAtMost(2099) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("年»", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    // 星期表头
                    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekHeaders.forEachIndexed { idx, label ->
                            Text(
                                text = label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (idx >= 5) WeekendTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // 6×7 万年历网格
                    monthGrid.days.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            week.forEach { day ->
                                val isSelected = day.date == selectedDate
                                val bgColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    day.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else -> Color.Transparent
                                }
                                val numColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    day.isToday -> MaterialTheme.colorScheme.primary
                                    day.isWeekend -> WeekendTextColor
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val subColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                    day.isHighlightLabel -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.92f)
                                        .alpha(if (day.isCurrentMonth) 1f else 0.32f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(bgColor)
                                        .then(
                                            if (day.isToday && !isSelected) {
                                                Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable {
                                            selectedDate = day.date
                                            if (!day.isCurrentMonth) {
                                                displayYear = day.date.year
                                                displayMonth = day.date.monthValue
                                            }
                                        }
                                        .padding(1.dp)
                                ) {
                                    if (day.holidayBadge != HolidayBadge.NONE) {
                                        val isRest = day.holidayBadge == HolidayBadge.REST
                                        Text(
                                            text = if (isRest) "休" else "班",
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else if (isRest) HolidayRestColor else HolidayWorkColor,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(end = 2.dp, top = 1.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.align(Alignment.Center),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${day.date.dayOfMonth}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected || day.isToday) FontWeight.Bold else FontWeight.Medium,
                                            color = numColor
                                        )
                                        Text(
                                            text = day.shortLabel,
                                            fontSize = 9.sp,
                                            color = subColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Clip
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                    }

                    Spacer(Modifier.height(10.dp))

                    // 底部操作按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) { Text("取消") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onConfirm(selectedDate) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("确定选择")
                        }
                    }
                }
            }
        }
    }
}
