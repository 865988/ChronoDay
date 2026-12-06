package com.chronoday.app.ui.weather

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.data.repository.CityRepository
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.DailyWeather
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.LifeIndex
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherAlert
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.components.formatUpdateTime
import com.chronoday.app.ui.components.toGradientBrush
import com.chronoday.app.ui.components.toIcon
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCitySheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // 即使未授予硬件定位权限，也通过 IP 兜底定位所在城市
        viewModel.locateCurrentCity()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("天气", style = MaterialTheme.typography.titleLarge) },
                actions = {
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
                        Icon(Icons.Rounded.MyLocation, contentDescription = "定位当前城市")
                    }
                    IconButton(onClick = { showCitySheet = true }) {
                        Icon(Icons.Rounded.LocationCity, contentDescription = "城市管理")
                    }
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 城市切换 Chips
            if (state.cities.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.cities, key = { it.id }) { city ->
                            FilterChip(
                                selected = city.id == state.selectedCity?.id,
                                onClick = { viewModel.selectCity(city) },
                                label = {
                                    Text(if (city.isCurrentLocation) "定位·${city.name}" else city.name)
                                }
                            )
                        }
                    }
                }
            }

            if (state.isLocating) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("正在获取当前定位...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            if (state.errorMessage != null && state.weather == null) {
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

            val weather = state.weather
            if (weather == null && state.isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (weather != null) {
                // 1. 动态渐变天气主卡片
                item {
                    WeatherHeroCard(
                        weather = weather,
                        unit = state.temperatureUnit,
                        isLoading = state.isLoading,
                        onRefresh = viewModel::refresh
                    )
                }

                // 2. 天气预警横幅（和风天气模式）
                if (weather.alerts.isNotEmpty()) {
                    items(weather.alerts) { alert ->
                        WeatherAlertCard(alert)
                    }
                }

                // 3. 未来 24 小时逐小时预报
                if (weather.hourly.isNotEmpty()) {
                    item {
                        HourlyForecastCard(
                            hourly = weather.hourly,
                            unit = state.temperatureUnit
                        )
                    }
                }

                // 4. 未来 7 天预报
                if (weather.daily.isNotEmpty()) {
                    item {
                        DailyForecastCard(
                            daily = weather.daily,
                            unit = state.temperatureUnit
                        )
                    }
                }

                // 5. 空气质量与详细指标宫格
                item {
                    WeatherMetricsGrid(weather = weather, unit = state.temperatureUnit)
                }

                // 6. 生活指数（和风天气模式）或引导配置提示
                if (weather.lifeIndices.isNotEmpty()) {
                    item {
                        LifeIndicesCard(indices = weather.lifeIndices)
                    }
                } else if (!state.isQWeatherConfigured) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSettings),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("当前使用 Open-Meteo 免费数据源", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "前往设置页配置和风天气 API Key，可解锁生活指数与天气预警。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Rounded.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCitySheet) {
        CityManagementBottomSheet(
            cities = state.cities,
            searchQuery = state.searchQuery,
            searchResults = state.searchResults,
            isSearching = state.isSearching,
            onSearchChange = viewModel::onSearchQueryChange,
            onAddCity = { city ->
                viewModel.addCity(city, setAsDefault = false)
                showCitySheet = false
            },
            onSelectCity = { city ->
                viewModel.selectCity(city)
                showCitySheet = false
            },
            onSetDefault = viewModel::setDefaultCity,
            onDeleteCity = viewModel::deleteCity,
            onDismiss = { showCitySheet = false }
        )
    }
}

@Composable
private fun WeatherHeroCard(
    weather: WeatherBundle,
    unit: TemperatureUnit,
    isLoading: Boolean,
    onRefresh: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(weather.current.condition.toGradientBrush(weather.current.isDay))
            .padding(22.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = weather.cityName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = weather.providerName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = Color.White)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = formatTemperature(weather.current.tempC, unit),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                    Text(
                        text = "${weather.current.conditionText} · 体感 ${formatTemperature(weather.current.feelsLikeC, unit)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
                Icon(
                    imageVector = weather.current.condition.toIcon(weather.current.isDay),
                    contentDescription = weather.current.conditionText,
                    tint = Color.White,
                    modifier = Modifier.size(68.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            val cacheText = if (weather.isFromCache) "（离线缓存）" else ""
            Text(
                text = "更新于 ${formatUpdateTime(weather.updatedAtEpochMs)}$cacheText",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun WeatherAlertCard(alert: WeatherAlert) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7))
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
            Column {
                Text(
                    text = alert.title.ifBlank { "${alert.typeName}预警" },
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
}

@Composable
private fun HourlyForecastCard(
    hourly: List<HourlyWeather>,
    unit: TemperatureUnit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("24 小时预报", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(hourly) { item ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(54.dp)
                    ) {
                        Text(
                            text = item.displayHour,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Icon(
                            imageVector = item.condition.toIcon(true),
                            contentDescription = item.conditionText,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = formatTemperature(item.tempC, unit),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        item.precipProbability?.takeIf { it > 0 }?.let { pop ->
                            Text(
                                text = "$pop%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyForecastCard(
    daily: List<DailyWeather>,
    unit: TemperatureUnit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("未来 7 天预报", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            daily.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDailyDateLabel(item.dateIso, index),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.width(74.dp)
                    )
                    Icon(
                        imageVector = item.condition.toIcon(true),
                        contentDescription = item.conditionText,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = item.conditionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatTemperature(item.tempMinC, unit)} / ${formatTemperature(item.tempMaxC, unit)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (index < daily.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun WeatherMetricsGrid(
    weather: WeatherBundle,
    unit: TemperatureUnit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.WaterDrop,
                label = "相对湿度",
                value = "${weather.current.humidityPercent}%"
            )
            MetricTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Air,
                label = if (weather.current.windDir.isNotBlank()) weather.current.windDir else "风速",
                value = "${weather.current.windSpeedKmh.toInt()} km/h"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.Thermostat,
                label = "体感温度",
                value = formatTemperature(weather.current.feelsLikeC, unit, withUnit = true)
            )
            val aqiText = weather.airQuality?.let { "${it.aqi} · ${it.category}" }
                ?: weather.current.uvIndex?.let { "UV ${it.toInt()}" }
                ?: "--"
            val aqiLabel = if (weather.airQuality != null) "空气质量 AQI" else "紫外线指数"
            MetricTile(
                modifier = Modifier.weight(1f),
                icon = Icons.Rounded.WbSunny,
                label = aqiLabel,
                value = aqiText
            )
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    value: String
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun LifeIndicesCard(indices: List<LifeIndex>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("生活指数", style = MaterialTheme.typography.titleMedium)
            indices.forEach { item ->
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            item.category,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (item.description.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityManagementBottomSheet(
    cities: List<City>,
    searchQuery: String,
    searchResults: List<City>,
    isSearching: Boolean,
    onSearchChange: (String) -> Unit,
    onAddCity: (City) -> Unit,
    onSelectCity: (City) -> Unit,
    onSetDefault: (Long) -> Unit,
    onDeleteCity: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("城市管理", style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索城市名称（如：杭州、成都、Tokyo）") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            if (isSearching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("搜索中...", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (searchResults.isNotEmpty()) {
                Text("搜索结果", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(modifier = Modifier.height(160.dp)) {
                    items(searchResults) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddCity(candidate) }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(candidate.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${candidate.adminArea} ${candidate.country}".trim(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Rounded.Add, contentDescription = "添加", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            } else if (searchQuery.isBlank()) {
                Text("热门城市快捷添加", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CityRepository.POPULAR_CITIES) { popular ->
                        FilterChip(
                            selected = false,
                            onClick = { onAddCity(popular) },
                            label = { Text("+ ${popular.name}") }
                        )
                    }
                }
            }

            HorizontalDivider()
            Text("已添加的城市", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            cities.forEach { city ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectCity(city) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (city.isCurrentLocation) "${city.name}（当前定位）" else city.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (city.isDefault) FontWeight.Bold else FontWeight.Normal
                        )
                        if (city.adminArea.isNotBlank()) {
                            Text(
                                text = city.adminArea,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { onSetDefault(city.id) }) {
                        Icon(
                            imageVector = if (city.isDefault) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "设为默认城市",
                            tint = if (city.isDefault) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (cities.size > 1) {
                        IconButton(onClick = { onDeleteCity(city.id) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "删除城市",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDailyDateLabel(dateIso: String, index: Int): String {
    if (index == 0) return "今天"
    if (index == 1) return "明天"
    return runCatching {
        val date = LocalDate.parse(dateIso)
        date.format(DateTimeFormatter.ofPattern("MM/dd"))
    }.getOrElse { dateIso.takeLast(5) }
}
