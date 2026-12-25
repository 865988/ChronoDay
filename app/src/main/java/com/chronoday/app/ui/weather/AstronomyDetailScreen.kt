package com.chronoday.app.ui.weather

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.ui.components.buildCleanMoonLitPath
import com.chronoday.app.ui.components.computeDailyMoonPhaseFraction
import com.chronoday.app.ui.components.computeMoonAgeDays
import com.chronoday.app.ui.components.computeMoonIlluminationPercent
import com.chronoday.app.ui.components.computeNextTargetMoonPhase
import com.chronoday.app.ui.components.resolveChineseMoonPhaseName
import com.nlf.calendar.Solar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Immutable
private data class MoonCalendarCell(
    val date: LocalDate,
    val dayOfMonthText: String,
    val shortLabel: String,
    val isHighlightLabel: Boolean,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val phaseFraction: Float
)

@Immutable
private data class SelectedDayLunarMeta(
    val weekDayText: String,
    val lunarMonthDayText: String,
    val ganZhiDetail: String,
    val solarTerm: String?,
    val festivals: List<String>,
    val nextSolarTerm: Triple<String, LocalDate, Long>?
)

private object AstronomyCalendarCache {
    val monthRowsCache = ConcurrentHashMap<Pair<YearMonth, LocalDate>, List<List<MoonCalendarCell>>>()
    val dayMetaCache = ConcurrentHashMap<Pair<LocalDate, LocalDate>, SelectedDayLunarMeta>()

    fun getOrComputeDayMeta(
        lunarEngine: LunarCalendarEngine,
        date: LocalDate,
        today: LocalDate
    ): SelectedDayLunarMeta {
        val key = date to today
        return dayMetaCache.getOrPut(key) {
            val info = lunarEngine.getDayInfo(date, isCurrentMonth = true, today = today)
            val lunar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth).lunar
            SelectedDayLunarMeta(
                weekDayText = info.weekDayText,
                lunarMonthDayText = info.lunarMonthDayText,
                ganZhiDetail = "${lunar.yearInGanZhi}年(${lunar.yearShengXiao}) · ${lunar.monthInGanZhi}月 · ${lunar.dayInGanZhi}日",
                solarTerm = info.solarTerm,
                festivals = info.festivals,
                nextSolarTerm = findNextSolarTermFast(date)
            )
        }
    }

    fun getOrComputeMonthRows(
        ym: YearMonth,
        today: LocalDate
    ): List<List<MoonCalendarCell>> {
        val key = ym to today
        return monthRowsCache.getOrPut(key) {
            buildLightweightMoonMonthRows(ym, today)
        }
    }
}

/**
 * 在后台线程预热 cn.6tail:lunar 静态表、当日农历元数据与当月月相网格，
 * 确保点击「日月之行」时零主线程阻塞、首帧即刻丝滑展开。
 */
