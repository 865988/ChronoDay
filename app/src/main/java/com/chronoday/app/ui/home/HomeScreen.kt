package com.chronoday.app.ui.home

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.HomeCalendarRange
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.domain.model.WeatherCondition
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import com.chronoday.app.ui.components.WeatherAnimatedOverlay
import com.chronoday.app.ui.components.aqiColor
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.components.formatUpdateTime
import com.chronoday.app.ui.components.toGradientBrush
import com.chronoday.app.ui.components.toIcon
import com.chronoday.app.ui.theme.HolidayRestColor
import com.chronoday.app.ui.theme.HolidayWorkColor
import com.chronoday.app.ui.theme.WeekendTextColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToWeather: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToAnniversary: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        viewModel.refreshIfDateChanged()
        onPauseOrDispose {}
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        viewModel.locateCurrentCity(silent = false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "${state.greeting}，时光天气",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        state.todayInfo?.let { info ->
                            Text(
                                text = "${info.date.year}年${info.date.monthValue}月${info.date.dayOfMonth}日 ${info.weekDayText}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isWeatherLoading,
            onRefresh = viewModel::refreshWeather,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 0. 发现新版本轻量提示条
                state.availableUpdate?.let { release ->
                    item {
                        UpdateAvailableBanner(
                            release = release,
                            onOpenUpdate = onOpenSettings,
                            onDismiss = viewModel::dismissUpdateBanner
                        )
                    }
                }

                // 1. 沉浸式今日天气聚合卡片
                item {
                    WeatherSummaryCard(
                        cityName = state.defaultCity?.name ?: "北京",
                        weather = state.weather,
                        isLoading = state.isWeatherLoading,
                        isLocating = state.isLocating,
                        error = state.weatherError,
                        unit = state.temperatureUnit,
                        animationEnabled = state.weatherAnimationEnabled,
                        onClick = onNavigateToWeather,
                        onLocate = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        },
                        onRefresh = viewModel::refreshWeather
                    )
                }

                // 2. 首页可配置日历卡片（支持 一天 / 一周 / 一个月 一键切换，周/月视图支持左右滑动）
                if (state.todayInfo != null) {
                    item {
                        HomeConfigurableCalendarCard(
                            range = state.homeCalendarRange,
                            todayInfo = state.todayInfo!!,
                            selectedDate = state.selectedDate,
                            selectedDayInfo = state.selectedDayInfo,
                            allAnniversaries = state.allAnniversaries,
                            nextHighlightHint = state.nextHighlightHint,
                            getWeekDays = viewModel::getWeekDaysForOffset,
                            getMonthDays = viewModel::getMonthDaysForOffset,
                            getAnniversariesForDays = viewModel::getAnniversariesForDays,
                            onRangeChange = viewModel::setHomeCalendarRange,
                            onSelectDate = viewModel::selectDate,
                            onOpenFullCalendar = onNavigateToCalendar
                        )
                    }
                }

                // 3. 首页纪念日区块：仅在存在且开启「展示在首页」时渲染
                if (state.hasHomeAnniversaries) {
                    item {
                        SectionHeader(
                            title = "纪念日与倒计时",
                            actionText = "全部 (${state.totalAnniversaryCount})",
                            onActionClick = onNavigateToAnniversary
                        )
                    }

                    if (state.homePinnedAnniversaries.isNotEmpty()) {
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(state.homePinnedAnniversaries, key = { it.anniversary.id }) { computed ->
                                    PinnedAnniversaryHeroCard(
                                        computed = computed,
                                        onClick = onNavigateToAnniversary
                                    )
                                }
                            }
                        }
                    }

                    if (state.homeOtherAnniversaries.isNotEmpty()) {
                        items(state.homeOtherAnniversaries, key = { "home_${it.anniversary.id}" }) { item ->
                            CompactAnniversaryRow(computed = item, onClick = onNavigateToAnniversary)
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    release: AppReleaseInfo,
    onOpenUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenUpdate),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "发现新版本：${release.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "点击前往设置页查看，通过浏览器打开下载",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "关闭提示",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun WeatherSummaryCard(
    cityName: String,
    weather: WeatherBundle?,
    isLoading: Boolean,
    isLocating: Boolean,
    error: String?,
    unit: TemperatureUnit,
    animationEnabled: Boolean,
    onClick: () -> Unit,
    onLocate: () -> Unit,
    onRefresh: () -> Unit
) {
    val brush = weather?.current?.let { it.condition.toGradientBrush(it.isDay) }
        ?: WeatherCondition.CLEAR.toGradientBrush(true)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(brush)
            .clickable(onClick = onClick)
    ) {
        if (animationEnabled && weather != null) {
            WeatherAnimatedOverlay(
                condition = weather.current.condition,
                isDay = weather.current.isDay,
                enabled = true,
                modifier = Modifier.matchParentSize()
            )
        } else {
            // 静态晨光装饰光晕
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.width * 0.34f,
                    center = Offset(size.width * 0.88f, size.height * 0.16f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.24f,
                    center = Offset(size.width * 0.1f, size.height * 0.92f)
                )
            }
        }

        Box(modifier = Modifier.padding(20.dp)) {
            if (weather == null && (isLoading || isLocating)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (isLocating) "正在定位当前城市..." else "正在获取 $cityName 天气...",
                        color = Color.White
                    )
                }
            } else if (weather == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cityName, style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = error ?: "点击查看详细天气或下拉刷新",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Row {
                        IconButton(onClick = onLocate) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "定位", tint = Color.White)
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = Color.White)
                        }
                    }
                }
            } else {
                val todayDaily = weather.daily.firstOrNull()
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = weather.cityName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                            weather.airQuality?.let { aqi ->
                                Surface(
                                    color = aqiColor(aqi.aqi).copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "${aqi.category} ${aqi.aqi}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onLocate, modifier = Modifier.size(34.dp)) {
                                if (isLocating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.MyLocation,
                                        contentDescription = "定位当前城市",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "刷新天气",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = formatTemperature(weather.current.tempC, unit),
                                style = MaterialTheme.typography.displayLarge,
                                color = Color.White
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.padding(bottom = 8.dp)) {
                                Text(
                                    text = weather.current.conditionText,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "体感 ${formatTemperature(weather.current.feelsLikeC, unit)} · 湿度 ${weather.current.humidityPercent}%",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.88f)
                                )
                            }
                        }

                        Icon(
                            imageVector = weather.current.condition.toIcon(weather.current.isDay),
                            contentDescription = weather.current.conditionText,
                            tint = Color.White,
                            modifier = Modifier.size(56.dp)
                        )
                    }

                    // 分钟级降水一句话提示（若有）
                    weather.minutelyPrecip?.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val rangeText = if (todayDaily != null) {
                            "今日 ${formatTemperature(todayDaily.tempMinC, unit)} ~ ${formatTemperature(todayDaily.tempMaxC, unit)}"
                        } else {
                            "风速 ${weather.current.windSpeedKmh.toInt()} km/h"
                        }
                        Text(
                            text = rangeText,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                        val cacheHint = if (weather.isFromCache) " · 离线缓存" else ""
                        Text(
                            text = "${weather.providerName} · ${formatUpdateTime(weather.updatedAtEpochMs)}$cacheHint",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}

private const val HOME_PAGER_CENTER = 500
private const val HOME_PAGER_TOTAL = 1001

@Composable
private fun HomeConfigurableCalendarCard(
    range: HomeCalendarRange,
    todayInfo: CalendarDayInfo,
    selectedDate: LocalDate,
    selectedDayInfo: CalendarDayInfo?,
    allAnniversaries: List<Anniversary>,
    nextHighlightHint: String?,
    getWeekDays: (Int) -> List<CalendarDayInfo>,
    getMonthDays: (Int) -> Pair<YearMonth, List<CalendarDayInfo>>,
    getAnniversariesForDays: (List<CalendarDayInfo>, List<Anniversary>) -> Map<LocalDate, List<Anniversary>>,
    onRangeChange: (HomeCalendarRange) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenFullCalendar: () -> Unit
) {
    val activeInfo = selectedDayInfo ?: todayInfo
    val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
    val scope = rememberCoroutineScope()

    val weekPagerState = rememberPagerState(initialPage = HOME_PAGER_CENTER, pageCount = { HOME_PAGER_TOTAL })
    val monthPagerState = rememberPagerState(initialPage = HOME_PAGER_CENTER, pageCount = { HOME_PAGER_TOTAL })

    val headerYearMonth = when (range) {
        HomeCalendarRange.DAY -> YearMonth.from(todayInfo.date)
        HomeCalendarRange.WEEK -> {
            val wDays = remember(weekPagerState.currentPage, todayInfo.date) {
                getWeekDays(weekPagerState.currentPage - HOME_PAGER_CENTER)
            }
            val midDate = wDays.getOrNull(3)?.date ?: todayInfo.date
            YearMonth.from(midDate)
        }
        HomeCalendarRange.MONTH -> YearMonth.from(todayInfo.date).plusMonths((monthPagerState.currentPage - HOME_PAGER_CENTER).toLong())
    }

    val isSwipedAway = when (range) {
        HomeCalendarRange.DAY -> false
        HomeCalendarRange.WEEK -> weekPagerState.currentPage != HOME_PAGER_CENTER
        HomeCalendarRange.MONTH -> monthPagerState.currentPage != HOME_PAGER_CENTER
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 顶部栏：年月 + 回今按钮/下一节气提示 + 一天/一周/一个月 快捷切换胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${headerYearMonth.year}年${headerYearMonth.monthValue}月",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable(onClick = onOpenFullCalendar)
                    )
                    if (isSwipedAway) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onSelectDate(todayInfo.date)
                                    scope.launch {
                                        if (range == HomeCalendarRange.WEEK) {
                                            weekPagerState.animateScrollToPage(HOME_PAGER_CENTER)
                                        } else if (range == HomeCalendarRange.MONTH) {
                                            monthPagerState.animateScrollToPage(HOME_PAGER_CENTER)
                                        }
                                    }
                                }
                        ) {
                            Text(
                                text = "今",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (!nextHighlightHint.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable(onClick = onOpenFullCalendar)
                        ) {
                            Text(
                                text = nextHighlightHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // 一天 / 一周 / 一个月 快捷分段切换器
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(modifier = Modifier.padding(2.dp)) {
                        listOf(
                            HomeCalendarRange.DAY to "日",
                            HomeCalendarRange.WEEK to "周",
                            HomeCalendarRange.MONTH to "月"
                        ).forEach { (itemRange, shortTitle) ->
                            val selected = range == itemRange
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onRangeChange(itemRange) }
                            ) {
                                Text(
                                    text = shortTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            when (range) {
                HomeCalendarRange.DAY -> {
                    // 单日精致模式
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .clickable(onClick = onOpenFullCalendar)
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(MaterialTheme.colorScheme.primary, Color(0xFF38BDF8))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "${todayInfo.date.monthValue}月",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = "${todayInfo.date.dayOfMonth}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "农历 ${todayInfo.lunarMonthDayText}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (todayInfo.holidayBadge != HolidayBadge.NONE) {
                                    Spacer(Modifier.width(8.dp))
                                    val isRest = todayInfo.holidayBadge == HolidayBadge.REST
                                    Surface(
                                        color = (if (isRest) HolidayRestColor else HolidayWorkColor).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isRest) "休" else "班",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isRest) HolidayRestColor else HolidayWorkColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            val sub = buildList {
                                add(todayInfo.lunarYearText)
                                add(todayInfo.weekDayText)
                                todayInfo.solarTerm?.let { add("节气·$it") }
                                todayInfo.festivals.firstOrNull()?.let { add(it) }
                            }.joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Rounded.CalendarMonth,
                            contentDescription = "打开万年历",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HomeCalendarRange.WEEK, HomeCalendarRange.MONTH -> {
                    // 星期表头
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

                    if (range == HomeCalendarRange.WEEK) {
                        HorizontalPager(
                            state = weekPagerState,
                            modifier = Modifier.fillMaxWidth(),
                            beyondViewportPageCount = 1
                        ) { page ->
                            val pageDays = remember(page, todayInfo.date) {
                                getWeekDays(page - HOME_PAGER_CENTER)
                            }
                            val pageAnnivs = remember(pageDays, allAnniversaries) {
                                getAnniversariesForDays(pageDays, allAnniversaries)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                pageDays.forEach { day ->
                                    HomeCalendarDayCell(
                                        modifier = Modifier.weight(1f),
                                        day = day,
                                        isSelected = day.date == selectedDate,
                                        dimOutOfMonth = false,
                                        dayAnniversaries = pageAnnivs[day.date].orEmpty(),
                                        onClick = { onSelectDate(day.date) }
                                    )
                                }
                            }
                        }
                    } else {
                        HorizontalPager(
                            state = monthPagerState,
                            modifier = Modifier.fillMaxWidth(),
                            beyondViewportPageCount = 1
                        ) { page ->
                            val (_, pageDays) = remember(page, todayInfo.date) {
                                getMonthDays(page - HOME_PAGER_CENTER)
                            }
                            val pageAnnivs = remember(pageDays, allAnniversaries) {
                                getAnniversariesForDays(pageDays, allAnniversaries)
                            }
                            Column(modifier = Modifier.fillMaxWidth()) {
                                pageDays.chunked(7).forEach { rowDays ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        rowDays.forEach { day ->
                                            HomeCalendarDayCell(
                                                modifier = Modifier.weight(1f),
                                                day = day,
                                                isSelected = day.date == selectedDate,
                                                dimOutOfMonth = !day.isCurrentMonth,
                                                dayAnniversaries = pageAnnivs[day.date].orEmpty(),
                                                onClick = { onSelectDate(day.date) }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(Modifier.height(10.dp))

                    // 选中日详情摘要
                    val selectedAnnivs = remember(activeInfo.date, allAnniversaries) {
                        getAnniversariesForDays(listOf(activeInfo), allAnniversaries)[activeInfo.date].orEmpty()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenFullCalendar),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeInfo.lunarYearText} · 农历 ${activeInfo.lunarMonthDayText}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            val extra = buildList {
                                activeInfo.holidayName?.let { name ->
                                    val tag = if (activeInfo.holidayBadge == HolidayBadge.REST) "$name(休)" else "$name(调休班)"
                                    add(tag)
                                }
                                activeInfo.solarTerm?.let { add("节气·$it") }
                                activeInfo.festivals.firstOrNull { it != activeInfo.holidayName }?.let { add(it) }
                                selectedAnnivs.firstOrNull()?.let { add("纪念日：${it.title}") }
                            }.joinToString(" · ")
                            if (extra.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = extra,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeInfo.weekDayText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCalendarDayCell(
    modifier: Modifier,
    day: CalendarDayInfo,
    isSelected: Boolean,
    dimOutOfMonth: Boolean,
    dayAnniversaries: List<Anniversary>,
    onClick: () -> Unit
) {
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
        modifier = modifier
            .aspectRatio(0.86f)
            .alpha(if (dimOutOfMonth) 0.35f else 1f)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .then(
                if (day.isToday && !isSelected) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        if (day.holidayBadge != HolidayBadge.NONE) {
            val isRest = day.holidayBadge == HolidayBadge.REST
            Text(
                text = if (isRest) "休" else "班",
                fontSize = 9.sp,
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected || day.isToday) FontWeight.Bold else FontWeight.Medium,
                color = numColor
            )
            Text(
                text = day.shortLabel,
                fontSize = 10.sp,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
        if (dayAnniversaries.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) Color.White
                        else Color(dayAnniversaries.first().colorHex)
                    )
            )
        }
    }
}

@Composable
private fun PinnedAnniversaryHeroCard(
    computed: AnniversaryComputed,
    onClick: () -> Unit
) {
    val baseColor = Color(computed.anniversary.colorHex)
    Box(
        modifier = Modifier
            .width(236.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(baseColor, baseColor.copy(alpha = 0.82f))
                )
            )
            .clickable(onClick = onClick)
            .padding(18.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${computed.anniversary.category.label} · ${computed.anniversary.mode.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = "已置顶",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = computed.anniversary.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = computed.prefixLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.padding(bottom = 3.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = computed.primaryDisplayText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = computed.milestoneHint ?: computed.dateDescription,
                style = MaterialTheme.typography.labelMedium,
                color = if (computed.milestoneHint != null) Color(0xFFFEF08A) else Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactAnniversaryRow(
    computed: AnniversaryComputed,
    onClick: () -> Unit
) {
    val accent = Color(computed.anniversary.colorHex)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = computed.anniversary.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${computed.dateDescription} · ${computed.anniversary.category.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = computed.prefixLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = computed.primaryDisplayText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionText: String,
    onActionClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onActionClick)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = actionText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
