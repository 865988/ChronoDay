package com.chronoday.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.BuildConfig
import com.chronoday.app.data.update.AppReleaseInfo
import com.chronoday.app.domain.backup.RestoreMode
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.ThemeMode
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKeyInput by remember(state.preferences.qweatherApiKey) {
        mutableStateOf(state.preferences.qweatherApiKey)
    }
    var apiHostInput by remember(state.preferences.qweatherApiHost) {
        mutableStateOf(state.preferences.qweatherApiHost)
    }
    var includeApiKeyInBackup by remember { mutableStateOf(true) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var localToastMessage by remember { mutableStateOf<String?>(null) }
    val showLocalToast: (String) -> Unit = { msg ->
        scope.launch {
            localToastMessage = null
            kotlinx.coroutines.delay(16L)
            localToastMessage = msg
        }
    }
    val activeToastMessage = state.statusMessage ?: localToastMessage

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.sendTestNotification()
        } else {
            localToastMessage = "未授予通知权限，无法发送本地提醒"
        }
    }

    // SAF 导出 JSON 备份
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.buildBackupJson(includeApiKey = includeApiKeyInBackup)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    localToastMessage = "完整备份已导出为 JSON 文件"
                }.onFailure {
                    localToastMessage = "导出失败：${it.message}"
                }
            }
        }
    }

    // SAF 导入 JSON 备份（选择覆盖还原或合并导入）
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    if (raw != null) {
                        pendingRestoreJson = raw
                    }
                }.onFailure {
                    localToastMessage = "读取备份文件失败：${it.message}"
                }
            }
        }
    }

    // 选择自定义背景壁纸
    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            viewModel.setCustomWallpaperFromUri(uri)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置与备份", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 外观与显示（柔和莫兰迪主题 + 毛玻璃壁纸）
            item {
                SettingsSectionCard(title = "外观与个性主题") {
                    Text("明暗模式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.preferences.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("精选莫兰迪主题色", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val presets = com.chronoday.app.domain.model.AppThemePreset.entries
                    presets.chunked(3).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                val spec = com.chronoday.app.ui.theme.MorandiPalettes.of(preset)
                                val selected = state.preferences.themePreset == preset
                                androidx.compose.material3.Surface(
                                    onClick = { viewModel.setThemePreset(preset) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        androidx.compose.foundation.Canvas(modifier = Modifier.size(16.dp)) {
                                            drawCircle(color = spec.swatchB, radius = size.minDimension / 2f)
                                            drawCircle(color = spec.swatchA, radius = size.minDimension / 3.2f)
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowPresets.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("背景壁纸与毛玻璃质感", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val glassTheme = com.chronoday.app.ui.theme.LocalGlassTheme.current
                    val activeBuiltIn = com.chronoday.app.ui.theme.BuiltInWallpaper.fromStoragePath(state.preferences.customWallpaperPath)
                    val isDefaultBackdrop = state.preferences.customWallpaperPath.isBlank()
                    val isGalleryWallpaper = state.preferences.customWallpaperPath.isNotBlank() && activeBuiltIn == null

                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "wp_default") {
                            val selected = isDefaultBackdrop
                            androidx.compose.material3.Surface(
                                onClick = { viewModel.selectBuiltInWallpaper(null) },
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(106.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    val bgColors = if (glassTheme.isDark) glassTheme.spec.darkBgGradient else glassTheme.spec.lightBgGradient
                                    val orbA = if (glassTheme.isDark) glassTheme.spec.darkOrbA else glassTheme.spec.lightOrbA
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRect(brush = androidx.compose.ui.graphics.Brush.verticalGradient(bgColors))
                                        drawRect(
                                            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                                colors = listOf(orbA.copy(alpha = 0.65f), Color.Transparent),
                                                center = androidx.compose.ui.geometry.Offset(size.width * 0.25f, size.height * 0.22f),
                                                radius = size.width * 0.9f
                                            )
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.36f))
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "主题默认",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        items(
                            count = com.chronoday.app.ui.theme.BuiltInWallpaper.entries.size,
                            key = { com.chronoday.app.ui.theme.BuiltInWallpaper.entries[it].id }
                        ) { idx ->
                            val wp = com.chronoday.app.ui.theme.BuiltInWallpaper.entries[idx]
                            val selected = activeBuiltIn == wp
                            androidx.compose.material3.Surface(
                                onClick = { viewModel.selectBuiltInWallpaper(wp) },
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(106.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    com.chronoday.app.ui.theme.BuiltInWallpaperCanvas(
                                        wallpaper = wp,
                                        isDark = glassTheme.isDark,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.40f))
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = wp.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { wallpaperPickerLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isGalleryWallpaper) "更换相册壁纸" else "从相册选择壁纸")
                        }
                        if (isGalleryWallpaper) {
                            OutlinedButton(
                                onClick = viewModel::clearCustomWallpaper,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("恢复默认背景")
                            }
                        }
                    }

                    // 毛玻璃模糊度滑块
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("背景毛玻璃模糊度", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${state.preferences.glassBlurDp.toInt()} dp",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    androidx.compose.material3.Slider(
                        value = state.preferences.glassBlurDp,
                        onValueChange = viewModel::setGlassBlurDp,
                        valueRange = 0f..36f
                    )

                    // 毛玻璃卡片不透明度滑块
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("卡片磨砂不透明度", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${(state.preferences.glassCardOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    androidx.compose.material3.Slider(
                        value = state.preferences.glassCardOpacity,
                        onValueChange = viewModel::setGlassCardOpacity,
                        valueRange = 0.45f..0.95f
                    )

                    Spacer(Modifier.height(4.dp))
                    Text("温度单位", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TemperatureUnit.entries.forEach { unit ->
                            FilterChip(
                                selected = state.preferences.temperatureUnit == unit,
                                onClick = { viewModel.setTemperatureUnit(unit) },
                                label = { Text(unit.label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("天气动态背景动画", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "在天气卡片内渲染晴光、浮云、雨滴、雷电、飘雪等实时动效",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = state.preferences.weatherAnimationEnabled,
                            onCheckedChange = viewModel::setWeatherAnimationEnabled
                        )
                    }
                }
            }

            // 1.2 底部导航栏管理（天气固定首位，其余模块自由开关与排序）
            item {
                val tabLabelMap = mapOf(
                    "calendar" to "万年历",
                    "anniversary" to "倒数日",
                    "notes" to "记事本",
                    "alarm" to "闹钟"
                )
                SettingsSectionCard(title = "底部导航栏管理") {
                    Text(
                        text = "「天气」固定为默认首页，其余页面可自由开启/隐藏并调整显示顺序。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 固定首位：天气
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("1. 天气", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "默认首页 · 固定首位",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val order = state.preferences.optionalTabOrder
                    order.forEachIndexed { idx, route ->
                        val label = tabLabelMap[route] ?: route
                        val enabled = route !in state.preferences.hiddenTabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 2}. $label",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { viewModel.moveOptionalTab(route, moveUp = true) },
                                enabled = idx > 0,
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("上移")
                            }
                            TextButton(
                                onClick = { viewModel.moveOptionalTab(route, moveUp = false) },
                                enabled = idx < order.lastIndex,
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Text("下移")
                            }
                            androidx.compose.material3.Switch(
                                checked = enabled,
                                onCheckedChange = { checked -> viewModel.toggleOptionalTab(route, checked) }
                            )
                        }
                    }
                }
            }

            // 3. 早安天气播报与降温提醒（同步作息时间，无声无震动）
            item {
                val sleepSchedule by com.chronoday.app.alarm.SleepScheduleStore
                    .observe(context)
                    .collectAsStateWithLifecycle(initialValue = com.chronoday.app.alarm.SleepScheduleStore.get(context))
                val syncHint = if (sleepSchedule.enabled) {
                    val wakeStr = "%02d:%02d".format(sleepSchedule.wakeHour, sleepSchedule.wakeMinute)
                    "已同步作息起床时间 $wakeStr（${sleepSchedule.repeatMode.label}）· 休息日不打扰"
                } else {
                    "未开启作息，默认每日 08:00 推送（在闹钟页开启「作息」后自动同步）"
                }
                SettingsSectionCard(title = "早安天气播报") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "仅在锁屏与通知栏显示温度、降水和预警，无提示音、无震动",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        )
                        androidx.compose.material3.Switch(
                            checked = state.preferences.morningWeatherAlertEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.setMorningWeatherAlert(
                                    enabled,
                                    sleepSchedule.wakeHour,
                                    sleepSchedule.wakeMinute
                                )
                            }
                        )
                    }
                    if (state.preferences.morningWeatherAlertEnabled) {
                        Text(
                            text = syncHint,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 4. 倒数日每日提醒
            item {
                var showAnnivTimePicker by remember { mutableStateOf(false) }
                SettingsSectionCard(title = "倒数日每日提醒") {
                    val timeLabel = "${state.preferences.reminderHour.toString().padStart(2, '0')}:${state.preferences.reminderMinute.toString().padStart(2, '0')}"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "提醒时间：$timeLabel",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        TextButton(onClick = { showAnnivTimePicker = true }) {
                            Text("自定义时间")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(8 to "08:00", 12 to "12:00", 18 to "18:00", 21 to "21:00").forEach { (h, label) ->
                            FilterChip(
                                selected = state.preferences.reminderHour == h && state.preferences.reminderMinute == 0,
                                onClick = { viewModel.updateReminderTime(h, 0) },
                                modifier = Modifier.weight(1f),
                                label = {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = label, maxLines = 1)
                                    }
                                }
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("发送测试通知")
                    }
                }
                if (showAnnivTimePicker) {
                    com.chronoday.app.ui.alarm.AlarmTimeWheelPickerDialog(
                        initialHour = state.preferences.reminderHour,
                        initialMinute = state.preferences.reminderMinute,
                        title = "设置倒数日提醒时间",
                        showSeconds = false,
                        onDismiss = { showAnnivTimePicker = false },
                        onConfirm = { h, m, _ ->
                            viewModel.updateReminderTime(h, m)
                            showAnnivTimePicker = false
                        }
                    )
                }
            }

            // 5. 桌面小组件一键添加
            item {
                val pinWidget: (Class<*>, String) -> Unit = { receiverClass, label ->
                    val manager = android.appwidget.AppWidgetManager.getInstance(context)
                    if (manager.isRequestPinAppWidgetSupported) {
                        val provider = android.content.ComponentName(context, receiverClass)
                        val existingCount = runCatching { manager.getAppWidgetIds(provider).size }.getOrDefault(0)
                        val reqCode = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
                        val callbackIntent = Intent(context, receiverClass).apply {
                            action = "com.chronoday.app.ACTION_WIDGET_PINNED"
                        }
                        val successCallback = android.app.PendingIntent.getBroadcast(
                            context,
                            reqCode,
                            callbackIntent,
                            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                        )
                        val ok = runCatching {
                            manager.requestPinAppWidget(provider, android.os.Bundle(), successCallback)
                        }.getOrDefault(false)
                        showLocalToast(
                            when {
                                ok && existingCount > 0 -> "已再次发起添加「$label」（若系统拦截重复弹窗，请在桌面长按添加）"
                                ok -> "请在系统弹窗中确认将「$label」添加到桌面"
                                else -> "系统桌面暂未响应，请在桌面长按 → 添加小部件手动添加「$label」"
                            }
                        )
                    } else {
                        showLocalToast("当前桌面不支持一键添加，请在桌面长按 → 添加小部件中找到「时光天气」")
                    }
                }
                SettingsSectionCard(title = "桌面小组件") {
                    Text(
                        text = "一键将天气与日期小组件添加到手机桌面；倒数日小组件请在「倒数日」页点击对应卡片一键发送到桌面（支持多个倒数日独立展示）。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            pinWidget(
                                com.chronoday.app.widget.WeatherDateWidgetReceiver::class.java,
                                "今日天气与日期"
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("添加天气小组件")
                    }
                }
            }

            // 6. 和风天气数据源配置
            item {
                val isLocked = state.isQWeatherLocked
                val isBusy = state.isSavingQWeather || state.isTestingConnection
                val displayKeyValue = if (isLocked) maskApiKey(apiKeyInput) else apiKeyInput

                SettingsSectionCard(title = "天气数据源") {
                    Text(
                        text = if (state.preferences.isQWeatherConfigured) {
                            "当前数据源：和风天气"
                        } else {
                            "当前数据源：Open-Meteo"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = displayKeyValue,
                        onValueChange = {
                            if (!isBusy) {
                                apiKeyInput = it
                                viewModel.clearQWeatherError()
                            }
                        },
                        enabled = !isLocked,
                        readOnly = isLocked,
                        isError = !isLocked && state.qweatherError != null,
                        label = { Text(if (isLocked) "和风天气 API Key（已锁定）" else "和风天气 API Key") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = apiHostInput,
                        onValueChange = {
                            if (!isBusy) {
                                apiHostInput = it
                                viewModel.clearQWeatherError()
                            }
                        },
                        enabled = !isLocked,
                        readOnly = isLocked,
                        isError = !isLocked && state.qweatherError != null,
                        label = { Text(if (isLocked) "API Host（已锁定）" else "API Host") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    state.qweatherError?.let { errMsg ->
                        androidx.compose.material3.Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // 两个按钮位置对调：左侧测试连接/重新测试，右侧保存并验证/修改配置
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (!isBusy) viewModel.testQWeatherConnection(apiKeyInput, apiHostInput) },
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (isLocked) "重新测试" else "测试连接")
                        }

                        if (isLocked) {
                            Button(
                                onClick = { if (!isBusy) viewModel.unlockQWeatherEdit() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("修改配置")
                            }
                        } else {
                            Button(
                                onClick = { if (!isBusy) viewModel.saveAndVerifyQWeatherConfig(apiKeyInput, apiHostInput) },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (state.isSavingQWeather) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("验证中...")
                                } else {
                                    Text("保存并验证")
                                }
                            }
                        }
                    }

                    if (state.preferences.isQWeatherConfigured && !isLocked) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    if (!isBusy) {
                                        apiKeyInput = state.preferences.qweatherApiKey
                                        apiHostInput = state.preferences.qweatherApiHost
                                        viewModel.cancelQWeatherEdit()
                                    }
                                }
                            ) {
                                Text("取消修改")
                            }
                        }
                    }
                }
            }

            // 7. 标准 WebDAV 云同步
            item {
                val webDavConfig by com.chronoday.app.data.sync.WebDavConfigStore
                    .observe(context)
                    .collectAsStateWithLifecycle(initialValue = com.chronoday.app.data.sync.WebDavConfigStore.get(context))
                SettingsSectionCard(title = "WebDAV 云同步") {
                    WebDavSyncContent(
                        savedConfig = webDavConfig,
                        isLocked = state.isWebDavLocked,
                        isTesting = state.isWebDavTesting,
                        isSaving = state.isWebDavSaving,
                        isUploading = state.isWebDavUploading,
                        isRestoring = state.isWebDavRestoring,
                        errorMessage = state.webDavError,
                        onClearError = viewModel::clearWebDavError,
                        onUnlockEdit = viewModel::unlockWebDavEdit,
                        onCancelEdit = viewModel::cancelWebDavEdit,
                        onSaveAndVerify = viewModel::saveAndVerifyWebDavConfig,
                        onSaveToggles = viewModel::saveWebDavConfig,
                        onTestConnection = viewModel::testWebDavConnection,
                        onUploadNow = viewModel::uploadBackupToWebDav,
                        onFetchBackups = viewModel::fetchWebDavBackups
                    )
                }
            }

            // 8. 本地 JSON 导入/导出备份
            item {
                SettingsSectionCard(title = "本地数据备份（JSON）") {
                    Text(
                        text = "纯本地离线存储，随时可将倒数日、城市列表与偏好导出为 JSON 文件备份或迁移到新手机。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val fileName = "chronoday_backup_${LocalDate.now()}.json"
                                exportLauncher.launch(fileName)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导出备份")
                        }
                        OutlinedButton(
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导入恢复")
                        }
                    }
                }
            }

            // 9. 关于与检查更新
            item {
                SettingsSectionCard(title = "关于与检查更新") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "时光天气 v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Build #${BuildConfig.BUILD_NUMBER} · 来源 GitHub Releases",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Button(
                        onClick = viewModel::checkForUpdates,
                        enabled = !state.isCheckingUpdate,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("正在检查更新...")
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("检查更新")
                            if (state.hasUpdateBadge) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFEF4444))
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    com.chronoday.app.ui.components.TopFloatingToast(
        message = activeToastMessage,
        onDismiss = {
            viewModel.clearStatusMessage()
            localToastMessage = null
        },
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }

    if (state.showWebDavRestoreDialog) {
        WebDavRestoreDialog(
            backups = state.webDavBackups,
            isBusy = state.isWebDavRestoring,
            onRestore = viewModel::restoreFromWebDav,
            onDismiss = viewModel::dismissWebDavRestoreDialog
        )
    }

    // 发现新版本弹窗（调用系统浏览器下载安装包）
    state.availableUpdate?.let { release ->
        UpdateAvailableDialog(
            release = release,
            onDownloadProxy = {
                runCatching {
                    val targetUrl = release.bestDownloadUrl(preferProxy = true)
                    if (targetUrl.isNotBlank()) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                    }
                }
                viewModel.dismissUpdateDialog()
            },
            onDownloadDirect = {
                runCatching {
                    val targetUrl = release.bestDownloadUrl(preferProxy = false)
                    if (targetUrl.isNotBlank()) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                    }
                }
                viewModel.dismissUpdateDialog()
            },
            onDismiss = viewModel::dismissUpdateDialog
        )
    }
}

@Composable
private fun UpdateAvailableDialog(
    release: AppReleaseInfo,
    onDownloadProxy: () -> Unit,
    onDownloadDirect: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeText = if (release.apkSizeBytes > 0L) {
        String.format(Locale.US, "%.1f MB", release.apkSizeBytes / (1024.0 * 1024.0))
    } else {
        ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("发现新版本 ${release.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sizeText.isNotBlank()) {
                    Text(
                        text = "安装包大小：$sizeText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!release.proxyDownloadUrl.isNullOrBlank()) {
                    OutlinedButton(onClick = onDownloadProxy) {
                        Text("加速下载")
                    }
                }
                Button(onClick = onDownloadDirect) {
                    Text("GitHub 直连")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后")
            }
        }
    )
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private fun maskApiKey(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.length > 8) {
        "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    } else {
        "••••••••"
    }
}