internal suspend fun prewarmAstronomyData(
    lunarEngine: LunarCalendarEngine,
    today: LocalDate = LocalDate.now()
) {
    withContext(Dispatchers.Default) {
        runCatching {
            AstronomyCalendarCache.getOrComputeDayMeta(lunarEngine, today, today)
            AstronomyCalendarCache.getOrComputeMonthRows(YearMonth.from(today), today)
        }
    }
}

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
    val refreshKey = state.weather?.updatedAtEpochMs ?: 0L

    val today = remember(refreshKey, LocalDate.now()) { LocalDate.now() }
    var selectedDate by remember(today) { mutableStateOf(today) }
    var displayedMonth by remember(today) { mutableStateOf(YearMonth.from(today)) }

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

    // 优先命中内存预热缓存；未命中时在后台线程计算，永不阻塞首帧转场
    val cachedDayMeta = AstronomyCalendarCache.dayMetaCache[selectedDate to today]
    val dayMeta by produceState<SelectedDayLunarMeta?>(
        initialValue = cachedDayMeta,
        key1 = selectedDate,
        key2 = today
    ) {
        if (value == null || cachedDayMeta == null) {
            value = withContext(Dispatchers.Default) {
                AstronomyCalendarCache.getOrComputeDayMeta(lunarEngine, selectedDate, today)
            }
        } else {
            value = cachedDayMeta
        }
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 模块 1：大月相视觉与核心参数
            item(key = "moon_hero") {
                MoonHeroCard(
                    phaseFraction = selectedPhaseFraction,
                    phaseName = moonPhaseLabel,
                    moonAgeDays = moonAgeDays,
                    illuminationPercent = illuminationPercent,
                    nextFullMoon = nextFullMoon,
                    nextNewMoon = nextNewMoon
                )
            }

            // 模块 2：当日公农历与节气信息
            item(key = "calendar_lunar") {
                CalendarLunarDetailCard(
                    selectedDate = selectedDate,
                    isToday = selectedDate == today,
                    weekDayText = dayMeta?.weekDayText.orEmpty(),
                    lunarMonthDayText = dayMeta?.lunarMonthDayText ?: "...",
                    ganZhiDetail = dayMeta?.ganZhiDetail.orEmpty(),
                    solarTerm = dayMeta?.solarTerm,
                    festivals = dayMeta?.festivals.orEmpty(),
                    nextSolarTerm = dayMeta?.nextSolarTerm
                )
            }

            // 模块 3：光照与黄金/蓝调时刻
            if (astronomy != null) {
                item(key = "light_golden") {
                    LightAndGoldenHourCard(
                        astronomy = astronomy,
                        isToday = selectedDate == today
                    )
                }
            }

            // 模块 4：可点选 + 左右真跟手滑动切月的月相日历
            item(key = "moon_calendar") {
                MoonPhaseCalendarCard(
                    displayedMonth = displayedMonth,
                    selectedDate = selectedDate,
                    today = today,
                    onDisplayedMonthChange = { ym -> displayedMonth = ym },
                    onSelectDate = { date ->
                        selectedDate = date
                        val ym = YearMonth.from(date)
                        if (ym != displayedMonth) {
                            displayedMonth = ym
                        }
                    }
                )
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(16.dp))
            }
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
    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF1E293B))
        )
    }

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
                modifier = Modifier
                    .size(116.dp)
                    .drawWithCache {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val moonR = size.minDimension * 0.36f
                        val haloBrush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFBFDBFE).copy(alpha = 0.28f),
                                Color(0xFF818CF8).copy(alpha = 0.10f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = moonR * 1.65f
                        )
                        val litBrush = Brush.linearGradient(
                            colors = listOf(Color(0xFFFFFBEB), Color(0xFFFDE68A), Color(0xFFCBD5E1)),
                            start = Offset(center.x - moonR, center.y - moonR),
                            end = Offset(center.x + moonR, center.y + moonR)
                        )
                        val litPath = buildCleanMoonLitPath(center, moonR, phaseFraction)
                        val newMoonColor = Color(0xFF94A3B8).copy(alpha = 0.36f)
                        onDrawBehind {
                            drawCircle(brush = haloBrush, radius = moonR * 1.65f, center = center)
                            if (litPath == null) {
                                drawCircle(color = newMoonColor, radius = moonR, center = center)
                            } else {
                                drawPath(path = litPath, brush = litBrush)
                            }
                        }
                    }
            )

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
    val solarNoon = remember(astronomy.solarNoon, riseTime, setTime) {
        parseLocalTimeSafe(astronomy.solarNoon) ?: if (riseTime != null && setTime != null) {
            val midSec = (riseTime.toSecondOfDay() + setTime.toSecondOfDay()) / 2
            LocalTime.ofSecondOfDay(midSec.toLong().coerceIn(0L, 86399L))
        } else null
    }
    val solarMidnightText = astronomy.solarMidnight?.takeIf { it.isNotBlank() }
    val hasOfficialTwilight = !astronomy.civilDawn.isNullOrBlank() ||
        !astronomy.nauticalDawn.isNullOrBlank() ||
        !astronomy.astronomicalDawn.isNullOrBlank()
    val hasMoonTransit = !astronomy.moonTransit.isNullOrBlank() || !astronomy.moonUnderfoot.isNullOrBlank()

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
                    text = "光照与晨昏时刻",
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

            // 官方太阳正午/子夜 & 月上中天/下中天双格（仅 v1 接口返回时展示）
            if (solarMidnightText != null || hasMoonTransit) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (solarNoon != null && solarMidnightText != null) {
                        PhotographySlotTile(
                            title = "太阳正午 / 子夜",
                            timeRange = "${solarNoon.format(fmt)} · $solarMidnightText",
                            accent = Color(0xFFD97706),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (hasMoonTransit) {
                        PhotographySlotTile(
                            title = "月上 / 下中天",
                            timeRange = "${astronomy.moonTransit ?: "--:--"} · ${astronomy.moonUnderfoot ?: "--:--"}",
                            accent = Color(0xFF6366F1),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 官方民用 / 航海 / 天文晨昏时刻
            if (hasOfficialTwilight) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!astronomy.civilDawn.isNullOrBlank() || !astronomy.civilDusk.isNullOrBlank()) {
                        TwilightRow(
                            label = "民用晨昏（天亮 / 天黑）",
                            timeRange = "${astronomy.civilDawn ?: "--:--"} · ${astronomy.civilDusk ?: "--:--"}"
                        )
                    }
                    if (!astronomy.nauticalDawn.isNullOrBlank() || !astronomy.nauticalDusk.isNullOrBlank()) {
                        TwilightRow(
                            label = "航海晨昏（地平线可见）",
                            timeRange = "${astronomy.nauticalDawn ?: "--:--"} · ${astronomy.nauticalDusk ?: "--:--"}"
                        )
                    }
                    if (!astronomy.astronomicalDawn.isNullOrBlank() || !astronomy.astronomicalDusk.isNullOrBlank()) {
                        TwilightRow(
                            label = "天文晨昏（观星全暗）",
                            timeRange = "${astronomy.astronomicalDawn ?: "--:--"} · ${astronomy.astronomicalDusk ?: "--:--"}"
                        )
                    }
                }
            }

            if (riseTime != null && setTime != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                val civilDawnTime = remember(astronomy.civilDawn, riseTime) {
                    parseLocalTimeSafe(astronomy.civilDawn) ?: riseTime.minusMinutes(30)
                }
                val civilDuskTime = remember(astronomy.civilDusk, setTime) {
                    parseLocalTimeSafe(astronomy.civilDusk) ?: setTime.plusMinutes(30)
                }
                val morningBlue = remember(civilDawnTime, riseTime) { "${civilDawnTime.format(fmt)} - ${riseTime.format(fmt)}" }
                val morningGold = remember(riseTime) { "${riseTime.format(fmt)} - ${riseTime.plusMinutes(40).format(fmt)}" }
                val eveningGold = remember(setTime) { "${setTime.minusMinutes(40).format(fmt)} - ${setTime.format(fmt)}" }
                val eveningBlue = remember(setTime, civilDuskTime) { "${setTime.format(fmt)} - ${civilDuskTime.format(fmt)}" }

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
private fun TwilightRow(
    label: String,
    timeRange: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = timeRange,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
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

private data class CachedMoonCalendarDrawCell(
    val cell: MoonCalendarCell,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val centerX: Float,
    val dayY: Float,
    val moonCenter: Offset,
    val moonRadius: Float,
    val moonPath: Path?,
    val labelY: Float
)

private const val MOON_CAL_MIN_YEAR = 1901
private const val MOON_CAL_MAX_YEAR = 2099
private const val MOON_CAL_TOTAL_PAGES = (MOON_CAL_MAX_YEAR - MOON_CAL_MIN_YEAR + 1) * 12

private fun moonYearMonthToPage(ym: YearMonth): Int {
    val y = ym.year.coerceIn(MOON_CAL_MIN_YEAR, MOON_CAL_MAX_YEAR)
    return ((y - MOON_CAL_MIN_YEAR) * 12 + (ym.monthValue - 1)).coerceIn(0, MOON_CAL_TOTAL_PAGES - 1)
}

private fun moonPageToYearMonth(page: Int): YearMonth {
    val p = page.coerceIn(0, MOON_CAL_TOTAL_PAGES - 1)
    return YearMonth.of(MOON_CAL_MIN_YEAR + p / 12, p % 12 + 1)
}

@Composable
private fun MoonPhaseCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    onDisplayedMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val weekHeaders = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    val pagerState = rememberPagerState(
        initialPage = moonYearMonthToPage(displayedMonth),
        pageCount = { MOON_CAL_TOTAL_PAGES }
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    // 外部切换月份（如点击“回到今天”或点选跨月日期）→ 同步到 Pager
    androidx.compose.runtime.LaunchedEffect(displayedMonth) {
        val targetPage = moonYearMonthToPage(displayedMonth)
        if (pagerState.currentPage != targetPage) {
            if (kotlin.math.abs(targetPage - pagerState.currentPage) <= 3) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // 用户左右滑动稳定后 → 同步回父状态，并预热相邻月份
    androidx.compose.runtime.LaunchedEffect(pagerState.settledPage, today) {
        val settledYm = moonPageToYearMonth(pagerState.settledPage)
        if (settledYm != displayedMonth) {
            onDisplayedMonthChange(settledYm)
        }
        withContext(Dispatchers.Default) {
            AstronomyCalendarCache.getOrComputeMonthRows(settledYm.minusMonths(1), today)
            AstronomyCalendarCache.getOrComputeMonthRows(settledYm.plusMonths(1), today)
        }
    }

    val headerMonth = moonPageToYearMonth(pagerState.currentPage)

    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val primaryContainerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current

    val dayPaintNormal = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 12.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
    }
    val dayPaintBold = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 12.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val subPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 9.5.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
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
                    IconButton(
                        onClick = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上个月")
                    }
                    Text(
                        text = "${headerMonth.year}年${headerMonth.monthValue}月",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(
                        onClick = {
                            if (pagerState.currentPage < MOON_CAL_TOTAL_PAGES - 1) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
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

            // 固定 6 行高度 + HorizontalPager 真跟手左右滑动（每页仅 1 个 drawWithCache Canvas）
            val pagerHeight = 56.dp * 6
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pagerHeight)
            ) { page ->
                val pageYm = moonPageToYearMonth(page)
                val cached = AstronomyCalendarCache.monthRowsCache[pageYm to today]
                val rows by produceState<List<List<MoonCalendarCell>>>(
                    initialValue = cached.orEmpty(),
                    key1 = pageYm,
                    key2 = today
                ) {
                    if (cached != null) {
                        value = cached
                    } else {
                        value = withContext(Dispatchers.Default) {
                            AstronomyCalendarCache.getOrComputeMonthRows(pageYm, today)
                        }
                    }
                }
                val pageAlpha by animateFloatAsState(
                    targetValue = if (rows.isEmpty()) 0f else 1f,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "moonPageAlpha"
                )
                val pageRowCount = rows.size.coerceAtLeast(5)
                val pageHeightDp = 56.dp * pageRowCount

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(pageHeightDp)
                            .graphicsLayer { alpha = pageAlpha }
                            .pointerInput(rows) {
                                if (rows.isEmpty()) return@pointerInput
                                detectTapGestures { offset ->
                                    val cellW = size.width / 7f
                                    val cellH = size.height / rows.size.toFloat()
                                    if (cellW <= 0f || cellH <= 0f) return@detectTapGestures
                                    val col = (offset.x / cellW).toInt().coerceIn(0, 6)
                                    val row = (offset.y / cellH).toInt().coerceIn(0, rows.lastIndex)
                                    rows.getOrNull(row)?.getOrNull(col)?.let { tapped ->
                                        onSelectDate(tapped.date)
                                    }
                                }
                            }
                            .drawWithCache {
                                val cellW = size.width / 7f
                                val cellH = if (rows.isEmpty()) size.height / 5f else size.height / rows.size.toFloat()
                                val padX = 2.dp.toPx()
                                val padY = 2.dp.toPx()
                                val moonRadius = 7.2.dp.toPx()
                                val cornerR = CornerRadius(12.dp.toPx(), 12.dp.toPx())

                                val cachedCells = rows.flatMapIndexed { r, week ->
                                    week.mapIndexed { c, cell ->
                                        val left = c * cellW + padX
                                        val top = r * cellH + padY
                                        val w = (cellW - padX * 2f).coerceAtLeast(1f)
                                        val h = (cellH - padY * 2f).coerceAtLeast(1f)
                                        val cx = left + w * 0.5f
                                        val dayY = top + h * 0.30f
                                        val moonCenter = Offset(cx, top + h * 0.58f)
                                        val labelY = top + h * 0.89f
                                        CachedMoonCalendarDrawCell(
                                            cell = cell,
                                            left = left,
                                            top = top,
                                            width = w,
                                            height = h,
                                            centerX = cx,
                                            dayY = dayY,
                                            moonCenter = moonCenter,
                                            moonRadius = moonRadius,
                                            moonPath = buildCleanMoonLitPath(moonCenter, moonRadius, cell.phaseFraction),
                                            labelY = labelY
                                        )
                                    }
                                }

                                onDrawBehind {
                                    cachedCells.forEach { item ->
                                        val cell = item.cell
                                        val isSelected = cell.date == selectedDate
                                        val alphaFactor = if (cell.isCurrentMonth) 1f else 0.35f

                                        val bgColor = when {
                                            isSelected -> primaryColor.copy(alpha = alphaFactor)
                                            cell.isToday -> primaryContainerColor.copy(alpha = primaryContainerColor.alpha * alphaFactor)
                                            else -> null
                                        }
                                        if (bgColor != null) {
                                            drawRoundRect(
                                                color = bgColor,
                                                topLeft = Offset(item.left, item.top),
                                                size = Size(item.width, item.height),
                                                cornerRadius = cornerR
                                            )
                                        }

                                        val dayColor = when {
                                            isSelected -> onPrimaryColor
                                            cell.isToday -> primaryColor
                                            else -> onSurfaceColor
                                        }.copy(alpha = alphaFactor)
                                        val dayPaint = if (isSelected || cell.isToday) dayPaintBold else dayPaintNormal
                                        dayPaint.color = dayColor.toArgb()
                                        drawContext.canvas.nativeCanvas.drawText(
                                            cell.dayOfMonthText,
                                            item.centerX,
                                            item.dayY,
                                            dayPaint
                                        )

                                        val moonColor = (if (isSelected) Color(0xFFFDE68A) else Color(0xFF6366F1))
                                            .copy(alpha = alphaFactor)
                                        val newMoonColor = if (isSelected) {
                                            Color.White.copy(alpha = 0.28f * alphaFactor)
                                        } else {
                                            Color(0xFF6366F1).copy(alpha = 0.22f * alphaFactor)
                                        }
                                        if (item.moonPath == null) {
                                            drawCircle(
                                                color = newMoonColor,
                                                radius = item.moonRadius,
                                                center = item.moonCenter
                                            )
                                        } else {
                                            drawPath(path = item.moonPath, color = moonColor)
                                        }

                                        val labelColor = when {
                                            isSelected -> onPrimaryColor.copy(alpha = 0.85f * alphaFactor)
                                            cell.isHighlightLabel -> primaryColor.copy(alpha = alphaFactor)
                                            else -> onSurfaceVariantColor.copy(alpha = alphaFactor)
                                        }
                                        subPaint.color = labelColor.toArgb()
                                        drawContext.canvas.nativeCanvas.drawText(
                                            cell.shortLabel,
                                            item.centerX,
                                            item.labelY,
                                            subPaint
                                        )
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}

private fun buildLightweightMoonMonthRows(
    ym: YearMonth,
    today: LocalDate
): List<List<MoonCalendarCell>> {
    val firstOfMonth = ym.atDay(1)
    val leadingDays = firstOfMonth.dayOfWeek.value - 1
    val gridStart = firstOfMonth.minusDays(leadingDays.toLong())

    val cells = (0 until 42).map { index ->
        val date = gridStart.plusDays(index.toLong())
        val solar = Solar.fromYmd(date.year, date.monthValue, date.dayOfMonth)
        val lunar = solar.lunar
        val solarTerm = lunar.jieQi?.takeIf { it.isNotBlank() }
        val shortLabel: String
        val isHighlight: Boolean
        when {
            solarTerm != null -> {
                shortLabel = solarTerm
                isHighlight = true
            }
            lunar.day == 1 -> {
                shortLabel = "${lunar.monthInChinese}月"
                isHighlight = false
            }
            else -> {
                shortLabel = lunar.dayInChinese
                isHighlight = false
            }
        }
        MoonCalendarCell(
            date = date,
            dayOfMonthText = date.dayOfMonth.toString(),
            shortLabel = shortLabel,
            isHighlightLabel = isHighlight,
            isCurrentMonth = date.year == ym.year && date.monthValue == ym.monthValue,
            isToday = date == today,
            phaseFraction = computeDailyMoonPhaseFraction(date)
        )
    }

    val chunked = cells.chunked(7)
    return if (chunked.size == 6 && chunked.last().none { it.isCurrentMonth }) {
        chunked.dropLast(1)
    } else {
        chunked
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

private fun findNextSolarTermFast(fromDate: LocalDate): Triple<String, LocalDate, Long>? {
    val lunar = Solar.fromYmd(fromDate.year, fromDate.monthValue, fromDate.dayOfMonth).lunar
    val todayTerm = lunar.jieQi?.takeIf { it.isNotBlank() }
    if (todayTerm != null) {
        return Triple(todayTerm, fromDate, 0L)
    }
    val nextJq = lunar.nextJieQi ?: return null
    val nextSolar = nextJq.solar ?: return null
    val nextDate = LocalDate.of(nextSolar.year, nextSolar.month, nextSolar.day)
    val daysAway = ChronoUnit.DAYS.between(fromDate, nextDate).coerceAtLeast(0L)
    return Triple(nextJq.name, nextDate, daysAway)
}
