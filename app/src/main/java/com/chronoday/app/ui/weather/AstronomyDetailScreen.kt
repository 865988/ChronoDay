package com.chronoday.app.ui.weather

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.ui.components.CleanMoonPhaseIcon
import com.chronoday.app.ui.components.computeDailyMoonPhaseFraction
import com.chronoday.app.ui.components.computeMoonAgeDays
import com.chronoday.app.ui.components.computeMoonIlluminationPercent
import com.chronoday.app.ui.components.computeNextTargetMoonPhase
import com.chronoday.app.ui.components.drawCleanMoonPhaseBrush
import com.chronoday.app.ui.components.resolveChineseMoonPhaseName
import com.nlf.calendar.Solar
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AstronomyDetailScreen(
    viewModel: WeatherViewModel,
    lunarEngine: LunarCalendarEngine,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val astronomy = state.weather?.astronomy
    val cityName = state.weather?.cityName.orEmpty()

    val today = remember { LocalDate.now() }
    var selectedDate by remember { mutableStateOf(today) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }

    val selectedPhaseFraction = remember(selectedDate) {
        computeDailyMoonPhaseFraction(selectedDate)
    }
    val moonAgeDays = remember(selectedPhaseFraction) {
        computeMoonAgeDays(selectedPhaseFraction)
    }
    val illuminationPercent = remember(selectedPhaseFraction) {
        computeMoonIlluminationPercent(selectedPhaseFraction)
    }
    val moonPhaseLabel = remember(selectedDate, selectedPhaseFraction, astronomy) {
        if (selectedDate == today && !astronomy?.moonPhase.isNullOrBlank()) {
            astronomy!!.moonPhase!!
        } else {
            resolveChineseMoonPhaseName(selectedPhaseFraction)
        }
    }
    val nextFullMoon = remember(selectedDate) {
        computeNextTargetMoonPhase(selectedDate, targetPhase = 0.5)
    }
    val nextNewMoon = remember(selectedDate) {
        computeNextTargetMoonPhase(selectedDate, targetPhase = 0.0)
    }

    val selectedDayInfo = remember(selectedDate, today) {
        lunarEngine.getDayInfo(selectedDate, isCurrentMonth = true, today = today)
    }
    val ganZhiDetail = remember(selectedDate) {
        val lunar = Solar.fromYmd(selectedDate.year, selectedDate.monthValue, selectedDate.dayOfMonth).lunar
        "${lunar.yearInGanZhi}年(${lunar.yearShengXiao}) · ${lunar.monthInGanZhi}月 · ${lunar.dayInGanZhi}日"
    }
    val nextSolarTerm = remember(selectedDate) {
        findNextSolarTerm(lunarEngine, selectedDate)
    }

    val monthGrid = remember(displayedMonth, today) {
        lunarEngine.getMonthGrid(displayedMonth.year, displayedMonth.monthValue, today)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "日月之行",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (cityName.isNotBlank()) {
                            Text(
                                text = cityName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (selectedDate != today || displayedMonth != YearMonth.from(today)) {
                        TextButton(
                            onClick = {
                                selectedDate = today
                                displayedMonth = YearMonth.from(today)
                            }
                        ) {
                            Text("回到今天")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 模块 1：大月相视觉与核心参数
            MoonHeroCard(
                phaseFraction = selectedPhaseFraction,
                phaseName = moonPhaseLabel,
                moonAgeDays = moonAgeDays,
                illuminationPercent = illuminationPercent,
                nextFullMoon = nextFullMoon,
                nextNewMoon = nextNewMoon
            )

            // 模块 2：当日公农历与节气信息
            CalendarLunarDetailCard(
                selectedDate = selectedDate,
                isToday = selectedDate == today,
                weekDayText = selectedDayInfo.weekDayText,
                lunarMonthDayText = selectedDayInfo.lunarMonthDayText,
                ganZhiDetail = ganZhiDetail,
                solarTerm = selectedDayInfo.solarTerm,
                festivals = selectedDayInfo.festivals,
                nextSolarTerm = nextSolarTerm
            )

            // 模块 3：光照与黄金/蓝调时刻
            if (astronomy != null) {
                LightAndGoldenHourCard(
                    astronomy = astronomy,
                    isToday = selectedDate == today
                )
            }

            // 模块 4：可点选的当月月相日历
            MoonPhaseCalendarCard(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                monthDays = monthGrid.days,
                onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onSelectDate = { date ->
                    selectedDate = date
                    val ym = YearMonth.from(date)
                    if (ym != displayedMonth) {
                        displayedMonth = ym
                    }
                }
            )

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MoonHeroCard(
    phaseFraction: Float,
    phaseName: String,
    moonAgeDays: Double,
    illuminationPercent: Int,
    nextFullMoon: Pair<LocalDate, Long>,
    nextNewMoon: Pair<LocalDate, Long>
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("M月d日") }
    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF1E293B))
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgBrush)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(116.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val moonR = size.minDimension * 0.36f
                    // 柔蓝月晕
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFBFDBFE).copy(alpha = 0.28f),
                                Color(0xFF818CF8).copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = moonR * 1.65f
                        ),
                        radius = moonR * 1.65f,
                        center = center
                    )
                    drawCleanMoonPhaseBrush(
                        center = center,
                        radius = moonR,
                        phaseFraction = phaseFraction,
                        litBrush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFCBD5E1)),
                            start = Offset(center.x - moonR, center.y - moonR),
                            end = Offset(center.x + moonR, center.y + moonR)
                        ),
                        newMoonDiscColor = Color(0xFF94A3B8).copy(alpha = 0.36f)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = phaseName,
                style = MaterialTheme.typography.headlineSmall,
                color = Color(0xFFF8FAFC),
                fontWeight = FontWeight.Bold
            )

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MoonStatItem(label = "照亮比例", value = "$illuminationPercent%")
                MoonStatItem(label = "月龄", value = "${String.format(Locale.US, "%.1f", moonAgeDays)} 天")
                MoonStatItem(label = "周期进度", value = "${(phaseFraction * 100f).toInt()}%")
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val fullText = if (nextFullMoon.second == 0L) {
                    "今日满月"
                } else {
                    "下次满月 ${nextFullMoon.first.format(dateFmt)}（${nextFullMoon.second}天后）"
                }
                val newText = if (nextNewMoon.second == 0L) {
                    "今日新月"
                } else {
                    "下次新月 ${nextNewMoon.first.format(dateFmt)}（${nextNewMoon.second}天后）"
                }
                Text(
                    text = fullText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFDE68A)
                )
                Text(
                    text = newText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFCBD5E1)
                )
            }
        }
    }
}

