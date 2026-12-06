package com.chronoday.app.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
    val snackbarHostState = remember { SnackbarHostState() }

    var apiKeyInput by remember(state.preferences.qweatherApiKey) {
        mutableStateOf(state.preferences.qweatherApiKey)
    }
    var apiHostInput by remember(state.preferences.qweatherApiHost) {
        mutableStateOf(state.preferences.qweatherApiHost)
    }
    var includeApiKeyInBackup by remember { mutableStateOf(true) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var localToastMessage by remember { mutableStateOf<String?>(null) }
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
                    containerColor = androidx.compose.ui.graphics.Color.Transparent
                )
            )
        },
        containerColor = androidx.compose.ui.graphics.Color.Transparent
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
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("自定义背景壁纸与毛玻璃质感", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { wallpaperPickerLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (state.preferences.customWallpaperPath.isNotBlank()) "更换壁纸" else "选择背景壁纸")
                        }
                        if (state.preferences.customWallpaperPath.isNotBlank()) {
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

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("桌面图标随天气变化", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "根据今日天气自动切换晴、夜、云、雨、雷、雪、雾图标（关闭时固定为默认雨过天晴图标）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = state.preferences.dynamicWeatherIconEnabled,
                            onCheckedChange = viewModel::setDynamicWeatherIconEnabled
                        )
                    }
                }
            }

            // 1.2 底部导航栏管理（天气固定首位，其余模块自由开关与排序）
            item {
                val tabLabelMap = mapOf(
                    "calendar" to "万年历",
                    "anniversary" to "纪念日",
                    "notes" to "记事本"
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

            // 1.5 桌面小组件一键添加
            item {
                val pinWidget: (Class<*>, String) -> Unit = { receiverClass, label ->
                    val manager = android.appwidget.AppWidgetManager.getInstance(context)
                    if (manager.isRequestPinAppWidgetSupported) {
                        val provider = android.content.ComponentName(context, receiverClass)
                        val ok = manager.requestPinAppWidget(provider, null, null)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (ok) "请在系统弹窗中确认将「$label」添加到桌面"
                                else "桌面暂未响应，请在桌面长按 → 安卓小部件/窗口小工具中添加"
                            )
                        }
                    } else {
                        scope.launch {
                            snackbarHostState.showSnackbar("当前桌面不支持一键添加，请在桌面长按 → 安卓小部件/窗口小工具中添加「时光天气」")
                        }
                    }
                }
                SettingsSectionCard(title = "桌面小组件") {
                    Text(
                        text = "一键将小组件固定到手机桌面（也可在桌面长按 → 安卓小部件 / 窗口小工具中手动添加）。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                pinWidget(
                                    com.chronoday.app.widget.WeatherDateWidgetReceiver::class.java,
                                    "今日天气与日期"
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("添加天气小组件")
                        }
                        OutlinedButton(
                            onClick = {
                                pinWidget(
                                    com.chronoday.app.widget.AnniversaryWidgetReceiver::class.java,
                                    "置顶纪念日"
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("添加纪念日小组件")
                        }
                    }
                }
            }

            // 2. 和风天气数据源配置
            item {
                SettingsSectionCard(title = "天气数据源（和风天气 / Open-Meteo）") {
                    Text(
                        text = if (state.preferences.isQWeatherConfigured) {
                            "当前优先使用：和风天气（含生活指数与预警，异常时自动回退 Open-Meteo）"
                        } else {
                            "当前使用：Open-Meteo 免费开源接口。填写和风天气 Key 后可解锁生活指数与天气预警。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("和风天气 API Key") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = apiHostInput,
                        onValueChange = { apiHostInput = it },
                        label = { Text("API Host（如 devapi.qweather.com 或专属域名）") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.saveQWeatherConfig(apiKeyInput, apiHostInput) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("保存配置")
                        }
                        OutlinedButton(
                            onClick = { viewModel.testQWeatherConnection(apiKeyInput, apiHostInput) },
                            enabled = !state.isTestingConnection,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (state.isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("测试连接")
                        }
                    }

                    if (state.preferences.isQWeatherConfigured) {
                        TextButton(
                            onClick = {
                                apiKeyInput = ""
                                viewModel.saveQWeatherConfig("", "devapi.qweather.com")
                            }
                        ) {
                            Text("清除 Key 并切换回 Open-Meteo")
                        }
                    }
                }
            }

            // 3. 早安天气播报与降温提醒
            item {
                SettingsSectionCard(title = "早安天气播报与降温提醒") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("开启每日早安天气推送", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "推送今日温度、穿衣建议，遇降温/降雨/预警自动提示",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        androidx.compose.material3.Switch(
                            checked = state.preferences.morningWeatherAlertEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.setMorningWeatherAlert(enabled, state.preferences.morningWeatherHour)
                            }
                        )
                    }
                    if (state.preferences.morningWeatherAlertEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(6 to "06:00", 7 to "07:00", 8 to "08:00", 9 to "09:00").forEach { (h, label) ->
                                FilterChip(
                                    selected = state.preferences.morningWeatherHour == h,
                                    onClick = { viewModel.setMorningWeatherAlert(true, h) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. 纪念日通知提醒
            item {
                SettingsSectionCard(title = "纪念日每日提醒") {
                    val timeLabel = "${state.preferences.reminderHour.toString().padStart(2, '0')}:${state.preferences.reminderMinute.toString().padStart(2, '0')}"
                    Text(
                        text = "每日固定检查时间：$timeLabel",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(8 to "08:00", 9 to "09:00", 12 to "12:00", 20 to "20:00").forEach { (h, label) ->
                            FilterChip(
                                selected = state.preferences.reminderHour == h,
                                onClick = { viewModel.updateReminderTime(h, 0) },
                                label = { Text(label) }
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
                        Text("检查权限并发送测试通知")
                    }
                }
            }

            // 4. 本地 JSON 导入/导出备份
            item {
                SettingsSectionCard(title = "本地数据备份（JSON）") {
                    Text(
                        text = "纯本地离线存储，随时可将纪念日、城市列表与偏好导出为 JSON 文件备份或迁移到新手机。",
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

            // 5. 关于与检查更新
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

    // 发现新版本弹窗
    state.availableUpdate?.let { release ->
        UpdateAvailableDialog(
            release = release,
            onOpenBrowser = {
                runCatching {
                    val targetUrl = release.apkDownloadUrl?.takeIf { it.isNotBlank() } ?: release.htmlUrl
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
    onOpenBrowser: () -> Unit,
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
                        text = "安装包大小：$sizeText（已签名，支持无损覆盖安装）",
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
            Button(onClick = onOpenBrowser) {
                Text("浏览器下载")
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
