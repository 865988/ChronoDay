package com.chronoday.app.ui.weather

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.LocationOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.data.repository.CityRepository
import com.chronoday.app.domain.model.AirQuality
import com.chronoday.app.domain.model.AstronomyInfo
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HistoricalDayWeather
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.LifeIndex
import com.chronoday.app.domain.model.MinutelyPrecip
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherAlert
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.ui.components.CleanMoonPhaseIcon
import com.chronoday.app.ui.components.WeatherAnimatedOverlay
import com.chronoday.app.ui.components.aqiColor
import com.chronoday.app.ui.components.computeDailyMoonPhaseFraction
import com.chronoday.app.ui.components.drawCleanMoonPhase
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.components.formatUpdateTime
import com.chronoday.app.ui.components.isHourlySlotDaytime
import com.chronoday.app.ui.components.lifeIndexVisual
import com.chronoday.app.ui.components.toGradientBrush
import com.chronoday.app.ui.components.toIcon
import com.chronoday.app.ui.components.toIconTint
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    onOpenSettings: () -> Unit,
    onOpenAstronomyDetail: () -> Unit = {},
    onOpenTimeMachine: () -> Unit = {},
    isTabActive: Boolean = true
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCitySheet by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    var autoPermissionRequested by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted || state.cities.isEmpty()) {
            viewModel.locateCurrentCity(silent = state.cities.isNotEmpty() && !granted)
        }
    }

    // App 从后台切回前台（ON_RESUME）时自动检查缓存是否超过 20 分钟并静默刷新
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        var skippedFirstResume = false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                if (skippedFirstResume) {
                    viewModel.onAppResumed()
                } else {
                    skippedFirstResume = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 首次进入首页且尚未授予定位权限时，自动弹出系统定位权限请求
    LaunchedEffect(Unit) {
        if (!autoPermissionRequested) {
            val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!hasFine && !hasCoarse) {
                autoPermissionRequested = true
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    )
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("时光天气", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    if (state.isQWeatherConfigured && state.selectedCity != null) {
                        IconButton(onClick = onOpenTimeMachine) {
                            Icon(Icons.Outlined.History, contentDescription = "天气时光机")
                        }
                    }
                    IconButton(onClick = { showCitySheet = true }) {
                        Icon(Icons.Rounded.LocationCity, contentDescription = "城市管理")
                    }
                    IconButton(
                        onClick = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    ) {
                        Icon(Icons.Outlined.MyLocation, contentDescription = "定位当前城市")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        val rawSelectedIndex = state.cities.indexOfFirst { it.id == state.selectedCity?.id }
        val selectedIndex = rawSelectedIndex.coerceAtLeast(0)
        val pagerState = androidx.compose.foundation.pager.rememberPagerState(
            initialPage = selectedIndex,
            pageCount = { state.cities.size.coerceAtLeast(1) }
        )
        var lastCitiesSize by remember { mutableStateOf(state.cities.size) }

        // ViewModel 选中城市变化 -> 同步到 Pager（仅当非手动滑动中且目标不同步时执行，避免与手势互相抢占）
        LaunchedEffect(rawSelectedIndex, state.cities.size) {
            val sizeChanged = lastCitiesSize != state.cities.size
            lastCitiesSize = state.cities.size
            if (state.cities.isNotEmpty() && rawSelectedIndex in state.cities.indices) {
                val target = rawSelectedIndex
                if (pagerState.currentPage != target || kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                    if (sizeChanged || kotlin.math.abs(pagerState.currentPage - target) > 1) {
                        pagerState.scrollToPage(target)
                    } else if (!pagerState.isScrollInProgress) {
                        pagerState.animateScrollToPage(target)
                    }
                }
            }
        }

        // 兜底防卡半页：手势/滚动结束后若因嵌套滚动或重绘残留非零偏移，自动吸附回当前页
        LaunchedEffect(pagerState) {
            androidx.compose.runtime.snapshotFlow { pagerState.isScrollInProgress }
                .distinctUntilChanged()
                .collect { scrolling ->
                    if (!scrolling && kotlin.math.abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                        pagerState.animateScrollToPage(pagerState.currentPage)
                    }
                }
        }

        val latestCities by androidx.compose.runtime.rememberUpdatedState(state.cities)
        // 仅当用户手动滑动稳定到新页面（settledPage 自身变化）时，反向同步 ViewModel，不因 cities.size 变化误触发回滚
        LaunchedEffect(pagerState) {
            androidx.compose.runtime.snapshotFlow { pagerState.settledPage }
                .distinctUntilChanged()
                .drop(1)
                .collect { settled ->
                    if (latestCities.isNotEmpty() && settled in latestCities.indices) {
                        viewModel.selectCityByIndex(settled)
                    }
                }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 顶部城市切换 Chips 独立作用域：仅 Chips 跟随滑动偏移渐变，避免整页 HorizontalPager 逐帧重组
            if (state.cities.size > 1) {
                CitySwitcherBar(
                    cities = state.cities,
                    pagerState = pagerState,
                    onSelectCity = { city -> viewModel.selectCity(city) }
                )
            }

            PullToRefreshBox(
                isRefreshing = (state.isLoading || state.isLocating) && state.weather != null,
                onRefresh = viewModel::refresh,
                modifier = Modifier.weight(1f)
            ) {
                androidx.compose.foundation.pager.HorizontalPager(
                    state = pagerState,
                    key = { page -> state.cities.getOrNull(page)?.id ?: page },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val pageCity = state.cities.getOrNull(page)
                    val weather = pageCity?.let { state.weatherByCityId[it.id] }
                        ?: if (pageCity?.id == state.selectedCity?.id) state.weather else null
                    val isPageVisibleActive by remember(pagerState, page) {
                        derivedStateOf { pagerState.settledPage == page || pagerState.targetPage == page }
                    }
                    val listState = rememberLazyListState()
                    val pageScrollToTopTrigger = if (state.lastRefreshedCityId == pageCity?.id) {
                        state.scrollToTopTriggerId
                    } else {
                        0L
                    }
                    LaunchedEffect(pageScrollToTopTrigger) {
                        if (pageScrollToTopTrigger > 0L &&
                            (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
                        ) {
                            listState.animateScrollToItem(0)
                        }
                    }
                    val isHourlyCardFullyVisible by remember(listState) {
                        derivedStateOf {
                            val layoutInfo = listState.layoutInfo
                            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == "hourly_forecast" }
                                ?: return@derivedStateOf false
                            val viewportHeight = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
                            if (viewportHeight <= 0) return@derivedStateOf false
                            if (itemInfo.size > viewportHeight) {
                                // 极端矮屏（卡片本身高于整个视口）时兜底放行，避免永远无法滑动
                                true
                            } else {
                                itemInfo.offset >= layoutInfo.viewportStartOffset &&
                                    (itemInfo.offset + itemInfo.size) <= layoutInfo.viewportEndOffset
                            }
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        state.availableUpdate?.let { release ->
                            item {
                                val context = androidx.compose.ui.platform.LocalContext.current
                                Card(
                                    onClick = {
                                        runCatching {
                                            val targetUrl = release.bestDownloadUrl(preferProxy = true)
                                            if (targetUrl.isNotBlank()) {
                                                context.startActivity(
                                                    android.content.Intent(
                                                        android.content.Intent.ACTION_VIEW,
                                                        android.net.Uri.parse(targetUrl)
                                                    )
                                                )
                                            }
                                        }
                                        viewModel.dismissUpdateBanner()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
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
                                            androidx.compose.material.icons.Icons.Rounded.SystemUpdate,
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
                                                text = "点击直接通过浏览器下载安装包",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            )
                                        }
                                        IconButton(onClick = viewModel::dismissUpdateBanner, modifier = Modifier.size(28.dp)) {
                                            Icon(
                                                androidx.compose.material.icons.Icons.Rounded.Close,
                                                contentDescription = "关闭提示",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.cities.isEmpty() && !state.isLocating) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(24.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.MyLocation,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                        Text(
                                            text = "获取当前位置以展示实时天气",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = state.errorMessage ?: "开启位置权限可自动获取本地天气，或手动搜索添加城市",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    locationPermissionLauncher.launch(
                                                        arrayOf(
                                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                                            Manifest.permission.ACCESS_FINE_LOCATION
                                                        )
                                                    )
                                                }
                                            ) {
                                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("重新定位")
                                            }
                                            OutlinedButton(onClick = { showCitySheet = true }) {
                                                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("手动搜索城市")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (state.errorMessage != null && weather == null) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = state.errorMessage ?: "加载失败",
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        TextButton(onClick = viewModel::refresh) {
                                            Text("点击重试")
                                        }
                                    }
                                }
                            }
                        }

                        if (weather == null && (state.isLoading || state.isLocating)) {
                            item {
                                WeatherLoadingAnimation(
                                    message = if (state.isLocating) "正在获取当前位置" else "正在努力加载",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillParentMaxHeight(0.76f)
                                )
                            }
                        } else if (weather != null) {
                            // 1. 沉浸式渐变天气主卡片
                            item {
                                WeatherHeroCard(
                                    weather = weather,
                                    unit = state.temperatureUnit,
                                    animationEnabled = state.weatherAnimationEnabled && isTabActive && isPageVisibleActive,
                                    locationDetail = pageCity?.locationDetail.orEmpty()
                                )
                            }

                            // 2. 天气预警横幅（多条预警默认展示首条 + 展开/收起角标，避免顶出逐小时预报）
                            if (weather.alerts.isNotEmpty()) {
                                item(key = "alerts_${pageCity?.id ?: 0L}") {
                                    var alertsExpanded by remember(pageCity?.id, weather.alerts.size) { mutableStateOf(false) }
                                    val visibleAlerts = if (alertsExpanded || weather.alerts.size <= 1) {
                                        weather.alerts
                                    } else {
                                        weather.alerts.take(1)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        visibleAlerts.forEach { alert ->
                                            WeatherAlertCard(alert)
                                        }
                                        if (weather.alerts.size > 1) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                                modifier = Modifier
                                                    .align(Alignment.CenterHorizontally)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable { alertsExpanded = !alertsExpanded }
                                            ) {
                                                Text(
                                                    text = if (alertsExpanded) {
                                                        "收起其余 ${weather.alerts.size - 1} 条预警 ▲"
                                                    } else {
                                                        "共 ${weather.alerts.size} 条预警 · 展开全部 ▼"
                                                    },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. 分钟级降水卡片（和风天气 /v7/minutely/5m）
                            weather.minutelyPrecip?.let { minutely ->
                                item {
                                    MinutelyPrecipCard(minutely = minutely)
                                }
                            }

                            // 4. 逐小时预报（24 小时横向滑动；仅完整露出时允许横滑，避免与切城市冲突）
                            if (weather.hourly.isNotEmpty()) {
                                item(key = "hourly_forecast") {
                                    HourlyForecastCard(
                                        hourly = weather.hourly,
                                        unit = state.temperatureUnit,
                                        sunrise = weather.astronomy?.sunrise,
                                        sunset = weather.astronomy?.sunset,
                                        horizontalScrollEnabled = isHourlyCardFullyVisible,
                                        resetScrollTrigger = if (state.lastRefreshedCityId == pageCity?.id) {
                                            state.refreshTriggerId
                                        } else {
                                            0L
                                        }
                                    )
                                }
                            }

                            // 5. 多日预报（默认 7 天，支持展开 15 天）
                            if (weather.daily.isNotEmpty()) {
                                item {
                                    DailyForecastCard(
                                        daily = weather.daily,
                                        unit = state.temperatureUnit
                                    )
                                }
                            }

                            // 6. 空气质量 AQI 详情卡片（含健康建议与未来 3 天预报）
                            weather.airQuality?.let { air ->
                                item {
                                    AirQualityDetailCard(air = air)
                                }
                            }

                            // 7. 日出日落天文弧线 + 月相卡片（点击进入日月之行详情页）
                            weather.astronomy?.let { astro ->
                                item {
                                    AstronomyCard(
                                        astronomy = astro,
                                        refreshKey = weather.updatedAtEpochMs,
                                        onClick = onOpenAstronomyDetail
                                    )
                                }
                            }

                            // 8. 详细气象指标宫格
                            item {
                                WeatherMetricsGrid(weather = weather, unit = state.temperatureUnit)
                            }

                            // 9. 生活指数双列彩色卡片
                            if (weather.lifeIndices.isNotEmpty()) {
                                item {
                                    LifeIndicesGridCard(indices = weather.lifeIndices)
                                }
                            }

                            // 10. 未配置和风 Key 时的可选升级提示
                            if (!state.isQWeatherConfigured) {
                                item {
                                    Card(
                                        onClick = onOpenSettings,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(20.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("当前使用 Open-Meteo 免费数据源", style = MaterialTheme.typography.titleSmall)
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    "在设置页填入和风天气 Key 后，可解锁分钟级降水、24 小时/15 天预报、空气质量健康建议与天气时光机。",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(20.dp)) }
                    }
                }
            }
        }
    }

    com.chronoday.app.ui.components.TopFloatingToast(
        message = state.statusMessage,
        onDismiss = viewModel::clearStatusMessage,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }

    if (showCitySheet) {
        CityManagementSheet(
            viewModel = viewModel,
            onDismiss = { showCitySheet = false }
        )
    }
}

@Composable
private fun CitySwitcherBar(
    cities: List<City>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    onSelectCity: (City) -> Unit
) {
    val chipRowState = androidx.compose.foundation.lazy.rememberLazyListState()
    val targetChipIndex by remember(pagerState, cities.size) {
        derivedStateOf { pagerState.targetPage.coerceIn(0, (cities.size - 1).coerceAtLeast(0)) }
    }
    LaunchedEffect(targetChipIndex, cities.size) {
        if (targetChipIndex in cities.indices) {
            val layoutInfo = chipRowState.layoutInfo
            val viewportWidth = layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset
            val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetChipIndex }
            val itemWidth = visibleItem?.size ?: 160
            // 尽量将目标城市居中滚入视野，避免被屏幕左右边缘遮挡
            val centerOffset = -((viewportWidth - itemWidth) / 2).coerceAtLeast(0)
            chipRowState.animateScrollToItem(
                index = targetChipIndex,
                scrollOffset = centerOffset
            )
        }
    }

    val exactPage = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val selectedContainer = MaterialTheme.colorScheme.secondaryContainer
    val selectedContent = MaterialTheme.colorScheme.onSecondaryContainer
    val unselectedContent = MaterialTheme.colorScheme.onSurfaceVariant
    val unselectedBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)

    LazyRow(
        state = chipRowState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(cities.size, key = { cities[it].id }) { index ->
            val city = cities[index]
            val fraction = (1f - kotlin.math.abs(exactPage - index)).coerceIn(0f, 1f)
            val containerColor = androidx.compose.ui.graphics.lerp(Color.Transparent, selectedContainer, fraction)
            val contentColor = androidx.compose.ui.graphics.lerp(unselectedContent, selectedContent, fraction)
            val borderColor = androidx.compose.ui.graphics.lerp(unselectedBorder, Color.Transparent, fraction)

            FilterChip(
                selected = fraction >= 0.5f,
                onClick = { onSelectCity(city) },
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    containerColor = containerColor,
                    selectedContainerColor = containerColor,
                    labelColor = contentColor,
                    selectedLabelColor = contentColor,
                    iconColor = contentColor,
                    selectedLeadingIconColor = contentColor
                ),
                border = BorderStroke(1.dp, borderColor),
                leadingIcon = if (city.isCurrentLocation) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = "当前定位",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else null,
                label = {
                    Text(city.name)
                }
            )
        }
    }
}

@Composable
private fun WeatherHeroCard(
    weather: WeatherBundle,
    unit: TemperatureUnit,
    animationEnabled: Boolean,
    locationDetail: String = ""
) {
    val todayDaily = weather.daily.firstOrNull()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(weather.current.condition.toGradientBrush(weather.current.isDay))
    ) {
        if (animationEnabled) {
            WeatherAnimatedOverlay(
                condition = weather.current.condition,
                isDay = weather.current.isDay,
                enabled = true,
                modifier = Modifier.matchParentSize()
            )
        } else {
            // 静态柔和装饰光晕（关闭动态背景动画时显示）
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 0.88f, size.height * 0.18f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.width * 0.28f,
                    center = Offset(size.width * 0.12f, size.height * 0.92f)
                )
            }
        }

        // 护眼暗角渐变遮罩：隔离天气粒子动效与前景文字，确保所有天气下白字清晰锐利
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x360B1220),
                            Color(0x180B1220),
                            Color(0x4A0B1220)
                        )
                    )
                )
        )

        val heroShadow = androidx.compose.ui.graphics.Shadow(
            color = Color(0x52000000),
            offset = Offset(0f, 2f),
            blurRadius = 6f
        )

        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = weather.cityName,
                        style = MaterialTheme.typography.headlineMedium.copy(shadow = heroShadow),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (locationDetail.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = locationDetail,
                                style = MaterialTheme.typography.labelMedium.copy(shadow = heroShadow),
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = formatTemperature(weather.current.tempC, unit),
                        style = MaterialTheme.typography.displayLarge.copy(shadow = heroShadow),
                        color = Color.White
                    )
                    val highLow = todayDaily?.let {
                        " · ${formatTemperature(it.tempMinC, unit)} ~ ${formatTemperature(it.tempMaxC, unit)}"
                    }.orEmpty()
                    Text(
                        text = "${weather.current.conditionText}$highLow",
                        style = MaterialTheme.typography.titleMedium.copy(shadow = heroShadow),
                        color = Color.White.copy(alpha = 0.96f)
                    )
                }

                // 右上角彩色立体动态天气主图标，与背景太阳/月亮/云雾/雨雪动效精准呼应
                com.chronoday.app.ui.components.AnimatedWeatherHeroIcon(
                    condition = weather.current.condition,
                    isDay = weather.current.isDay,
                    animate = animationEnabled,
                    moonPhaseKey = weather.updatedAtEpochMs,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(84.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            // 4 格深色微透明毛玻璃快捷指标（体感 / 湿度 / 风力 / 空气质量）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val windText = buildString {
                    if (weather.current.windDir.isNotBlank()) append(weather.current.windDir.take(2))
                    if (weather.current.windScale.isNotBlank()) {
                        append("${weather.current.windScale}级")
                    } else {
                        append("${weather.current.windSpeedKmh.toInt()}km/h")
                    }
                }
                val aqi = weather.airQuality
                val aqiLabel = if (aqi != null) "空气 ${aqi.aqi}" else "空气"
                val aqiText = aqi?.category?.takeIf { it.isNotBlank() } ?: "--"
                val aqiTint = if (aqi != null) aqiColor(aqi.aqi) else Color.White.copy(alpha = 0.85f)

                HeroGlassPill(
                    icon = Icons.Rounded.Thermostat,
                    iconTint = Color(0xFFFBBF24),
                    label = "体感",
                    value = formatTemperature(weather.current.feelsLikeC, unit),
                    modifier = Modifier.weight(0.85f)
                )
                HeroGlassPill(
                    icon = Icons.Rounded.WaterDrop,
                    iconTint = Color(0xFF38BDF8),
                    label = "湿度",
                    value = "${weather.current.humidityPercent}%",
                    modifier = Modifier.weight(0.85f)
                )
                HeroGlassPill(
                    icon = Icons.Rounded.Air,
                    iconTint = Color(0xFF5EEAD4),
                    label = "风力",
                    value = windText.ifBlank { "微风" },
                    modifier = Modifier.weight(1.15f)
                )
                HeroGlassPill(
                    icon = Icons.Rounded.Eco,
                    iconTint = aqiTint,
                    label = aqiLabel,
                    value = aqiText,
                    modifier = Modifier.weight(1.15f)
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val cmp = weather.yesterdayComparison
                if (cmp != null) {
                    Surface(
                        color = Color(0x380F172A),
                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.22f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Text(
                            text = "⏱ ${cmp.summary}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = "更新于 ${formatUpdateTime(weather.updatedAtEpochMs)}",
                    style = MaterialTheme.typography.labelSmall.copy(shadow = heroShadow),
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun HeroGlassPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color(0x380F172A),
        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.22f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MinutelyPrecipCard(minutely: MinutelyPrecip) {
    val maxPrecip = (minutely.points.maxOfOrNull { it.precipMm } ?: 0.0).coerceAtLeast(0.1)
    val hasRain = minutely.points.any { it.precipMm > 0.0 }
    val recent5MinPrecip = minutely.points.firstOrNull()?.precipMm ?: 0.0

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0284C7).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Umbrella,
                        contentDescription = null,
                        tint = Color(0xFF0284C7),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("未来 2 小时分钟级降水", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = minutely.summary.ifBlank { if (hasRain) "未来两小时预计有降水" else "未来两小时无降水" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (recent5MinPrecip > 0.0) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = Color(0xFF0284C7).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${String.format(java.util.Locale.US, "%.2f", recent5MinPrecip)} mm",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0284C7),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (hasRain && minutely.points.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    minutely.points.take(24).forEach { pt ->
                        val ratio = (pt.precipMm / maxPrecip).toFloat().coerceIn(0.06f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(if (pt.precipMm > 0.0) ratio else 0.08f)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(
                                    if (pt.precipMm > 0.0) Color(0xFF0EA5E9)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("现在", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("1 小时后", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("2 小时后", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun WeatherAlertCard(alert: WeatherAlert) {
    var showDetail by remember { mutableStateOf(false) }
    val displayTitle = alert.title.ifBlank { "${alert.typeName}预警" }

    Card(
        onClick = { showDetail = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = "天气预警",
                tint = Color(0xFFD97706),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF92400E)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = alert.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFF78350F),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showDetail) {
        AlertDialog(
            onDismissRequest = { showDetail = false },
            icon = {
                Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = Color(0xFFD97706),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val tags = listOf(
                        alert.typeName,
                        formatAlertSeverity(alert.severity)
                    ).filter { it.isNotBlank() }.distinct()
                    if (tags.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tags.forEach { tag ->
                                Surface(
                                    color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFB45309),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    val timeParts = listOfNotNull(
                        alert.issuedTime?.takeIf { it.isNotBlank() }?.let { "发布 $it" },
                        alert.expireTime?.takeIf { it.isNotBlank() }?.let { "有效至 $it" }
                    )
                    if (timeParts.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = timeParts.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Text(
                        text = alert.text.ifBlank { "暂无详细预警说明" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetail = false }) {
                    Text("知道了")
                }
            }
        )
    }
}

private fun formatAlertSeverity(raw: String): String {
    return when (raw.trim().lowercase()) {
        "" -> ""
        "cancel" -> "已解除"
        "none", "unknown" -> ""
        "standard" -> "标准"
        "minor" -> "轻微"
        "moderate" -> "中等"
        "major" -> "较重"
        "severe" -> "严重"
        "extreme" -> "特别严重"
        else -> raw.trim()
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HourlyForecastCard(
    hourly: List<HourlyWeather>,
    unit: TemperatureUnit,
    sunrise: String? = null,
    sunset: String? = null,
    horizontalScrollEnabled: Boolean = true,
    resetScrollTrigger: Long = 0L
) {
    val displayHourly = hourly.take(24)
    val displayTemps = displayHourly.map { it.tempC }
    var selectedHourIndex by remember { mutableStateOf<Int?>(null) }
    val scrollState = rememberScrollState()
    LaunchedEffect(resetScrollTrigger) {
        if (resetScrollTrigger > 0L && scrollState.value > 0) {
            scrollState.animateScrollTo(0)
        }
    }
    val isHorizontalScrollEnabled by rememberUpdatedState(horizontalScrollEnabled)
    val consumeHorizontalNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset = if (isHorizontalScrollEnabled && source == NestedScrollSource.UserInput) {
                Offset(x = available.x, y = 0f)
            } else {
                // 未完整展示时不拦截横向冒泡（交由外层 HorizontalPager 切城市）；
                // Fling（SideEffect）撞到边界时返回 Zero，让 DefaultFlingBehavior 立即终止惯性动画，
                // 避免 scrollState.isScrollInProgress 残留导致第一下竖向上滑被横向抢占
                Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity
            ): Velocity = if (isHorizontalScrollEnabled) {
                Velocity(x = available.x, y = 0f)
            } else {
                Velocity.Zero
            }
        }
    }
    val itemSpacing = 8.dp
    val contentHorizontalPadding = 16.dp

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Text(
                text = "逐小时预报",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(Modifier.height(10.dp))

            // 24 小时温度趋势折线图与下方时间格同步横向拖动（首屏 5 格按实际宽度均分对齐左右基准线，关闭边缘拉伸回弹）
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.foundation.LocalOverscrollConfiguration provides null
            ) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val visibleSlotCount = 5
                    val itemWidth = ((maxWidth - contentHorizontalPadding * 2 - itemSpacing * (visibleSlotCount - 1)) / visibleSlotCount)
                        .coerceAtLeast(56.dp)
                    val totalContentWidth = itemWidth * displayHourly.size + itemSpacing * (displayHourly.size - 1).coerceAtLeast(0)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(consumeHorizontalNestedScroll)
                            .horizontalScroll(scrollState, enabled = horizontalScrollEnabled)
                    ) {
                        Column(
                            modifier = Modifier
                                .width(totalContentWidth + contentHorizontalPadding * 2)
                                .padding(horizontal = contentHorizontalPadding)
                        ) {
                            if (displayTemps.size >= 2) {
                                HourlyTempTrendCanvas(
                                    temps = displayTemps,
                                    tempLabels = displayHourly.map { formatTemperature(it.tempC, unit) },
                                    itemWidth = itemWidth,
                                    itemSpacing = itemSpacing,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(66.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                            ) {
                                displayHourly.forEachIndexed { idx, item ->
                                    val isDay = isHourlySlotDaytime(item.displayHour, sunrise, sunset)
                                    val windText = buildString {
                                        if (item.windDir.isNotBlank()) append(item.windDir.take(2))
                                        if (item.windScale.isNotBlank()) append("${item.windScale}级")
                                    }
                                    val extraMetric = when {
                                        (item.precipMm ?: 0.0) > 0.0 -> "${item.precipMm}mm"
                                        (item.precipProbability ?: 0) > 0 -> "${item.precipProbability}%"
                                        item.humidityPercent != null -> "湿${item.humidityPercent}%"
                                        else -> null
                                    }

                                    val isCrossDayMidnight = idx > 0 && item.displayHour == "00:00"
                                    val hourLabel = if (isCrossDayMidnight) "明天" else item.displayHour

                                    Surface(
                                        onClick = { selectedHourIndex = idx },
                                        modifier = Modifier.width(itemWidth),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 3.dp)
                                        ) {
                                            Text(
                                                text = hourLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (isCrossDayMidnight) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (isCrossDayMidnight) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Icon(
                                                imageVector = item.condition.toIcon(isDay),
                                                contentDescription = item.conditionText,
                                                tint = item.condition.toIconTint(isDay),
                                                modifier = Modifier.size(22.dp)
                                            )
                                            if (windText.isNotBlank() || extraMetric != null) {
                                                Spacer(Modifier.height(6.dp))
                                            }
                                            if (windText.isNotBlank()) {
                                                Text(
                                                    text = windText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            extraMetric?.let { extra ->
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
        }
    }

    selectedHourIndex?.let { activeIdx ->
        if (activeIdx in displayHourly.indices) {
            HourlyWeatherDetailDialog(
                hourly = displayHourly,
                initialIndex = activeIdx,
                unit = unit,
                sunrise = sunrise,
                sunset = sunset,
                onDismiss = { selectedHourIndex = null }
            )
        }
    }
}

@Composable
private fun HourlyTempTrendCanvas(
    temps: List<Double>,
    tempLabels: List<String> = emptyList(),
    itemWidth: Dp,
    itemSpacing: Dp,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val labelTextColor = MaterialTheme.colorScheme.onSurface
    val density = androidx.compose.ui.platform.LocalDensity.current
    val textPaint = remember(labelTextColor, density) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = labelTextColor.toArgb()
            textSize = with(density) { 11.sp.toPx() }
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }
    val minT = temps.minOrNull() ?: 0.0
    val maxT = temps.maxOrNull() ?: 1.0
    val spanT = (maxT - minT).coerceAtLeast(1.0)

    Canvas(modifier = modifier) {
        val topPad = if (tempLabels.isNotEmpty()) 20.dp.toPx() else 8f
        val bottomPad = 8.dp.toPx()
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val itemWidthPx = itemWidth.toPx()
        val spacingPx = itemSpacing.toPx()
        val path = androidx.compose.ui.graphics.Path()
        val points = temps.mapIndexed { idx, temp ->
            val normY = ((temp - minT) / spanT).toFloat()
            val x = idx * (itemWidthPx + spacingPx) + itemWidthPx * 0.5f
            val y = topPad + (1f - normY) * usableH
            Offset(x, y)
        }
        if (points.size >= 2) {
            val firstPt = points.first()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color(0xFF38BDF8)),
                    startX = 0f,
                    endX = firstPt.x
                ),
                start = Offset(0f, firstPt.y),
                end = firstPt,
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
            val lastPt = points.last()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color(0xFFF59E0B), Color.Transparent),
                    startX = lastPt.x,
                    endX = size.width
                ),
                start = lastPt,
                end = Offset(size.width, lastPt.y),
                strokeWidth = 5f,
                cap = StrokeCap.Round
            )
        }
        points.forEachIndexed { idx, pt ->
            if (idx == 0) path.moveTo(pt.x, pt.y)
            else {
                val prev = points[idx - 1]
                val midX = (prev.x + pt.x) / 2f
                path.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
            }
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), lineColor, Color(0xFFF59E0B))),
            style = Stroke(width = 5f, cap = StrokeCap.Round)
        )
        val labelOffsetY = 9.dp.toPx()
        points.forEachIndexed { idx, pt ->
            drawCircle(color = Color.White, radius = 6f, center = pt)
            drawCircle(color = lineColor, radius = 3.5f, center = pt)
            val label = tempLabels.getOrNull(idx)
            if (!label.isNullOrBlank()) {
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    pt.x,
                    (pt.y - labelOffsetY).coerceAtLeast(textPaint.textSize),
                    textPaint
                )
            }
        }
    }
}

@Composable
private fun DailyForecastCard(
    daily: List<DailyWeather>,
    unit: TemperatureUnit
) {
    var expanded by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<DailyWeather?>(null) }
    val hasMoreThan7 = daily.size > 7
    val visibleDays = if (expanded && hasMoreThan7) daily else daily.take(7)
    val globalMin = visibleDays.minOfOrNull { it.tempMinC } ?: 0.0
    val globalMax = visibleDays.maxOfOrNull { it.tempMaxC } ?: 30.0
    val span = (globalMax - globalMin).coerceAtLeast(1.0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (expanded && hasMoreThan7) "未来 ${daily.size} 天预报" else "未来 7 天预报",
                    style = MaterialTheme.typography.titleMedium
                )
                if (hasMoreThan7 && expanded) {
                    Text(
                        text = "收起",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { expanded = false }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            visibleDays.forEachIndexed { index, item ->
                val startFrac = ((item.tempMinC - globalMin) / span).toFloat().coerceIn(0f, 0.85f)
                val widthFrac = ((item.tempMaxC - item.tempMinC) / span).toFloat().coerceIn(0.15f, 1f - startFrac)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedDay = item }
                        .padding(vertical = 10.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDailyDateLabel(item.dateIso, index),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.width(56.dp)
                    )
                    Icon(
                        imageVector = item.condition.toIcon(true),
                        contentDescription = item.conditionText,
                        tint = item.condition.toIconTint(true),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.conditionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(58.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatTemperature(item.tempMinC, unit),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(34.dp)
                    )
                    // 精准按容器实际宽度计算的温度区间渐变条
                    androidx.compose.foundation.layout.BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        val barStart = maxWidth * startFrac
                        val barWidth = (maxWidth * widthFrac).coerceAtLeast(10.dp)
                        Box(
                            modifier = Modifier
                                .padding(start = barStart)
                                .width(barWidth)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF38BDF8), Color(0xFFF59E0B), Color(0xFFFB7185))
                                    )
                                )
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatTemperature(item.tempMaxC, unit),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (index < visibleDays.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
            if (hasMoreThan7) {
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "收起至 7 天" else "展开查看未来 ${daily.size} 天")
                    }
                }
            }
        }
    }

    selectedDay?.let { day ->
        val dayWind = listOfNotNull(day.windDirDay?.takeIf { it.isNotBlank() }, day.windScaleDay?.takeIf { it.isNotBlank() }?.let { "${it}级" }).joinToString(" ")
        val nightWind = listOfNotNull(day.windDirNight?.takeIf { it.isNotBlank() }, day.windScaleNight?.takeIf { it.isNotBlank() }?.let { "${it}级" }).joinToString(" ")
        val detailItems = buildList {
            add("白天天气" to day.conditionText)
            day.textNight?.takeIf { it.isNotBlank() }?.let { add("夜间天气" to it) }
            if (dayWind.isNotBlank()) add("白天风力" to dayWind)
            if (nightWind.isNotBlank()) add("夜间风力" to nightWind)
            val probText = when {
                day.precipProbDay != null && day.precipProbNight != null -> "白天 ${day.precipProbDay}% · 夜间 ${day.precipProbNight}%"
                day.precipProbability != null -> "${day.precipProbability}%"
                else -> null
            }
            probText?.let { add("降水概率" to it) }
            day.windGustMaxKmh?.takeIf { it > 0.0 }?.let {
                add("最大阵风" to "${kotlin.math.round(it).toInt()} km/h")
            }
            day.humidityPercent?.let { add("相对湿度" to "$it%") }
            day.precipMm?.let { add("降水量" to "${String.format(java.util.Locale.US, "%.1f", it)} mm") }
            day.cloudPercent?.let { add("云量" to "$it%") }
            day.uvIndexMax?.let { add("紫外线" to "${it.toInt()} 级") }
            day.pressureHpa?.let { add("气压" to "${it.toInt()} hPa") }
            day.visibilityKm?.let { add("能见度" to "${it.toInt()} km") }
            if (!day.sunrise.isNullOrBlank() && !day.sunset.isNullOrBlank()) {
                add("日出 / 日落" to "${day.sunrise} / ${day.sunset}")
            }
            if (!day.moonrise.isNullOrBlank() && !day.moonset.isNullOrBlank()) {
                add("月出 / 月落" to "${day.moonrise} / ${day.moonset}")
            }
            day.moonPhase?.takeIf { it.isNotBlank() }?.let { add("月相" to it) }
        }

        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedDay = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(day.dateIso, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        day.tempAvgC?.let { avg ->
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "日均 ${formatTemperature(avg, unit, withUnit = true)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${formatTemperature(day.tempMinC, unit)} ~ ${formatTemperature(day.tempMaxC, unit)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    detailItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { (k, v) ->
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Text(
                                            text = k,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = v,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDay = null }) {
                    Text("知道了")
                }
            }
        )
    }
}

@Composable
private fun AirQualityDetailCard(air: AirQuality) {
    val color = aqiColor(air.aqi)
    val progress = (air.aqi / 300f).coerceIn(0.04f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("空气质量", style = MaterialTheme.typography.titleMedium)
                    air.primary?.let { primary ->
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "首要污染物 $primary",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = color.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "${air.aqi} · ${air.category}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = color,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // AQI 彩虹渐变进度条
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF16A34A),
                                Color(0xFFEAB308),
                                Color(0xFFF97316),
                                Color(0xFFEF4444),
                                Color(0xFF9333EA)
                            )
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            // 细分污染物宫格
            val pollutants = buildList {
                air.pm25?.let { add("PM2.5" to "${it.toInt()}") }
                air.pm10?.let { add("PM10" to "${it.toInt()}") }
                air.o3?.let { add("O₃" to "${it.toInt()}") }
                air.no2?.let { add("NO₂" to "${it.toInt()}") }
                air.so2?.let { add("SO₂" to "${it.toInt()}") }
                air.co?.let { add("CO" to "$it") }
            }
            if (pollutants.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pollutants.take(6).forEach { (label, value) ->
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 健康影响与人群建议（和风 v1 AirQuality）
            val adviceText = listOfNotNull(
                air.healthEffect,
                air.generalAdvice?.let { "一般人群：$it" },
                air.sensitiveAdvice?.let { "敏感人群：$it" }
            ).joinToString("\n")
            if (adviceText.isNotBlank()) {
                Surface(
                    color = color.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = adviceText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            // 未来 3 天空气质量预报（和风 v1 AirQuality Daily）
            if (air.dailyForecast.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    air.dailyForecast.take(3).forEachIndexed { idx, day ->
                        val dayColor = aqiColor(day.aqi)
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = formatDailyDateLabel(day.dateIso, idx),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${day.aqi} · ${day.category}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dayColor,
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
}

@Composable
private fun AstronomyCard(
    astronomy: AstronomyInfo,
    refreshKey: Long = 0L,
    onClick: () -> Unit
) {
    val sunState = computeSunOrbitState(astronomy.sunrise, astronomy.sunset)
    val daylightLabel = formatDaylightDuration(astronomy.sunrise, astronomy.sunset)
    val hasMoon = !astronomy.moonrise.isNullOrBlank() || !astronomy.moonset.isNullOrBlank()
    val moonState = if (hasMoon) computeMoonOrbitState(astronomy.moonrise, astronomy.moonset) else null

    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "astroPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.18f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(2200),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "sunHaloPulse"
    )
    val horizonColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val currentDate = LocalDate.now()
    val dailyMoonPhase = remember(refreshKey, currentDate) {
        computeDailyMoonPhaseFraction(currentDate)
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("日月之行", style = MaterialTheme.typography.titleMedium)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    daylightLabel?.let { dur ->
                        Surface(
                            color = Color(0xFFF59E0B).copy(alpha = 0.13f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "昼长 $dur",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD97706),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    astronomy.moonPhase?.let { phase ->
                        Surface(
                            color = Color(0xFF6366F1).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CleanMoonPhaseIcon(
                                    phaseFraction = dailyMoonPhase,
                                    litColor = Color(0xFF6366F1),
                                    newMoonDiscColor = Color(0xFF6366F1).copy(alpha = 0.28f),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = phase,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6366F1),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 太阳运行轨迹（晨昏渐变光晕正弦曲线）
            CelestialOrbitCanvas(
                progress = sunState.dayProgress,
                isAboveHorizon = sunState.isDaytime,
                isBeforeRise = sunState.isBeforeSunrise,
                pulseScale = pulseScale,
                horizonColor = horizonColor,
                fillTopColor = if (sunState.isDaytime) Color(0x48FBBF24) else Color(0x28FBBF24),
                arcColors = listOf(Color(0xFFFB923C), Color(0xFFF59E0B), Color(0xFFF472B6)),
                belowStrokeColor = Color(0xFFFB923C).copy(alpha = 0.38f),
                riseNodeColor = Color(0xFFFB923C),
                setNodeColor = Color(0xFFF472B6),
                orbCoreColor = Color(0xFFF59E0B),
                orbHaloColor = Color(0xFFFBBF24),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(98.dp)
                    .padding(horizontal = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WbTwilight, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("日出 ${astronomy.sunrise ?: "--:--"}", style = MaterialTheme.typography.bodyMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("日落 ${astronomy.sunset ?: "--:--"}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.WbTwilight, contentDescription = null, tint = Color(0xFFEA580C), modifier = Modifier.size(18.dp))
                }
            }

            if (hasMoon && moonState != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

                // 月亮运行轨迹（与日出日落风格一致的冷月星辉渐变曲线 + 逐日连续月相形态）
                CelestialOrbitCanvas(
                    progress = moonState.dayProgress,
                    isAboveHorizon = moonState.isDaytime,
                    isBeforeRise = moonState.isBeforeSunrise,
                    pulseScale = pulseScale,
                    horizonColor = horizonColor,
                    fillTopColor = if (moonState.isDaytime) Color(0x42818CF8) else Color(0x24818CF8),
                    arcColors = listOf(Color(0xFF60A5FA), Color(0xFF818CF8), Color(0xFFA78BFA)),
                    belowStrokeColor = Color(0xFF818CF8).copy(alpha = 0.38f),
                    riseNodeColor = Color(0xFF60A5FA),
                    setNodeColor = Color(0xFFA78BFA),
                    orbCoreColor = Color(0xFF6366F1),
                    orbHaloColor = Color(0xFF818CF8),
                    moonPhaseFraction = dailyMoonPhase,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(98.dp)
                        .padding(horizontal = 8.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.NightlightRound,
                            contentDescription = null,
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("月出 ${astronomy.moonrise ?: "--:--"}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("月落 ${astronomy.moonset ?: "--:--"}", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.NightlightRound,
                            contentDescription = null,
                            tint = Color(0xFF8B5CF6),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CelestialOrbitCanvas(
    progress: Float,
    isAboveHorizon: Boolean,
    isBeforeRise: Boolean,
    pulseScale: Float,
    horizonColor: Color,
    fillTopColor: Color,
    arcColors: List<Color>,
    belowStrokeColor: Color,
    riseNodeColor: Color,
    setNodeColor: Color,
    orbCoreColor: Color,
    orbHaloColor: Color,
    moonPhaseFraction: Float? = null,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.72f
        val riseX = w * 0.14f
        val setX = w * 0.86f
        val spanX = setX - riseX
        val peakAmp = h * 0.54f
        val belowAmp = h * 0.18f

        fun curveY(x: Float): Float {
            return when {
                x in riseX..setX -> {
                    val t = (x - riseX) / spanX
                    horizonY - peakAmp * sin(PI * t).toFloat()
                }
                x < riseX -> {
                    val t = (riseX - x) / riseX.coerceAtLeast(1f)
                    horizonY + belowAmp * sin(PI * 0.5 * t).toFloat()
                }
                else -> {
                    val t = (x - setX) / (w - setX).coerceAtLeast(1f)
                    horizonY + belowAmp * sin(PI * 0.5 * t).toFloat()
                }
            }
        }

        // 1. 柔和虚线地平线
        drawLine(
            color = horizonColor,
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )

        // 2. 地平线上方拱形区域渐变填充
        val steps = 48
        val fillPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(riseX, horizonY)
            for (i in 0..steps) {
                val x = riseX + spanX * (i.toFloat() / steps)
                lineTo(x, curveY(x))
            }
            lineTo(setX, horizonY)
            close()
        }
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillTopColor, Color.Transparent),
                startY = horizonY - peakAmp,
                endY = horizonY
            )
        )

        // 3. 左右地平线下沉虚线
        val leftBelowPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, curveY(0f))
            for (i in 1..12) {
                val x = riseX * (i / 12f)
                lineTo(x, curveY(x))
            }
        }
        val rightBelowPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(setX, curveY(setX))
            for (i in 1..12) {
                val x = setX + (w - setX) * (i / 12f)
                lineTo(x, curveY(x))
            }
        }
        val dashStroke = Stroke(
            width = 3.5f,
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
        drawPath(path = leftBelowPath, color = belowStrokeColor, style = dashStroke)
        drawPath(path = rightBelowPath, color = belowStrokeColor, style = dashStroke)

        // 4. 地平线上方全段底层渐变曲线
        val fullArcPath = androidx.compose.ui.graphics.Path().apply {
            moveTo(riseX, horizonY)
            for (i in 1..steps) {
                val x = riseX + spanX * (i.toFloat() / steps)
                lineTo(x, curveY(x))
            }
        }
        val arcGradient = Brush.horizontalGradient(
            colors = arcColors,
            startX = riseX,
            endX = setX
        )
        drawPath(
            path = fullArcPath,
            brush = arcGradient,
            alpha = if (isAboveHorizon) 0.30f else 0.42f,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
        )

        // 5. 已走过的高亮实线
        if (isAboveHorizon && progress > 0f) {
            val activeSteps = (steps * progress).toInt().coerceIn(1, steps)
            val activePath = androidx.compose.ui.graphics.Path().apply {
                moveTo(riseX, horizonY)
                for (i in 1..activeSteps) {
                    val x = riseX + spanX * (i.toFloat() / steps)
                    lineTo(x, curveY(x))
                }
            }
            drawPath(
                path = activePath,
                brush = arcGradient,
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
        }

        // 6. 升起 / 落下地平线节点圆点
        drawCircle(color = riseNodeColor.copy(alpha = 0.28f), radius = 9f, center = Offset(riseX, horizonY))
        drawCircle(color = riseNodeColor, radius = 4.5f, center = Offset(riseX, horizonY))
        drawCircle(color = setNodeColor.copy(alpha = 0.28f), radius = 9f, center = Offset(setX, horizonY))
        drawCircle(color = setNodeColor, radius = 4.5f, center = Offset(setX, horizonY))

        // 7. 当前位置多层呼吸光晕（月亮模式绘制真实月相盈亏形态）
        val orbX = when {
            isAboveHorizon -> riseX + spanX * progress
            isBeforeRise -> riseX * 0.45f
            else -> setX + (w - setX) * 0.55f
        }
        val orbY = curveY(orbX)
        drawCircle(
            color = orbHaloColor.copy(alpha = 0.16f),
            radius = 22f * pulseScale,
            center = Offset(orbX, orbY)
        )
        drawCircle(
            color = orbHaloColor.copy(alpha = 0.32f),
            radius = 13.5f * pulseScale,
            center = Offset(orbX, orbY)
        )
        if (moonPhaseFraction != null) {
            drawCleanMoonPhase(
                center = Offset(orbX, orbY),
                radius = 10.5f,
                phaseFraction = moonPhaseFraction,
                litColor = Color(0xFFFEF3C7),
                newMoonDiscColor = Color(0xFF64748B).copy(alpha = 0.45f)
            )
        } else {
            drawCircle(color = Color.White, radius = 8.5f, center = Offset(orbX, orbY))
            drawCircle(color = orbCoreColor, radius = 6.5f, center = Offset(orbX, orbY))
        }
    }
}

private data class MetricTileSpec(
    val icon: ImageVector,
    val iconTint: Color,
    val label: String,
    val value: String,
    val subtitle: String? = null
)

@Composable
private fun WeatherMetricsGrid(
    weather: WeatherBundle,
    unit: TemperatureUnit
) {
    val c = weather.current
    val tiles = buildList {
        // 第 1 行：相对湿度、当前降水（副行带降水类型与强度）、体感温度
        add(MetricTileSpec(Icons.Rounded.WaterDrop, Color(0xFF0284C7), "相对湿度", "${c.humidityPercent}%"))
        c.precipMm?.let { mm ->
            val intensity = c.precipIntensityMmH?.takeIf { it > 0.0 }
            val precipSub = when {
                c.precipType != null && intensity != null ->
                    "${c.precipType} · ${String.format(java.util.Locale.US, "%.1f", intensity)} mm/h"
                c.precipType != null -> c.precipType
                intensity != null -> "${String.format(java.util.Locale.US, "%.1f", intensity)} mm/h"
                else -> null
            }
            add(
                MetricTileSpec(
                    icon = Icons.Rounded.Umbrella,
                    iconTint = Color(0xFF0EA5E9),
                    label = "当前降水",
                    value = "${String.format(java.util.Locale.US, "%.1f", mm)} mm",
                    subtitle = precipSub
                )
            )
        }
        add(MetricTileSpec(Icons.Rounded.Thermostat, Color(0xFFEA580C), "体感温度", formatTemperature(c.feelsLikeC, unit, withUnit = true)))

        // 第 2 行：风向风力（副行带阵风）、紫外线（主值带强度、副行带今日最高）、能见度
        val windVal = if (c.windScale.isNotBlank()) "${c.windScale}级" else "${c.windSpeedKmh.toInt()}km/h"
        val gustSub = c.windGustKmh?.takeIf { it > 0.0 }?.let { "阵风 ${kotlin.math.round(it).toInt()} km/h" }
        add(
            MetricTileSpec(
                icon = Icons.Rounded.Air,
                iconTint = Color(0xFF0D9488),
                label = c.windDir.ifBlank { "风力" },
                value = windVal,
                subtitle = gustSub
            )
        )
        val uvInt = c.uvIndex?.toInt()
        val uvValueText = if (uvInt != null) {
            val uvLevel = when {
                uvInt <= 1 -> "极弱"
                uvInt == 2 -> "弱"
                uvInt <= 5 -> "中等"
                uvInt <= 7 -> "强"
                uvInt <= 10 -> "很强"
                else -> "极强"
            }
            "${uvInt}级 · $uvLevel"
        } else {
            "--"
        }
        val uvMaxSub = weather.daily.firstOrNull()?.uvIndexMax?.let { "今日最高 ${it.toInt()}级" }
        add(
            MetricTileSpec(
                icon = Icons.Rounded.WbSunny,
                iconTint = Color(0xFFF59E0B),
                label = "紫外线",
                value = uvValueText,
                subtitle = uvMaxSub
            )
        )
        c.visibilityKm?.let {
            add(MetricTileSpec(Icons.Rounded.Visibility, Color(0xFF2563EB), "能见度", "${it.toInt()} km"))
        }

        // 第 3 行：云量、大气压强、露点温度
        c.cloudPercent?.let {
            add(MetricTileSpec(Icons.Rounded.Cloud, Color(0xFF64748B), "云量", "$it%"))
        }
        c.pressureHpa?.let {
            add(MetricTileSpec(Icons.Rounded.Compress, Color(0xFF7C3AED), "气压", "${it.toInt()}hPa"))
        }
        c.dewPointC?.let {
            add(MetricTileSpec(Icons.Rounded.WaterDrop, Color(0xFF06B6D4), "露点", formatTemperature(it, unit, withUnit = true)))
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("气象详情", style = MaterialTheme.typography.titleMedium)
            tiles.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(androidx.compose.foundation.layout.IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { spec ->
                        MetricTile(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .heightIn(min = 84.dp),
                            icon = spec.icon,
                            iconTint = spec.iconTint,
                            label = spec.label,
                            value = spec.value,
                            subtitle = spec.subtitle
                        )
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
private fun MetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    subtitle: String? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LifeIndicesGridCard(indices: List<LifeIndex>) {
    var selectedIndex by remember { mutableStateOf<LifeIndex?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("生活指数", style = MaterialTheme.typography.titleMedium)
            indices.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { item ->
                        val (icon, tint) = lifeIndexVisual(item.type)
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedIndex = item },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(tint.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = item.name.removeSuffix("指数"),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = item.category,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = tint,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (item.description.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    selectedIndex?.let { item ->
        val (icon, tint) = lifeIndexVisual(item.type)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedIndex = null },
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                }
            },
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = item.name, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = tint.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = item.category,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = tint,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Text(
                    text = item.description.ifBlank { "当前暂无更多详细建议。" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            confirmButton = {
                TextButton(onClick = { selectedIndex = null }) {
                    Text("取消")
                }
            }
        )
    }
}


private val DAILY_MONTH_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM/dd")

private fun formatDailyDateLabel(dateIso: String, index: Int): String {
    if (index == 0) return "今天"
    if (index == 1) return "明天"
    return runCatching {
        val date = LocalDate.parse(dateIso)
        date.format(DAILY_MONTH_DAY_FORMATTER)
    }.getOrElse { dateIso.takeLast(5) }
}

private data class SunOrbitState(
    val dayProgress: Float,
    val isDaytime: Boolean,
    val isBeforeSunrise: Boolean
)

private fun computeSunOrbitState(sunrise: String?, sunset: String?): SunOrbitState {
    val rise = parseHm(sunrise) ?: return SunOrbitState(0.5f, isDaytime = true, isBeforeSunrise = false)
    val set = parseHm(sunset) ?: return SunOrbitState(0.5f, isDaytime = true, isBeforeSunrise = false)
    val now = LocalTime.now().toSecondOfDay()
    val riseSec = rise.toSecondOfDay()
    val setSec = set.toSecondOfDay()
    if (setSec <= riseSec) return SunOrbitState(0.5f, isDaytime = true, isBeforeSunrise = false)
    return when {
        now < riseSec -> SunOrbitState(0f, isDaytime = false, isBeforeSunrise = true)
        now > setSec -> SunOrbitState(1f, isDaytime = false, isBeforeSunrise = false)
        else -> SunOrbitState(
            dayProgress = ((now - riseSec).toFloat() / (setSec - riseSec).toFloat()).coerceIn(0f, 1f),
            isDaytime = true,
            isBeforeSunrise = false
        )
    }
}

private fun computeMoonOrbitState(moonrise: String?, moonset: String?): SunOrbitState {
    val rise = parseHm(moonrise) ?: return SunOrbitState(0.5f, isDaytime = true, isBeforeSunrise = false)
    val set = parseHm(moonset) ?: return SunOrbitState(0.5f, isDaytime = true, isBeforeSunrise = false)
    val now = LocalTime.now().toSecondOfDay()
    val riseSec = rise.toSecondOfDay()
    val setSec = set.toSecondOfDay()
    val daySeconds = 86_400

    return if (setSec > riseSec) {
        // 同日升落（例如 09:30 升、22:15 落）
        when {
            now < riseSec -> SunOrbitState(0f, isDaytime = false, isBeforeSunrise = true)
            now > setSec -> SunOrbitState(1f, isDaytime = false, isBeforeSunrise = false)
            else -> SunOrbitState(
                dayProgress = ((now - riseSec).toFloat() / (setSec - riseSec).toFloat()).coerceIn(0f, 1f),
                isDaytime = true,
                isBeforeSunrise = false
            )
        }
    } else {
        // 跨午夜升落（例如 19:20 升、次日 07:10 落）
        val visibleSpan = ((daySeconds - riseSec) + setSec).coerceAtLeast(1)
        when {
            now >= riseSec -> SunOrbitState(
                dayProgress = ((now - riseSec).toFloat() / visibleSpan.toFloat()).coerceIn(0f, 1f),
                isDaytime = true,
                isBeforeSunrise = false
            )
            now <= setSec -> SunOrbitState(
                dayProgress = (((daySeconds - riseSec) + now).toFloat() / visibleSpan.toFloat()).coerceIn(0f, 1f),
                isDaytime = true,
                isBeforeSunrise = false
            )
            else -> {
                val distToRise = riseSec - now
                val distFromSet = now - setSec
                SunOrbitState(
                    dayProgress = if (distToRise <= distFromSet) 0f else 1f,
                    isDaytime = false,
                    isBeforeSunrise = distToRise <= distFromSet
                )
            }
        }
    }
}

private fun formatDaylightDuration(sunrise: String?, sunset: String?): String? {
    val rise = parseHm(sunrise) ?: return null
    val set = parseHm(sunset) ?: return null
    val totalMin = (set.toSecondOfDay() - rise.toSecondOfDay()) / 60
    if (totalMin <= 0) return null
    val h = totalMin / 60
    val m = totalMin % 60
    return "${h}h${m}m"
}

private fun parseHm(hm: String?): LocalTime? {
    if (hm.isNullOrBlank()) return null
    val parts = hm.split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return runCatching { LocalTime.of(h, m) }.getOrNull()
}

@Composable
private fun WeatherLoadingAnimation(
    message: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "weatherLoading")
    val sunBob by infiniteTransition.animateFloat(
        initialValue = -4.5f,
        targetValue = 3.5f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1500,
                easing = androidx.compose.animation.core.FastOutSlowInEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "sunBob"
    )
    val cloudDrift by infiniteTransition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 2000,
                easing = androidx.compose.animation.core.FastOutSlowInEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "cloudDrift"
    )
    val rayAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 14000,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "rayAngle"
    )
    val blinkPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 3400,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "blinkPhase"
    )

    val glass = com.chronoday.app.ui.theme.LocalGlassTheme.current
    val isDark = glass.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer

    // 莫兰迪柔彩配色（浅/深色主题自适应）
    val sunTopColor = if (isDark) Color(0xFFF6D28B) else Color(0xFFFEE4A8)
    val sunBottomColor = if (isDark) Color(0xFFE5A258) else Color(0xFFF4B66A)
    val sunStrokeColor = if (isDark) Color(0xFFF6C97E).copy(alpha = 0.85f) else Color(0xFFD9954E).copy(alpha = 0.78f)
    val sunRayColor = if (isDark) Color(0xFFF5C97B).copy(alpha = 0.82f) else Color(0xFFE6A357).copy(alpha = 0.85f)
    val sunGlowColor = if (isDark) Color(0xFFF6C270).copy(alpha = 0.28f) else Color(0xFFF6C270).copy(alpha = 0.36f)
    val eyeColor = Color(0xFF7A5334)
    val blushColor = Color(0xFFF29688).copy(alpha = if (isDark) 0.45f else 0.52f)

    val cloudTopColor = if (isDark) Color(0xFF3E4A5B) else Color(0xFFFCFDFF)
    val cloudBottomColor = if (isDark) {
        Color(0xFF2B3544)
    } else {
        androidx.compose.ui.graphics.lerp(Color(0xFFF2F6FA), primaryContainer, 0.45f)
    }
    val cloudStrokeColor = primaryColor.copy(alpha = if (isDark) 0.58f else 0.42f)
    val shadowColor = primaryColor.copy(alpha = if (isDark) 0.16f else 0.11f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.84f)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier.size(width = 140.dp, height = 108.dp)
            ) {
                val w = size.width
                val h = size.height
                val strokePx = 2.0.dp.toPx()
                val bobPx = sunBob.dp.toPx()
                val driftPx = cloudDrift.dp.toPx()

                // 1. 太阳柔和光晕 + 缓转光线 + 暖杏渐变太阳本体
                val sunRadius = h * 0.215f
                val sunCenter = Offset(w * 0.61f, h * 0.41f + bobPx)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(sunGlowColor, Color.Transparent),
                        center = sunCenter,
                        radius = sunRadius * 2.1f
                    ),
                    radius = sunRadius * 2.1f,
                    center = sunCenter
                )

                val rayInner = sunRadius + 5.dp.toPx()
                val rayOuter = sunRadius + 10.5.dp.toPx()
                for (i in 0 until 8) {
                    val deg = i * 45.0 + rayAngle
                    val rad = deg * PI / 180.0
                    val start = Offset(
                        x = sunCenter.x + (rayInner * cos(rad)).toFloat(),
                        y = sunCenter.y + (rayInner * sin(rad)).toFloat()
                    )
                    val end = Offset(
                        x = sunCenter.x + (rayOuter * cos(rad)).toFloat(),
                        y = sunCenter.y + (rayOuter * sin(rad)).toFloat()
                    )
                    drawLine(
                        color = sunRayColor,
                        start = start,
                        end = end,
                        strokeWidth = strokePx * 0.95f,
                        cap = StrokeCap.Round
                    )
                }

                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(sunTopColor, sunBottomColor),
                        start = Offset(sunCenter.x - sunRadius, sunCenter.y - sunRadius),
                        end = Offset(sunCenter.x + sunRadius, sunCenter.y + sunRadius)
                    ),
                    radius = sunRadius,
                    center = sunCenter
                )
                drawCircle(
                    color = sunStrokeColor,
                    radius = sunRadius,
                    center = sunCenter,
                    style = Stroke(width = strokePx * 0.9f)
                )

                // 探头小眼睛 + 淡淡腮红
                val eyeY = sunCenter.y - sunRadius * 0.08f
                val leftEyeX = sunCenter.x - sunRadius * 0.28f
                val rightEyeX = sunCenter.x + sunRadius * 0.24f
                val isBlinking = blinkPhase in 0.92f..0.97f
                if (isBlinking) {
                    val halfW = 2.6.dp.toPx()
                    drawLine(
                        color = eyeColor,
                        start = Offset(leftEyeX - halfW, eyeY),
                        end = Offset(leftEyeX + halfW, eyeY),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = eyeColor,
                        start = Offset(rightEyeX - halfW, eyeY),
                        end = Offset(rightEyeX + halfW, eyeY),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    val eyeR = 2.0.dp.toPx()
                    drawCircle(color = eyeColor, radius = eyeR, center = Offset(leftEyeX, eyeY))
                    drawCircle(color = eyeColor, radius = eyeR, center = Offset(rightEyeX, eyeY))
                }
                val cheekY = eyeY + 4.dp.toPx()
                drawCircle(color = blushColor, radius = 2.4.dp.toPx(), center = Offset(leftEyeX - 3.dp.toPx(), cheekY))
                drawCircle(color = blushColor, radius = 2.4.dp.toPx(), center = Offset(rightEyeX + 3.dp.toPx(), cheekY))

                // 2. 云朵下方淡淡的悬浮投影
                val cx = driftPx
                drawOval(
                    color = shadowColor,
                    topLeft = Offset(w * 0.20f + cx * 0.6f, h * 0.87f),
                    size = androidx.compose.ui.geometry.Size(w * 0.52f, h * 0.085f)
                )

                // 3. 莫兰迪主题色微染的蓬松磨砂云朵（前景）
                val cloudPath = androidx.compose.ui.graphics.Path().apply {
                    val bottomY = h * 0.80f
                    val leftX = w * 0.26f + cx
                    val rightX = w * 0.63f + cx
                    moveTo(leftX, bottomY)
                    lineTo(rightX, bottomY)
                    cubicTo(
                        w * 0.79f + cx, bottomY,
                        w * 0.80f + cx, h * 0.52f,
                        w * 0.64f + cx, h * 0.49f
                    )
                    cubicTo(
                        w * 0.58f + cx, h * 0.30f,
                        w * 0.26f + cx, h * 0.31f,
                        w * 0.21f + cx, h * 0.51f
                    )
                    cubicTo(
                        w * 0.11f + cx, h * 0.56f,
                        w * 0.12f + cx, bottomY,
                        leftX, bottomY
                    )
                    close()
                }
                drawPath(
                    path = cloudPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(cloudTopColor, cloudBottomColor),
                        startY = h * 0.32f,
                        endY = h * 0.82f
                    )
                )
                drawPath(
                    path = cloudPath,
                    color = cloudStrokeColor,
                    style = Stroke(
                        width = strokePx,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round
                    )
                )
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor
            )
        }
    }
}