@Composable
private fun MoonStatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = Color(0xFFF8FAFC),
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarLunarDetailCard(
    selectedDate: LocalDate,
    isToday: Boolean,
    weekDayText: String,
    lunarMonthDayText: String,
    ganZhiDetail: String,
    solarTerm: String?,
    festivals: List<String>,
    nextSolarTerm: Triple<String, LocalDate, Long>?
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy年M月d日") }
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("M月d日") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${selectedDate.format(dateFormatter)} $weekDayText",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (isToday) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "今日",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "农历 $lunarMonthDayText",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = ganZhiDetail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val tags = buildList {
                solarTerm?.let { add("节气 · $it") }
                festivals.forEach { add(it) }
            }
            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.forEach { tag ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            nextSolarTerm?.let { (name, date, daysAway) ->
                val text = if (daysAway == 0L) {
                    "今日节气：$name"
                } else {
                    "距下一节气「$name」还有 $daysAway 天（${date.format(shortDateFmt)}）"
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LightAndGoldenHourCard(
    astronomy: AstronomyInfo,
    isToday: Boolean
) {
    val riseTime = remember(astronomy.sunrise) { parseLocalTimeSafe(astronomy.sunrise) }
    val setTime = remember(astronomy.sunset) { parseLocalTimeSafe(astronomy.sunset) }
    val fmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val daylightMinutes = remember(riseTime, setTime) {
        if (riseTime != null && setTime != null) {
            val diff = (setTime.toSecondOfDay() - riseTime.toSecondOfDay()) / 60
            if (diff > 0) diff else null
        } else null
    }
    val solarNoon = remember(riseTime, setTime) {
        if (riseTime != null && setTime != null) {
            val midSec = (riseTime.toSecondOfDay() + setTime.toSecondOfDay()) / 2
            LocalTime.ofSecondOfDay(midSec.toLong().coerceIn(0L, 86399L))
        } else null
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "光照与黄金时刻",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (!isToday) {
                    Text(
                        text = "参考今日实测",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 日出 / 日落 / 月出 / 月落
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AstroTimePill(
                    icon = Icons.Rounded.WbTwilight,
                    tint = Color(0xFFF59E0B),
                    label = "日出",
                    time = astronomy.sunrise ?: "--:--"
                )
                AstroTimePill(
                    icon = Icons.Rounded.WbTwilight,
                    tint = Color(0xFFEA580C),
                    label = "日落",
                    time = astronomy.sunset ?: "--:--"
                )
                AstroTimePill(
                    icon = Icons.Rounded.NightlightRound,
                    tint = Color(0xFF60A5FA),
                    label = "月出",
                    time = astronomy.moonrise ?: "--:--"
                )
                AstroTimePill(
                    icon = Icons.Rounded.NightlightRound,
                    tint = Color(0xFF8B5CF6),
                    label = "月落",
                    time = astronomy.moonset ?: "--:--"
                )
            }

            if (daylightMinutes != null && solarNoon != null) {
                val nightMinutes = (24 * 60 - daylightMinutes).coerceAtLeast(0)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "昼长 ${daylightMinutes / 60}小时${daylightMinutes % 60}分",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFD97706)
                    )
                    Text(
                        text = "正午 ${solarNoon.format(fmt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "夜长 ${nightMinutes / 60}小时${nightMinutes % 60}分",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF6366F1)
                    )
                }
            }

            if (riseTime != null && setTime != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                val morningBlue = "${riseTime.minusMinutes(30).format(fmt)} - ${riseTime.format(fmt)}"
                val morningGold = "${riseTime.format(fmt)} - ${riseTime.plusMinutes(40).format(fmt)}"
                val eveningGold = "${setTime.minusMinutes(40).format(fmt)} - ${setTime.format(fmt)}"
                val eveningBlue = "${setTime.format(fmt)} - ${setTime.plusMinutes(30).format(fmt)}"

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhotographySlotTile(
                            title = "晨间蓝调",
                            timeRange = morningBlue,
                            accent = Color(0xFF3B82F6),
                            modifier = Modifier.weight(1f)
                        )
                        PhotographySlotTile(
                            title = "晨间黄金",
                            timeRange = morningGold,
                            accent = Color(0xFFF59E0B),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhotographySlotTile(
                            title = "傍晚黄金",
                            timeRange = eveningGold,
                            accent = Color(0xFFEA580C),
                            modifier = Modifier.weight(1f)
                        )
                        PhotographySlotTile(
                            title = "傍晚蓝调",
                            timeRange = eveningBlue,
                            accent = Color(0xFF6366F1),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AstroTimePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    time: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(time, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PhotographySlotTile(
    title: String,
    timeRange: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = timeRange,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun MoonPhaseCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    monthDays: List<com.chronoday.app.domain.model.CalendarDayInfo>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
    val rows = remember(monthDays) {
        val chunked = monthDays.chunked(7)
        if (chunked.size == 6 && chunked.last().none { it.isCurrentMonth }) {
            chunked.dropLast(1)
        } else {
            chunked
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "月相日历",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrevMonth, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上个月")
                    }
                    Text(
                        text = "${displayedMonth.year}年${displayedMonth.monthValue}月",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = onNextMonth, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下个月")
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                weekHeaders.forEach { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            rows.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    week.forEach { day ->
                        val isSelected = day.date == selectedDate
                        val dayPhase = remember(day.date) { computeDailyMoonPhaseFraction(day.date) }
                        val cellBg = when {
                            isSelected -> MaterialTheme.colorScheme.primary
                            day.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        }
                        val dayNumColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary
                            day.isToday -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        val subTextColor = when {
                            isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            day.isHighlightLabel -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val moonColor = if (isSelected) Color(0xFFFDE68A) else Color(0xFF6366F1)
                        val newMoonColor = if (isSelected) {
                            Color.White.copy(alpha = 0.28f)
                        } else {
                            Color(0xFF6366F1).copy(alpha = 0.22f)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cellBg)
                                .clickable { onSelectDate(day.date) }
                                .alpha(if (day.isCurrentMonth) 1f else 0.35f)
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = day.date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = dayNumColor,
                                fontWeight = if (isSelected || day.isToday) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(Modifier.height(3.dp))
                            CleanMoonPhaseIcon(
                                phaseFraction = dayPhase,
                                litColor = moonColor,
                                newMoonDiscColor = newMoonColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = day.shortLabel,
                                fontSize = 9.sp,
                                lineHeight = 11.sp,
                                color = subTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseLocalTimeSafe(hhmm: String?): LocalTime? {
    if (hhmm.isNullOrBlank()) return null
    val parts = hhmm.trim().split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].take(2).toIntOrNull() ?: return null
    return runCatching { LocalTime.of(h, m) }.getOrNull()
}

private fun findNextSolarTerm(
    lunarEngine: LunarCalendarEngine,
    fromDate: LocalDate
): Triple<String, LocalDate, Long>? {
    for (offset in 0L..35L) {
        val target = fromDate.plusDays(offset)
        val term = lunarEngine.getDayInfo(target, isCurrentMonth = true, today = fromDate).solarTerm
        if (!term.isNullOrBlank()) {
            return Triple(term, target, offset)
        }
    }
    return null
}
