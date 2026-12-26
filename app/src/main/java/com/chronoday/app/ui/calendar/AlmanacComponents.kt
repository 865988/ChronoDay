package com.chronoday.app.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.DayAlmanacInfo
import java.time.LocalTime

private val YiGreen = Color(0xFF16A34A)
private val JiRed = Color(0xFFDC2626)

/**
 * 完整黄历与十二时辰吉凶固定抽屉弹窗（禁止下滑关闭，点击右上角 × 或返回键关闭）
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FullAlmanacSheet(
    info: CalendarDayInfo,
    almanac: DayAlmanacInfo,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    val currentShichenIndex = remember(info.date, info.isToday, almanac.shichens.size) {
        if (info.isToday && almanac.shichens.isNotEmpty()) {
            (((LocalTime.now().hour + 1) / 2) % 12).coerceIn(0, almanac.shichens.lastIndex)
        } else {
            -1
        }
    }
    var selectedShichenIndex by remember(info.date, currentShichenIndex) {
        mutableIntStateOf(if (currentShichenIndex >= 0) currentShichenIndex else 0)
    }
    val activeShichen = almanac.shichens.getOrNull(selectedShichenIndex)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶部标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "农历 ${info.lunarMonthDayText} · 完整黄历",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${info.date.year}年${info.date.monthValue}月${info.date.dayOfMonth}日 ${info.weekDayText} · ${almanac.ganZhiText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // 完整宜忌卡片
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(color = YiGreen.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "宜",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = YiGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            almanac.yi.ifEmpty { listOf("诸事不宜") }.forEach { item ->
                                Text(text = item, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(color = JiRed.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "忌",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = JiRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            almanac.ji.ifEmpty { listOf("无") }.forEach { item ->
                                Text(text = item, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // 十二时辰吉凶交互网格
            if (almanac.shichens.isNotEmpty()) {
                Text(
                    text = "十二时辰吉凶",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    almanac.shichens.chunked(4).forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEachIndexed { colIdx, sc ->
                                val idx = rowIdx * 4 + colIdx
                                val selected = idx == selectedShichenIndex
                                val isCurrentNow = idx == currentShichenIndex
                                val isJi = sc.luck == "吉"
                                val accent = if (isJi) YiGreen else JiRed
                                val shortRange = shichenShortTimeRange(sc.zhi, sc.timeRange)
                                Surface(
                                    onClick = { selectedShichenIndex = idx },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(
                                        width = if (selected) 1.4.dp else 0.8.dp,
                                        color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${sc.zhi}时",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = shortRange,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = if (isCurrentNow) "${sc.luck.ifBlank { "平" }} · 当前" else sc.luck.ifBlank { "平" },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 选中时辰详情
                activeShichen?.let { sc ->
                    val fullRange = shichenFullTimeRange(sc.zhi, sc.timeRange)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${sc.zhi}时 $fullRange · ${sc.ganZhi} · ${sc.tianShen} ${sc.luck} · ${sc.chongSha}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "宜：${sc.yi.ifEmpty { listOf("无") }.joinToString(" ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "忌：${sc.ji.ifEmpty { listOf("无") }.joinToString(" ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 传统黄历全项信息
            Text(
                text = "神煞与传统黄历",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlmanacDetailLine("值神 / 建除", "${almanac.tianShen}（${almanac.tianShenType}·${almanac.tianShenLuck}） / ${almanac.zhiXing}日")
                    AlmanacDetailLine("冲煞", almanac.chongSha)
                    AlmanacDetailLine(
                        "吉神方位",
                        "财神${almanac.positionCai} · 喜神${almanac.positionXi} · 福神${almanac.positionFu}"
                    )
                    if (almanac.naYin.isNotBlank()) {
                        AlmanacDetailLine("五行纳音", almanac.naYin)
                    }
                    if (almanac.xiuText.isNotBlank()) {
                        AlmanacDetailLine("二十八星宿", almanac.xiuText)
                    }
                    if (almanac.pengZu.isNotBlank()) {
                        AlmanacDetailLine("彭祖百忌", almanac.pengZu)
                    }
                    if (almanac.jiShen.isNotEmpty()) {
                        AlmanacDetailLine("吉神宜趋", almanac.jiShen.joinToString(" "))
                    }
                    if (almanac.xiongSha.isNotEmpty()) {
                        AlmanacDetailLine("凶神宜忌", almanac.xiongSha.joinToString(" "))
                    }
                    if (almanac.taiShen.isNotBlank()) {
                        AlmanacDetailLine("胎神占方", almanac.taiShen)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AlmanacDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(modifier = Modifier.padding(top = 1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun shichenShortTimeRange(zhi: String, fallback: String): String = when (zhi) {
    "子" -> "23-1点"
    "丑" -> "1-3点"
    "寅" -> "3-5点"
    "卯" -> "5-7点"
    "辰" -> "7-9点"
    "巳" -> "9-11点"
    "午" -> "11-13点"
    "未" -> "13-15点"
    "申" -> "15-17点"
    "酉" -> "17-19点"
    "戌" -> "19-21点"
    "亥" -> "21-23点"
    else -> fallback
}

private fun shichenFullTimeRange(zhi: String, fallback: String): String = when (zhi) {
    "子" -> "23:00-01:00"
    "丑" -> "01:00-03:00"
    "寅" -> "03:00-05:00"
    "卯" -> "05:00-07:00"
    "辰" -> "07:00-09:00"
    "巳" -> "09:00-11:00"
    "午" -> "11:00-13:00"
    "未" -> "13:00-15:00"
    "申" -> "15:00-17:00"
    "酉" -> "17:00-19:00"
    "戌" -> "19:00-21:00"
    "亥" -> "21:00-23:00"
    else -> fallback
}

