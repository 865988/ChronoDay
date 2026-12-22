package com.chronoday.app.ui.weather

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.model.HistoricalDayWeather
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.ui.components.CleanMoonPhaseIcon
import com.chronoday.app.ui.components.aqiColor
import com.chronoday.app.ui.components.computeDailyMoonPhaseFraction
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.components.isHourlySlotDaytime
import com.chronoday.app.ui.components.toIcon
import com.chronoday.app.ui.components.toIconTint
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherTimeMachineScreen(
    viewModel: WeatherViewModel,
    onBack: () -> Unit
) {
    var transitionSettled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // 等 280ms 滑入转场稳定后再触发共享 ViewModel 状态更新与相邻页预渲染，
        // 避免转场中途拖着退场的主页一起重组掉帧
        kotlinx.coroutines.delay(290L)
        transitionSettled = true
        viewModel.openTimeMachine()
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val cityName = state.selectedCity?.name ?: state.weather?.cityName.orEmpty()
    val unit = state.temperatureUnit
    val refreshKey = state.weather?.updatedAtEpochMs ?: 0L
    val today = remember(refreshKey, LocalDate.now()) { LocalDate.now() }
    val past10Days = remember(today) { (1L..10L).map { today.minusDays(it) } }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("MM/dd") }

    val summaryPagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { past10Days.size }
    )
    val chipListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 顶部日期胶囊随 targetPage 自动居中滚入视野（首帧已在第 0 项时跳过多余动画）
    val targetChipIndex = summaryPagerState.targetPage.coerceIn(0, past10Days.lastIndex)
    LaunchedEffect(targetChipIndex, past10Days.size) {
        if (targetChipIndex == 0 &&
            chipListState.firstVisibleItemIndex == 0 &&
            chipListState.firstVisibleItemScrollOffset == 0
        ) {
            return@LaunchedEffect
        }
        if (targetChipIndex in past10Days.indices) {
            val layoutInfo = chipListState.layoutInfo
            val viewportWidth = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetChipIndex }
            val itemWidth = visibleItem?.size ?: 160
            val centerOffset = -((viewportWidth - itemWidth) / 2).coerceAtLeast(0)
            chipListState.animateScrollToItem(
                index = targetChipIndex,
                scrollOffset = centerOffset
            )
        }
    }

    // 页面切换时拉取对应日期历史数据（转场完成后生效）
    LaunchedEffect(summaryPagerState.currentPage, transitionSettled) {
        if (!transitionSettled) return@LaunchedEffect
        val pageDate = past10Days.getOrNull(summaryPagerState.currentPage) ?: return@LaunchedEffect
        if (pageDate != state.selectedHistoryDate) {
            viewModel.selectHistoryDate(pageDate)
        }
    }

    val activeDate = past10Days.getOrNull(summaryPagerState.currentPage) ?: past10Days.first()
    val isCurrentLoading = activeDate in state.loadingHistoryDates
    val activeData = state.historicalByDate[activeDate]

    val todayForecast = state.weather?.daily?.firstOrNull()
    val todayAvgTempC = remember(todayForecast) {
        todayForecast?.let { (it.tempMinC + it.tempMaxC) * 0.5 }
    }

    var selectedHourIndex by remember(activeDate) { mutableStateOf<Int?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "天气时光机",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (cityName.isNotBlank()) {
                            Text(
                                text = "$cityName · 过去 10 天历史气象",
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
        ) {
            // 过去 10 天日期选择条（实时跟随 Pager 滑动偏移渐亮/渐暗，并自动居中滚动）
            val exactPage = summaryPagerState.currentPage + summaryPagerState.currentPageOffsetFraction
            val selectedContainer = MaterialTheme.colorScheme.secondaryContainer
            val selectedContent = MaterialTheme.colorScheme.onSecondaryContainer
            val unselectedContent = MaterialTheme.colorScheme.onSurfaceVariant
            val unselectedBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)

            LazyRow(
                state = chipListState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(past10Days.size, key = { past10Days[it].toEpochDay() }) { index ->
                    val date = past10Days[index]
                    val label = when (index) {
                        0 -> "昨天 ${date.format(dateFormatter)}"
                        1 -> "前天 ${date.format(dateFormatter)}"
                        else -> date.format(dateFormatter)
                    }
                    val fraction = (1f - abs(exactPage - index)).coerceIn(0f, 1f)
                    val containerColor = androidx.compose.ui.graphics.lerp(Color.Transparent, selectedContainer, fraction)
                    val contentColor = androidx.compose.ui.graphics.lerp(unselectedContent, selectedContent, fraction)
                    val borderColor = androidx.compose.ui.graphics.lerp(unselectedBorder, Color.Transparent, fraction)

                    FilterChip(
                        selected = fraction >= 0.5f,
                        onClick = {
                            scope.launch { summaryPagerState.animateScrollToPage(index) }
                        },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                            containerColor = containerColor,
                            selectedContainerColor = containerColor,
                            labelColor = contentColor,
                            selectedLabelColor = contentColor
                        ),
                        border = BorderStroke(1.dp, borderColor),
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // 固定 3dp 进度条槽位，加载时不引起页面高度跳动
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(3.dp)
            ) {
                if (isCurrentLoading) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // 整页 HorizontalPager（进场转场期间先只渲染当前页，转场结束后再预加载相邻页，避免首帧卡顿）
            HorizontalPager(
                state = summaryPagerState,
                beyondViewportPageCount = if (transitionSettled) 1 else 0,
                key = { past10Days[it].toEpochDay() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                val pageDate = past10Days[page]
                val pageData = state.historicalByDate[pageDate]
                val pageError = state.historyErrorsByDate[pageDate]
                val pageLoading = pageDate in state.loadingHistoryDates

                when {
                    pageData != null -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 1. 顶部历史摘要卡片
                            item(key = "summary_${pageData.dateIso}") {
                                HistoricalSummaryCard(
                                    date = pageDate,
                                    data = pageData,
                                    todayAvgTempC = todayAvgTempC,
                                    unit = unit
                                )
                            }

                            // 2. 联动横滑的 24 小时温度曲线 + 昼夜逐小时实况卡片（水平防冒泡隔离）
                            if (pageData.hourly.isNotEmpty()) {
                                item(key = "hourly_${pageData.dateIso}") {
                                    HistoricalHourlySyncCard(
                                        data = pageData,
                                        unit = unit,
                                        onClickHour = { idx -> selectedHourIndex = idx }
                                    )
                                }
                            }

                            // 3. 当日 24 小时空气质量曲线 + 6 项实测污染物（水平防冒泡隔离）
                            if (pageData.airHourly.isNotEmpty()) {
                                item(key = "air_${pageData.dateIso}") {
                                    HistoricalAirQualityCard(data = pageData)
                                }
                            }

                            item(key = "spacer_bottom") {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                    pageError != null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = pageError,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    TextButton(onClick = { viewModel.selectHistoryDate(pageDate) }) {
                                        Text("重试")
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (transitionSettled && !pageLoading) {
                            LaunchedEffect(pageDate) { viewModel.selectHistoryDate(pageDate) }
                        }
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = "正在回溯 ${pageDate.format(dateFormatter)} 历史气象...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedHourIndex?.let { activeIdx ->
        val data = activeData
        if (data != null && activeIdx in data.hourly.indices) {
            HourlyWeatherDetailDialog(
                hourly = data.hourly,
                initialIndex = activeIdx,
                unit = unit,
                sunrise = data.sunrise,
                sunset = data.sunset,
                onDismiss = { selectedHourIndex = null }
            )
        }
    }
}

/**
 * 拦截子横向滚动容器到达边缘后的多余水平滚动量，防止误触外层 HorizontalPager 翻天，
 * 同时完全放行纵向滚动给外层 LazyColumn。
 */
private object ConsumeHorizontalOverscrollConnection : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource
    ): Offset = Offset(x = available.x, y = 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(x = available.x, y = 0f)
}

@Composable
private fun HistoricalSummaryCard(
    date: LocalDate,
    data: HistoricalDayWeather,
    todayAvgTempC: Double?,
    unit: TemperatureUnit
) {
    val dayPhaseFraction = remember(date) { computeDailyMoonPhaseFraction(date) }
    val diffLabel = remember(data.tempMinC, data.tempMaxC, todayAvgTempC, unit) {
        if (todayAvgTempC == null) null
        else {
            val histAvgC = (data.tempMinC + data.tempMaxC) * 0.5
            val deltaC = histAvgC - todayAvgTempC
            val deltaDisplay = if (unit == TemperatureUnit.FAHRENHEIT) deltaC * 1.8 else deltaC
            val rounded = deltaDisplay.roundToInt()
            when {
                rounded >= 1 -> "比今日暖 ${rounded}°" to Color(0xFFEA580C)
                rounded <= -1 -> "比今日冷 ${abs(rounded)}°" to Color(0xFF0284C7)
                else -> "与今日温差相近" to Color(0xFF10B981)
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 188.dp),
        shape = RoundedCornerShape(20.dp),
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = data.dateIso,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        diffLabel?.let { (text, tint) ->
                            Surface(
                                color = tint.copy(alpha = 0.13f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tint,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${formatTemperature(data.tempMinC, unit)} ~ ${formatTemperature(data.tempMaxC, unit)}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (data.airHourly.isNotEmpty()) {
                    val minAqi = data.airHourly.minOf { it.aqi }
                    val maxAqi = data.airHourly.maxOf { it.aqi }
                    val c = aqiColor(maxAqi)
                    Surface(
                        color = c.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (minAqi == maxAqi) "AQI $minAqi" else "AQI $minAqi~$maxAqi",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = c,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            val metaItems = buildList {
                data.humidityPercent?.let { add(Triple("湿度", "$it%", false)) }
                data.precipMm?.let { add(Triple("降水", "${it}mm", false)) }
                data.pressureHpa?.let { add(Triple("气压", "${it.toInt()}hPa", false)) }
                if (!data.sunrise.isNullOrBlank() && !data.sunset.isNullOrBlank()) {
                    add(Triple("日出/落", "${data.sunrise}/${data.sunset}", false))
                }
                if (!data.moonrise.isNullOrBlank() && !data.moonset.isNullOrBlank()) {
                    add(Triple("月出/落", "${data.moonrise}/${data.moonset}", false))
                }
                data.moonPhase?.let { add(Triple("月相", it, true)) }
            }

            metaItems.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { (k, v, isMoon) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isMoon) {
                                        CleanMoonPhaseIcon(
                                            phaseFraction = dayPhaseFraction,
                                            litColor = Color(0xFF6366F1),
                                            newMoonDiscColor = Color(0xFF6366F1).copy(alpha = 0.28f),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = v,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = k,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalHourlySyncCard(
    data: HistoricalDayWeather,
    unit: TemperatureUnit,
    onClickHour: (Int) -> Unit
) {
    val hourly = data.hourly
    val temps = remember(hourly) { hourly.map { it.tempC } }
    val tempLabels = remember(hourly, unit) { hourly.map { formatTemperature(it.tempC, unit) } }
    val minT = temps.minOrNull() ?: 0.0
    val maxT = temps.maxOrNull() ?: 0.0
    val itemWidth = 72.dp
    val itemSpacing = 8.dp
    val totalRowWidth = itemWidth * hourly.size + itemSpacing * (hourly.size - 1).coerceAtLeast(0)
    val scrollState = rememberScrollState()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "当日 24 小时气温曲线与实况",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${formatTemperature(minT, unit)} ~ ${formatTemperature(maxT, unit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // 温度曲线 + 逐小时卡片整体联动横向滚动（水平防冒泡，滑到尽头不误翻天）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(ConsumeHorizontalOverscrollConnection)
                    .horizontalScroll(scrollState)
                    .padding(horizontal = 16.dp)
            ) {
                if (temps.size >= 2) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(totalRowWidth)
                    ) {
                        HistoricalSyncedTempCurve(
                            temps = temps,
                            tempLabels = tempLabels,
                            itemWidth = itemWidth,
                            itemSpacing = itemSpacing,
                            modifier = Modifier
                                .width(totalRowWidth)
                                .height(86.dp)
                                .padding(vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(itemSpacing)) {
                    hourly.forEachIndexed { idx, h ->
                        val isDay = isHourlySlotDaytime(h.displayHour, data.sunrise, data.sunset)
                        val windText = buildString {
                            if (h.windDir.isNotBlank()) append(h.windDir.take(2))
                            if (h.windScale.isNotBlank()) append("${h.windScale}级")
                        }
                        val subExtra = when {
                            (h.precipMm ?: 0.0) > 0.0 -> "${h.precipMm}mm"
                            h.humidityPercent != null -> "湿${h.humidityPercent}%"
                            else -> null
                        }

                        Surface(
                            onClick = { onClickHour(idx) },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(itemWidth)
                                    .padding(vertical = 9.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = h.displayHour,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(4.dp))
                                Icon(
                                    imageVector = h.condition.toIcon(isDay),
                                    contentDescription = h.conditionText,
                                    tint = h.condition.toIconTint(isDay),
                                    modifier = Modifier.size(21.dp)
                                )
                                Text(
                                    text = h.conditionText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = formatTemperature(h.tempC, unit),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (windText.isNotBlank()) {
                                    Text(
                                        text = windText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                subExtra?.let { extra ->
                                    Text(
                                        text = extra,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF0284C7),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalSyncedTempCurve(
    temps: List<Double>,
    tempLabels: List<String>,
    itemWidth: Dp,
    itemSpacing: Dp,
    modifier: Modifier = Modifier
) {
    if (temps.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val dotCenter = MaterialTheme.colorScheme.surface
    val labelColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val density = LocalDensity.current
    val textPaint = remember(labelColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 10.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val minT = temps.min()
            val maxT = temps.max()
            val span = (maxT - minT).coerceAtLeast(1.0)
            val topPad = 20.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val itemWidthPx = itemWidth.toPx()
            val spacingPx = itemSpacing.toPx()
            val labelOffsetY = 6.5.dp.toPx()
            val strokeWidthPx = 2.4.dp.toPx()
            val outerDotR = 3.5.dp.toPx()
            val innerDotR = 1.6.dp.toPx()

            val points = temps.mapIndexed { idx, temp ->
                val x = idx * (itemWidthPx + spacingPx) + itemWidthPx * 0.5f
                val ratio = ((temp - minT) / span).toFloat()
                val y = topPad + usableH * (1f - ratio)
                Offset(x, y)
            }

            val curvePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) * 0.5f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(curvePath)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }

            val fillBrush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent),
                startY = topPad,
                endY = size.height
            )
            val lineBrush = Brush.horizontalGradient(
                listOf(Color(0xFF38BDF8), lineColor, Color(0xFFF59E0B))
            )
            val strokeStyle = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)

            onDrawBehind {
                drawPath(path = fillPath, brush = fillBrush)
                drawPath(path = curvePath, brush = lineBrush, style = strokeStyle)
                points.forEachIndexed { idx, pt ->
                    drawCircle(color = lineColor, radius = outerDotR, center = pt)
                    drawCircle(color = dotCenter, radius = innerDotR, center = pt)
                    val label = tempLabels.getOrNull(idx)
                    if (!label.isNullOrBlank()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            label,
                            pt.x,
                            pt.y - labelOffsetY,
                            textPaint
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun HistoricalAirQualityCard(data: HistoricalDayWeather) {
    var selectedAirIdx by remember(data.dateIso) {
        mutableIntStateOf(0)
    }
    val safeIdx = selectedAirIdx.coerceIn(0, data.airHourly.lastIndex)
    val selectedAir = data.airHourly[safeIdx]
    val selectedColor = aqiColor(selectedAir.aqi)
    val aqiVals = remember(data.airHourly) { data.airHourly.map { it.aqi } }
    val minAqi = aqiVals.minOrNull() ?: 0
    val maxAqi = aqiVals.maxOrNull() ?: 1
    val itemWidth = 64.dp
    val itemSpacing = 8.dp
    val totalRowWidth = itemWidth * data.airHourly.size +
        itemSpacing * (data.airHourly.size - 1).coerceAtLeast(0)
    val airScrollState = rememberScrollState()

    // 手指左右滑动 AQI 曲线或小时卡片时，实时联动更新选中小时与下方 6 项实测污染物
    LaunchedEffect(airScrollState, data.airHourly.size) {
        if (data.airHourly.size <= 1) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow {
            Triple(airScrollState.value, airScrollState.maxValue, airScrollState.isScrollInProgress)
        }.collect { (scrollVal, maxVal, inProgress) ->
            if (inProgress && maxVal > 0) {
                val progress = (scrollVal.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val targetIdx = (progress * data.airHourly.lastIndex)
                    .roundToInt()
                    .coerceIn(0, data.airHourly.lastIndex)
                if (targetIdx != selectedAirIdx) {
                    selectedAirIdx = targetIdx
                }
            }
        }
    }

    val pollutants = buildList {
        selectedAir.pm25?.let { add("PM2.5" to "${it.toInt()}") }
        selectedAir.pm10?.let { add("PM10" to "${it.toInt()}") }
        selectedAir.o3?.let { add("O₃" to "${it.toInt()}") }
        selectedAir.no2?.let { add("NO₂" to "${it.toInt()}") }
        selectedAir.so2?.let { add("SO₂" to "${it.toInt()}") }
        selectedAir.co?.let { add("CO" to String.format(Locale.US, "%.1f", it)) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "当日 24 小时空气质量",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "最低 $minAqi · 最高 $maxAqi",
                    style = MaterialTheme.typography.labelSmall,
                    color = selectedColor,
                    fontWeight = FontWeight.Medium
                )
            }

            // AQI 曲线（含节点 AQI 小字与选中高亮）+ 24 小时 AQI 卡片整体联动横滑（水平防冒泡，滑到尽头不误翻天）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(ConsumeHorizontalOverscrollConnection)
                    .horizontalScroll(airScrollState)
                    .padding(horizontal = 16.dp)
            ) {
                if (data.airHourly.size >= 2) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(totalRowWidth)
                    ) {
                        HistoricalSyncedAqiCurve(
                            aqiVals = aqiVals,
                            selectedIndex = safeIdx,
                            selectedColor = selectedColor,
                            itemWidth = itemWidth,
                            itemSpacing = itemSpacing,
                            modifier = Modifier
                                .width(totalRowWidth)
                                .height(84.dp)
                                .padding(vertical = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(itemSpacing)) {
                    data.airHourly.forEachIndexed { idx, item ->
                        val itemColor = aqiColor(item.aqi)
                        val isSelected = idx == safeIdx
                        Surface(
                            onClick = { selectedAirIdx = idx },
                            color = if (isSelected) {
                                itemColor.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = if (isSelected) BorderStroke(1.2.dp, itemColor.copy(alpha = 0.7f)) else null
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(itemWidth)
                                    .padding(vertical = 7.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = item.displayHour,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) itemColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${item.aqi}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = itemColor
                                )
                                Text(
                                    text = item.category.ifBlank { "良" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 选中小时的 6 项实测污染物（固定在卡片底部，不随横向滚走）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedAir.displayHour} 实测污染物",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium
                )
                selectedAir.primary?.let { p ->
                    Text(
                        text = "首要污染物 $p",
                        style = MaterialTheme.typography.labelSmall,
                        color = selectedColor
                    )
                }
            }
            if (pollutants.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pollutants.take(6).forEach { (label, value) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    value,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoricalSyncedAqiCurve(
    aqiVals: List<Int>,
    selectedIndex: Int,
    selectedColor: Color,
    itemWidth: Dp,
    itemSpacing: Dp,
    modifier: Modifier = Modifier
) {
    if (aqiVals.size < 2) return
    val minAqi = aqiVals.min()
    val maxAqi = aqiVals.max()
    val spanAqi = (maxAqi - minAqi).coerceAtLeast(10).toFloat()
    val dotCenter = MaterialTheme.colorScheme.surface
    val defaultLabelColor = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val density = LocalDensity.current
    val textPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 10.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val topPad = 20.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val itemWidthPx = itemWidth.toPx()
            val spacingPx = itemSpacing.toPx()
            val labelOffsetY = 6.5.dp.toPx()
            val outerDotR = 3.4.dp.toPx()
            val innerDotR = 1.6.dp.toPx()
            val activeGlowR = 8.dp.toPx()
            val activeOuterR = 4.8.dp.toPx()
            val strokeStyle = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)

            val points = aqiVals.mapIndexed { idx, v ->
                val x = idx * (itemWidthPx + spacingPx) + itemWidthPx * 0.5f
                val normY = ((v - minAqi) / spanAqi).coerceIn(0f, 1f)
                val y = topPad + usableH * (1f - normY)
                Offset(x, y)
            }
            val dotColors = aqiVals.map { aqiColor(it) }

            val curvePath = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 0 until points.lastIndex) {
                    val p0 = points[i]
                    val p1 = points[i + 1]
                    val midX = (p0.x + p1.x) * 0.5f
                    cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                }
            }
            val fillPath = Path().apply {
                addPath(curvePath)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }

            onDrawBehind {
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(selectedColor.copy(alpha = 0.24f), Color.Transparent),
                        startY = topPad,
                        endY = size.height
                    )
                )
                drawPath(
                    path = curvePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(aqiColor(minAqi), selectedColor, aqiColor(maxAqi))
                    ),
                    style = strokeStyle
                )
                points.forEachIndexed { idx, pt ->
                    val c = dotColors[idx]
                    val isSel = idx == selectedIndex
                    if (isSel) {
                        drawCircle(color = c.copy(alpha = 0.26f), radius = activeGlowR, center = pt)
                        drawCircle(color = c, radius = activeOuterR, center = pt)
                        drawCircle(color = Color.White, radius = innerDotR, center = pt)
                        textPaint.color = c.toArgb()
                    } else {
                        drawCircle(color = c, radius = outerDotR, center = pt)
                        drawCircle(color = dotCenter, radius = innerDotR, center = pt)
                        textPaint.color = defaultLabelColor
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        aqiVals[idx].toString(),
                        pt.x,
                        pt.y - labelOffsetY,
                        textPaint
                    )
                }
            }
        }
    )
}
