package com.chronoday.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.theme.ChronoDayTheme
import com.chronoday.app.ui.theme.GlassBackdrop
import com.chronoday.app.ui.theme.LocalGlassTheme
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val ALARM_CLOCK_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 锁屏亮屏全屏响铃页面：
 * 展示超大实时时钟、闹钟标签、今日天气卡片与农历/法定节假日问候，提供大按钮「稍后提醒」与「关闭闹钟」。
 */
class AlarmRingingActivity : ComponentActivity() {

    private var triggerSnoozeAction: (() -> Unit)? = null

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AlarmRingingService.ACTION_ALARM_STOPPED) {
                finishAndRemoveTask()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 若闹钟已在通知栏被关闭/稍后，直接静默退出，绝不展示幽灵响铃页
        if (!AlarmRingingService.isRinging) {
            finishAndRemoveTask()
            return
        }
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()

        ContextCompat.registerReceiver(
            this,
            stopReceiver,
            IntentFilter(AlarmRingingService.ACTION_ALARM_STOPPED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_LABEL).orEmpty()
        val ringtoneUri = intent.getStringExtra(AlarmScheduler.EXTRA_RINGTONE_URI).orEmpty()
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val crescendo = intent.getBooleanExtra(AlarmScheduler.EXTRA_CRESCENDO, false)
        val snoozeMinutes = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, 10)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)

        val performSnooze: () -> Unit = {
            startService(
                Intent(this, AlarmRingingService::class.java).apply {
                    action = AlarmRingingService.ACTION_SNOOZE
                    putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                    putExtra(AlarmScheduler.EXTRA_ALARM_LABEL, label)
                    putExtra(AlarmScheduler.EXTRA_RINGTONE_URI, ringtoneUri)
                    putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
                    putExtra(AlarmScheduler.EXTRA_CRESCENDO, crescendo)
                    putExtra(AlarmScheduler.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
                }
            )
            finishAndRemoveTask()
        }
        triggerSnoozeAction = performSnooze

        val app = application as ChronoDayApplication
        val container = app.container

        setContent {
            var prefs by remember { mutableStateOf(UserPreferences()) }
            var weather by remember { mutableStateOf<WeatherBundle?>(null) }
            var todayCountdowns by remember { mutableStateOf<List<String>>(emptyList()) }
            val today = remember { LocalDate.now() }
            val dayInfo = remember(today) { container.lunarCalendarEngine.getDayInfo(today) }

            LaunchedEffect(Unit) {
                prefs = runCatching { container.preferencesRepository.getPreferencesOnce() }
                    .getOrDefault(UserPreferences())
                val defaultCity = runCatching { container.cityRepository.getDefaultCityOrNull() }.getOrNull()
                if (defaultCity != null) {
                    weather = runCatching { container.weatherRepository.getCachedWeather(defaultCity.id) }.getOrNull()
                }
                todayCountdowns = runCatching {
                    container.anniversaryRepository.getAllOnce()
                        .map { container.anniversaryCalculator.compute(it, today) }
                        .filter { it.isToday }
                        .map { it.anniversary.title.trim() }
                        .filter { it.isNotBlank() }
                }.getOrDefault(emptyList())
            }

            ChronoDayTheme(
                themeMode = prefs.themeMode,
                themePreset = prefs.themePreset,
                glassBlurDp = prefs.glassBlurDp,
                glassCardOpacity = prefs.glassCardOpacity,
                customWallpaperPath = prefs.customWallpaperPath
            ) {
                GlassBackdrop {
                    AlarmRingingContent(
                        label = label,
                        isSnooze = isSnooze,
                        snoozeMinutes = snoozeMinutes,
                        dateLine = "${today.monthValue}月${today.dayOfMonth}日 ${dayInfo.weekDayText} · 农历${dayInfo.lunarMonthDayText}",
                        holidayGreeting = when (dayInfo.holidayBadge) {
                            HolidayBadge.REST -> "${dayInfo.holidayName ?: "法定"}假期，安心享受好时光"
                            HolidayBadge.WORK -> "今日调休补班，新的一天加油"
                            HolidayBadge.NONE -> {
                                val fest = dayInfo.festivals.firstOrNull() ?: dayInfo.solarTerm
                                if (!fest.isNullOrBlank()) "今日$fest，祝你一天顺心" else "早安，愿你今天元气满满"
                            }
                        },
                        weather = weather,
                        todayCountdowns = todayCountdowns,
                        unit = prefs.temperatureUnit,
                        onSnooze = performSnooze,
                        onDismiss = {
                            startService(
                                Intent(this, AlarmRingingService::class.java).apply {
                                    action = AlarmRingingService.ACTION_DISMISS
                                }
                            )
                            finishAndRemoveTask()
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!AlarmRingingService.isRinging) {
            finishAndRemoveTask()
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP ||
            keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        ) {
            triggerSnoozeAction?.invoke()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        triggerSnoozeAction = null
        runCatching { unregisterReceiver(stopReceiver) }
        super.onDestroy()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlarmRingingContent(
    label: String,
    isSnooze: Boolean,
    snoozeMinutes: Int,
    dateLine: String,
    holidayGreeting: String,
    weather: WeatherBundle?,
    todayCountdowns: List<String>,
    unit: TemperatureUnit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    var nowTime by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowTime = LocalTime.now()
            delay(1000L)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "ringPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringIconScale"
    )
    val isDark = LocalGlassTheme.current.isDark

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 顶部状态与实时时钟
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .graphicsLayer {
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = nowTime.format(ALARM_CLOCK_FORMATTER),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 68.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isSnooze) "稍后提醒 · ${label.ifBlank { "起床啦" }}" else label.ifBlank { "时光闹钟" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = dateLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = holidayGreeting,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // 中部：今日出行天气卡片（穿衣建议 + 核心指标 + 异常预警/温差）与今日倒数日胶囊
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            weather?.let { w ->
                val todayDaily = w.daily.firstOrNull()
                val dressingIndex = w.lifeIndices.firstOrNull { it.type == "3" }
                val primaryAlert = w.alerts.firstOrNull()
                val diffHighlight = w.yesterdayComparison?.let { cmp ->
                    if (abs(cmp.diffMaxC) >= 3.0) {
                        val delta = abs(cmp.diffMaxC).roundToInt()
                        if (cmp.diffMaxC < 0) "较昨日降温 ${delta}°" else "较昨日升温 ${delta}°"
                    } else {
                        null
                    }
                }
                val windText = buildString {
                    if (w.current.windDir.isNotBlank()) append(w.current.windDir)
                    if (w.current.windScale.isNotBlank()) {
                        append(w.current.windScale)
                        if (!w.current.windScale.endsWith("级")) append("级")
                    }
                }.ifBlank { "${w.current.windSpeedKmh.roundToInt()}km/h" }
                val precipProb = todayDaily?.precipProbability

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 第 1 层：天气图标 + 城市/天气/温差 + 实时温度
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                com.chronoday.app.ui.components.AnimatedWeatherHeroIcon(
                                    condition = w.current.condition,
                                    isDay = w.current.isDay,
                                    animate = true,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "${w.cityName} · ${w.current.conditionText}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        if (todayDaily != null) {
                                            append("${formatTemperature(todayDaily.tempMinC, unit)} ~ ${formatTemperature(todayDaily.tempMaxC, unit)}")
                                        }
                                        if (!diffHighlight.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(diffHighlight)
                                        } else {
                                            w.minutelyPrecip?.summary
                                                ?.takeIf { it.isNotBlank() && !it.contains("无降水") }
                                                ?.let {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(it)
                                                }
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (!diffHighlight.isNullOrBlank()) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatTemperature(w.current.tempC, unit),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        // 条件层：气象预警红条（仅存在预警时显示）
                        if (primaryAlert != null) {
                            val alertBg = if (isDark) Color(0x2EEF4444) else Color(0x18EF4444)
                            val alertBorder = if (isDark) Color(0x66F87171) else Color(0x4DEF4444)
                            val alertTextColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = alertBg,
                                border = BorderStroke(0.8.dp, alertBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = buildString {
                                        append("⚠️ ")
                                        append(primaryAlert.title)
                                        if (primaryAlert.text.isNotBlank()) {
                                            append(" · ")
                                            append(primaryAlert.text)
                                        }
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = alertTextColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }

                        // 第 2 层：精简出行指标胶囊（体感 / 空气质量 / 降水或风力）
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AlarmWeatherChip(
                                text = "体感 ${formatTemperature(w.current.feelsLikeC, unit)}",
                                isWarn = false,
                                isDark = isDark
                            )
                            w.airQuality?.let { aqi ->
                                AlarmWeatherChip(
                                    text = "空气 ${aqi.category} ${aqi.aqi}",
                                    isWarn = aqi.aqi > 100,
                                    isDark = isDark
                                )
                            }
                            if (precipProb != null && precipProb >= 10) {
                                AlarmWeatherChip(
                                    text = "降水 $precipProb%",
                                    isWarn = precipProb >= 50,
                                    isDark = isDark
                                )
                            } else {
                                AlarmWeatherChip(
                                    text = windText,
                                    isWarn = false,
                                    isDark = isDark
                                )
                            }
                        }

                        // 第 3 层：穿衣建议（出门必看，最多 2 行）
                        if (dressingIndex != null) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                            Text(
                                text = "🧥 穿衣 · ${dressingIndex.category}：${dressingIndex.description}",
                                style = MaterialTheme.typography.bodySmall,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 条件层：今日倒数日胶囊（仅当天命中倒数日时显示）
            if (todayCountdowns.isNotEmpty()) {
                val pillBg = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (isDark) 0.45f else 0.72f)
                val pillBorder = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pillBg,
                    border = BorderStroke(0.8.dp, pillBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🎉 今日倒数日 · ${todayCountdowns.joinToString(" / ")}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.20f)
                        ) {
                            Text(
                                text = "就是今天",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // 底部：防误触交互（点按/按音量键稍后提醒 + 右滑关闭闹钟）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OutlinedButton(
                onClick = onSnooze,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .height(54.dp),
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(Icons.Rounded.Snooze, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "稍后提醒（${snoozeMinutes} 分钟）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
            }

            SlideToDismissAlarmBar(onDismiss = onDismiss)

            Text(
                text = "按侧边音量键可快速稍后提醒",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

/**
 * 向右滑动关闭闹钟滑块（防迷糊误触）：
 * 拖动滑块超过 80% 行程并触发触觉反馈后关闭闹钟，未达阈值则平滑弹回起点。
 */
@Composable
private fun SlideToDismissAlarmBar(
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val thumbSizeDp = 52.dp
    val trackPaddingDp = 5.dp
    var trackWidthPx by remember { mutableStateOf(0f) }
    var dragOffsetPx by remember { mutableStateOf(0f) }
    var dismissed by remember { mutableStateOf(false) }

    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    val trackPaddingPx = with(density) { trackPaddingDp.toPx() }
    val maxOffsetPx = (trackWidthPx - thumbSizePx - trackPaddingPx * 2f).coerceAtLeast(1f)
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        label = "slideDismissOffset"
    )
    val progress = (animatedOffset / maxOffsetPx).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp)
            .height(60.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f + 0.24f * progress))
            .onSizeChanged { trackWidthPx = it.width.toFloat() }
            .padding(trackPaddingDp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = if (progress > 0.68f) "松手关闭闹钟" else "右滑关闭闹钟  >>>",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary.copy(alpha = (1f - progress * 0.55f).coerceIn(0.35f, 1f)),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp)
        )

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 4.dp,
            modifier = Modifier
                .size(thumbSizeDp)
                .graphicsLayer { translationX = animatedOffset }
                .pointerInput(maxOffsetPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (!dismissed) {
                                if (dragOffsetPx >= maxOffsetPx * 0.68f) {
                                    dismissed = true
                                    dragOffsetPx = maxOffsetPx
                                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
                                    onDismiss()
                                } else {
                                    dragOffsetPx = 0f
                                }
                            }
                        },
                        onDragCancel = {
                            if (!dismissed) dragOffsetPx = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            if (!dismissed) {
                                dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                            }
                        }
                    )
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.AlarmOff,
                    contentDescription = "滑动关闭闹钟",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun AlarmWeatherChip(
    text: String,
    isWarn: Boolean,
    isDark: Boolean
) {
    val bgColor = when {
        isWarn && isDark -> Color(0x24F59E0B)
        isWarn -> Color(0x1AF59E0B)
        isDark -> Color.White.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val borderColor = when {
        isWarn && isDark -> Color(0x4DFCD34D)
        isWarn -> Color(0x4DF59E0B)
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
    }
    val textColor = when {
        isWarn && isDark -> Color(0xFFFCD34D)
        isWarn -> Color(0xFFB45309)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bgColor,
        border = BorderStroke(0.7.dp, borderColor)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
