package com.chronoday.app.ui.weather

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.model.HourlyWeather
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.components.isHourlySlotDaytime
import com.chronoday.app.ui.components.toIcon
import com.chronoday.app.ui.components.toIconTint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

private data class DayAnchor(
    val label: String,
    val startIndex: Int
)

@Composable
fun HourlyForecastDetailScreen(
    viewModel: WeatherViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val originalOrientation = remember(activity) {
        activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var contentVisible by remember { mutableStateOf(isLandscape) }
    var isExiting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(activity) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = originalOrientation
        }
    }

    // 进入时等横屏方向就绪后再柔和淡入，避免竖屏布局在旋转中途生硬变形
    LaunchedEffect(isLandscape) {
        if (isLandscape && !isExiting) {
            contentVisible = true
        }
    }
    LaunchedEffect(Unit) {
        delay(240L)
        if (!isExiting) {
            contentVisible = true
        }
    }

    // 退出时先柔和淡出并提前恢复竖屏，再弹出路由，避免主页在横屏下闪现被压扁
    val handleSmoothExit: () -> Unit = {
        if (!isExiting) {
            isExiting = true
            contentVisible = false
            scope.launch {
                activity?.requestedOrientation = originalOrientation
                delay(140L)
                onBack()
            }
        }
    }

    BackHandler(enabled = !isExiting) {
        handleSmoothExit()
    }

    val contentAlpha by animateFloatAsState(
        targetValue = if (contentVisible && !isExiting) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isExiting) 120 else 200,
            easing = FastOutSlowInEasing
        ),
        label = "hourlyContentAlpha"
    )

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val weather = state.weather
    val hourly = weather?.hourly.orEmpty()
    val unit = state.temperatureUnit
    val sunrise = weather?.astronomy?.sunrise
    val sunset = weather?.astronomy?.sunset

    val today = remember { LocalDate.now() }
    val todayIso = remember(today) { today.toString() }
    val tomorrowIso = remember(today) { today.plusDays(1).toString() }
    val dayAfterIso = remember(today) { today.plusDays(2).toString() }

    // 72h 连续长轴 + 今天 / 明天 / 后天 纯定位锚点
    val anchors = remember(hourly, todayIso, tomorrowIso, dayAfterIso) {
        buildList {
            if (hourly.isNotEmpty()) {
                add(DayAnchor("今天", 0))
            }
            val tomorrowIdx = hourly.indexOfFirst { it.timeIso.take(10) == tomorrowIso }
            if (tomorrowIdx > 0) {
                add(DayAnchor("明天", tomorrowIdx))
            }
            val dayAfterIdx = hourly.indexOfFirst { it.timeIso.take(10) == dayAfterIso }
            if (dayAfterIdx > 0) {
                add(DayAnchor("后天", dayAfterIdx))
            }
        }
    }

    val itemWidth = 76.dp
    val itemSpacing = 10.dp
    val density = LocalDensity.current
    val itemStepPx = remember(density) { with(density) { (itemWidth + itemSpacing).toPx() } }

    val horizontalScrollState = rememberScrollState()

    // 随横向滚动自动高亮当前所在的日期锚点
    val activeAnchorIndex by remember(anchors, itemStepPx) {
        derivedStateOf {
            if (anchors.isEmpty()) return@derivedStateOf 0
            val currentHourIdx = ((horizontalScrollState.value + itemStepPx * 0.45f) / itemStepPx)
                .toInt()
                .coerceAtLeast(0)
            var matched = 0
            for (i in anchors.indices) {
                if (currentHourIdx >= anchors[i].startIndex) {
                    matched = i
                }
            }
            matched
        }
    }

    var selectedDetailIndex by remember { mutableStateOf<Int?>(null) }

    val minT = hourly.minOfOrNull { it.tempC } ?: 0.0
    val maxT = hourly.maxOfOrNull { it.tempC } ?: 0.0

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .graphicsLayer { alpha = contentAlpha }
                .verticalScroll(rememberScrollState())
        ) {
            // 顶部紧凑横屏导航栏 + 今天/明天/后天 联动定位锚点
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = handleSmoothExit) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                    Column {
                        Text(
                            text = if (hourly.size > 24) "${hourly.size} 小时逐小时预报" else "逐小时预报",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (hourly.isNotEmpty()) {
                            Text(
                                text = "气温范围 ${formatTemperature(minT, unit)} ~ ${formatTemperature(maxT, unit)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(end = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    anchors.forEachIndexed { idx, anchor ->
                        val selected = idx == activeAnchorIndex
                        Surface(
                            onClick = {
                                val targetPx = (anchor.startIndex * itemStepPx).roundToInt()
                                scope.launch {
                                    horizontalScrollState.animateScrollTo(targetPx)
                                }
                            },
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            shape = RoundedCornerShape(50),
                            border = if (selected) null else BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                        ) {
                            Text(
                                text = anchor.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            if (hourly.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无逐小时预报数据",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val totalRowWidth = itemWidth * hourly.size +
                    itemSpacing * (hourly.size - 1).coerceAtLeast(0)

                Spacer(Modifier.height(4.dp))

                // 温度曲线（带圆点上方温度小字）+ 逐小时卡片整体联动横向滚动
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontalScrollState)
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                ) {
                    if (hourly.size >= 2) {
                        val temps = remember(hourly) { hourly.map { it.tempC } }
                        val tempLabels = remember(hourly, unit) { hourly.map { formatTemperature(it.tempC, unit) } }
                        val dayDividerIndices = remember(anchors) { anchors.drop(1).map { it.startIndex } }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.width(totalRowWidth)
                        ) {
                            SyncedHourlyTempCurveCanvas(
                                temps = temps,
                                tempLabels = tempLabels,
                                dayDividerIndices = dayDividerIndices,
                                itemWidth = itemWidth,
                                itemSpacing = itemSpacing,
                                modifier = Modifier
                                    .width(totalRowWidth)
                                    .height(104.dp)
                                    .padding(vertical = 8.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                    ) {
                        hourly.forEachIndexed { idx, item ->
                            val itemDate = item.timeIso.take(10)
                            val dayTag = if (
                                itemDate.length == 10 &&
                                itemDate != todayIso &&
                                item.displayHour == "00:00"
                            ) {
                                itemDate.substring(5).replace('-', '/')
                            } else null

                            val isDay = isHourlySlotDaytime(
                                displayHour = item.displayHour,
                                sunrise = sunrise,
                                sunset = sunset
                            )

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

                            Surface(
                                onClick = { selectedDetailIndex = idx },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(itemWidth)
                                        .padding(vertical = 12.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = dayTag ?: item.displayHour,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (dayTag != null) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        fontWeight = if (dayTag != null) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Icon(
                                        imageVector = item.condition.toIcon(isDay),
                                        contentDescription = item.conditionText,
                                        tint = item.condition.toIconTint(isDay),
                                        modifier = Modifier.size(24.dp)
                                    )
                                    if (item.conditionText.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = item.conditionText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = formatTemperature(item.tempC, unit),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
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
                                    extraMetric?.let { metric ->
                                        Text(
                                            text = metric,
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
        }
    }

    selectedDetailIndex?.let { activeIdx ->
        if (activeIdx in hourly.indices) {
            HourlyWeatherDetailDialog(
                hourly = hourly,
                initialIndex = activeIdx,
                unit = unit,
                sunrise = sunrise,
                sunset = sunset,
                onDismiss = { selectedDetailIndex = null }
            )
        }
    }
}

@Composable
internal fun HourlyWeatherDetailDialog(
    hourly: List<HourlyWeather>,
    initialIndex: Int,
    unit: TemperatureUnit,
    sunrise: String? = null,
    sunset: String? = null,
    onDismiss: () -> Unit
) {
    var index by remember(initialIndex, hourly) {
        mutableStateOf(initialIndex.coerceIn(0, (hourly.size - 1).coerceAtLeast(0)))
    }
    val item = hourly.getOrNull(index) ?: return
    val isDay = isHourlySlotDaytime(item.displayHour, sunrise, sunset)
    val todayIso = remember { LocalDate.now().toString() }
    val tomorrowIso = remember { LocalDate.now().plusDays(1).toString() }
    val dayAfterIso = remember { LocalDate.now().plusDays(2).toString() }

    val datePrefix = when (val d = item.timeIso.take(10)) {
        todayIso -> "今天"
        tomorrowIso -> "明天"
        dayAfterIso -> "后天"
        else -> if (d.length == 10) d.substring(5).replace('-', '/') else ""
    }
    val windDisplay = buildString {
        if (item.windDir.isNotBlank()) append(item.windDir)
        if (item.windScale.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append("${item.windScale}级")
        }
    }.ifBlank { "--" }
    val precipDisplay = buildString {
        append("${String.format(java.util.Locale.US, "%.1f", item.precipMm ?: 0.0)} mm")
        if (!item.precipType.isNullOrBlank()) {
            append(" · ${item.precipType}")
        }
    }
    val condText = item.conditionText.ifBlank { if (isDay) "晴朗" else "晴夜" }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$datePrefix ${item.displayHour}".trim(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { if (index > 0) index-- },
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一小时")
                            }
                            IconButton(
                                onClick = { if (index < hourly.lastIndex) index++ },
                                enabled = index < hourly.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "下一小时")
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "关闭")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 左栏：图标 + 温度 + 体感胶囊 + 天气
                        Row(
                            modifier = Modifier.weight(0.95f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.condition.toIcon(isDay),
                                        contentDescription = item.conditionText,
                                        tint = item.condition.toIconTint(isDay),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = formatTemperature(item.tempC, unit),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    item.feelsLikeC?.let { feels ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            shape = RoundedCornerShape(50)
                                        ) {
                                            Text(
                                                text = "体感 ${formatTemperature(feels, unit)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = condText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 右栏：2×2 核心指标格
                        Column(
                            modifier = Modifier.weight(1.25f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HourlyMetricBox(
                                    icon = Icons.Rounded.Umbrella,
                                    label = "降水概率",
                                    value = "${item.precipProbability ?: 0}%",
                                    modifier = Modifier.weight(1f)
                                )
                                HourlyMetricBox(
                                    icon = Icons.Rounded.Grain,
                                    label = "降水量",
                                    value = precipDisplay,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HourlyMetricBox(
                                    icon = Icons.Rounded.WaterDrop,
                                    label = "相对湿度",
                                    value = item.humidityPercent?.let { "$it%" } ?: "--",
                                    modifier = Modifier.weight(1f)
                                )
                                HourlyMetricBox(
                                    icon = Icons.Rounded.Air,
                                    label = "风向风力",
                                    value = windDisplay,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$datePrefix ${item.displayHour}".trim(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (index > 0) index-- },
                        enabled = index > 0,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一小时")
                    }
                    IconButton(
                        onClick = { if (index < hourly.lastIndex) index++ },
                        enabled = index < hourly.lastIndex,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下一小时")
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Box(
                            modifier = Modifier.padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.condition.toIcon(isDay),
                                contentDescription = item.conditionText,
                                tint = item.condition.toIconTint(isDay),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatTemperature(item.tempC, unit),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            item.feelsLikeC?.let { feels ->
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = "体感 ${formatTemperature(feels, unit)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = condText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HourlyMetricBox(
                        icon = Icons.Rounded.Umbrella,
                        label = "降水概率",
                        value = "${item.precipProbability ?: 0}%",
                        modifier = Modifier.weight(1f)
                    )
                    HourlyMetricBox(
                        icon = Icons.Rounded.Grain,
                        label = "降水量",
                        value = precipDisplay,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HourlyMetricBox(
                        icon = Icons.Rounded.WaterDrop,
                        label = "相对湿度",
                        value = item.humidityPercent?.let { "$it%" } ?: "--",
                        modifier = Modifier.weight(1f)
                    )
                    HourlyMetricBox(
                        icon = Icons.Rounded.Air,
                        label = "风向风力",
                        value = windDisplay,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    )
}

@Composable
private fun HourlyMetricBox(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SyncedHourlyTempCurveCanvas(
    temps: List<Double>,
    tempLabels: List<String>,
    dayDividerIndices: List<Int>,
    itemWidth: Dp,
    itemSpacing: Dp,
    modifier: Modifier = Modifier
) {
    if (temps.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val fillStart = lineColor.copy(alpha = 0.24f)
    val dotCenter = MaterialTheme.colorScheme.surface
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
    val labelColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val density = LocalDensity.current
    val textPaint = remember(labelColor, density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 10.5.dp.toPx() }
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val minT = temps.min()
            val maxT = temps.max()
            val span = (maxT - minT).coerceAtLeast(1.0)
            val topPad = 22.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val itemWidthPx = itemWidth.toPx()
            val spacingPx = itemSpacing.toPx()
            val labelOffsetY = 7.dp.toPx()
            val strokeWidthPx = 2.6.dp.toPx()
            val outerDotR = 3.8.dp.toPx()
            val innerDotR = 1.8.dp.toPx()
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            val dividerStrokeWidth = 1.dp.toPx()

            val points = temps.mapIndexed { idx, temp ->
                val x = idx * (itemWidthPx + spacingPx) + itemWidthPx * 0.5f
                val ratio = ((temp - minT) / span).toFloat()
                val y = topPad + usableH * (1f - ratio)
                Offset(x, y)
            }

            val dividerXs = dayDividerIndices.mapNotNull { idx ->
                if (idx in 1 until temps.size) {
                    idx * (itemWidthPx + spacingPx) - spacingPx * 0.5f
                } else null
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
                colors = listOf(fillStart, Color.Transparent),
                startY = topPad,
                endY = size.height
            )
            val strokeStyle = Stroke(width = strokeWidthPx, cap = StrokeCap.Round)

            onDrawBehind {
                // 跨天虚线分隔线（00:00 边界）
                dividerXs.forEach { dx ->
                    drawLine(
                        color = dividerColor,
                        start = Offset(dx, 2.dp.toPx()),
                        end = Offset(dx, size.height),
                        strokeWidth = dividerStrokeWidth,
                        pathEffect = dashEffect
                    )
                }
                drawPath(path = fillPath, brush = fillBrush)
                drawPath(path = curvePath, color = lineColor, style = strokeStyle)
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
