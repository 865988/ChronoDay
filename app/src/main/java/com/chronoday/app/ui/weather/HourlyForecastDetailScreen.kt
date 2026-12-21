package com.chronoday.app.ui.weather

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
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
import java.time.LocalDate

private enum class HourlyDayRange(val label: String) {
    TODAY("今天"),
    TOMORROW("明天"),
    DAY_AFTER("后天"),
    THREE_DAYS("三天")
}

@Composable
fun HourlyForecastDetailScreen(
    viewModel: WeatherViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val activity = context.findActivity()
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = originalOrientation
        }
    }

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

    val todayItems = remember(hourly, todayIso) {
        val exact = hourly.filter { it.timeIso.take(10) == todayIso }
        if (exact.size >= 2) exact else hourly.take(24)
    }
    val tomorrowItems = remember(hourly, tomorrowIso) {
        hourly.filter { it.timeIso.take(10) == tomorrowIso }
    }
    val dayAfterItems = remember(hourly, dayAfterIso) {
        hourly.filter { it.timeIso.take(10) == dayAfterIso }
    }

    val availableRanges = remember(todayItems, tomorrowItems, dayAfterItems, hourly) {
        buildList {
            add(HourlyDayRange.TODAY)
            if (tomorrowItems.isNotEmpty()) add(HourlyDayRange.TOMORROW)
            if (dayAfterItems.isNotEmpty()) add(HourlyDayRange.DAY_AFTER)
            if (hourly.size > 24) add(HourlyDayRange.THREE_DAYS)
        }
    }

    var selectedRange by remember { mutableStateOf(HourlyDayRange.TODAY) }
    val activeRange = if (selectedRange in availableRanges) selectedRange else HourlyDayRange.TODAY

    val displayHourly: List<HourlyWeather> = remember(activeRange, todayItems, tomorrowItems, dayAfterItems, hourly) {
        when (activeRange) {
            HourlyDayRange.TODAY -> todayItems
            HourlyDayRange.TOMORROW -> tomorrowItems.ifEmpty { todayItems }
            HourlyDayRange.DAY_AFTER -> dayAfterItems.ifEmpty { todayItems }
            HourlyDayRange.THREE_DAYS -> hourly
        }
    }

    val minT = displayHourly.minOfOrNull { it.tempC } ?: 0.0
    val maxT = displayHourly.maxOfOrNull { it.tempC } ?: 0.0
    val horizontalScrollState = rememberScrollState()

    LaunchedEffect(activeRange) {
        horizontalScrollState.animateScrollTo(0)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
        ) {
            // 顶部紧凑横屏导航栏 + 今天/明天/后天/三天 快捷切换
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                    Column {
                        Text(
                            text = "${activeRange.label}逐小时预报",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (displayHourly.isNotEmpty()) {
                            Text(
                                text = "气温范围 ${formatTemperature(minT, unit)} ~ ${formatTemperature(maxT, unit)} · 共 ${displayHourly.size} 小时",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    availableRanges.forEach { range ->
                        val selected = range == activeRange
                        Surface(
                            onClick = { selectedRange = range },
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
                                text = range.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (displayHourly.isEmpty()) {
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
                val itemWidth = 76.dp
                val itemSpacing = 10.dp
                val totalRowWidth = itemWidth * displayHourly.size +
                    itemSpacing * (displayHourly.size - 1).coerceAtLeast(0)

                Spacer(Modifier.height(6.dp))

                // 温度曲线 + 逐小时卡片整体联动横向滚动，节点与卡片严格居中对齐
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(horizontalScrollState)
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    if (displayHourly.size >= 2) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.width(totalRowWidth)
                        ) {
                            SyncedHourlyTempCurveCanvas(
                                temps = displayHourly.map { it.tempC },
                                itemWidth = itemWidth,
                                itemSpacing = itemSpacing,
                                modifier = Modifier
                                    .width(totalRowWidth)
                                    .height(74.dp)
                                    .padding(vertical = 10.dp)
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(itemSpacing)
                    ) {
                        displayHourly.forEach { item ->
                            val itemDate = item.timeIso.take(10)
                            val dayTag = if (
                                activeRange == HourlyDayRange.THREE_DAYS &&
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
}

@Composable
private fun SyncedHourlyTempCurveCanvas(
    temps: List<Double>,
    itemWidth: Dp,
    itemSpacing: Dp,
    modifier: Modifier = Modifier
) {
    if (temps.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val fillStart = lineColor.copy(alpha = 0.24f)
    val dotCenter = MaterialTheme.colorScheme.surface

    Canvas(modifier = modifier) {
        val minT = temps.min()
        val maxT = temps.max()
        val span = (maxT - minT).coerceAtLeast(1.0)
        val topPad = 6.dp.toPx()
        val bottomPad = 6.dp.toPx()
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val itemWidthPx = itemWidth.toPx()
        val spacingPx = itemSpacing.toPx()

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

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillStart, Color.Transparent),
                startY = topPad,
                endY = size.height
            )
        )
        drawPath(
            path = curvePath,
            color = lineColor,
            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
        )
        points.forEach { pt ->
            drawCircle(color = lineColor, radius = 3.8.dp.toPx(), center = pt)
            drawCircle(color = dotCenter, radius = 1.8.dp.toPx(), center = pt)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
