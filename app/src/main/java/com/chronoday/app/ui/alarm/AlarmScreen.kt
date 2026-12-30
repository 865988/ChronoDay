package com.chronoday.app.ui.alarm

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.chronoday.app.ui.components.draggedItemVisual
import com.chronoday.app.ui.components.longPressDragReorder
import com.chronoday.app.ui.components.rememberLongPressDragReorderState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import com.chronoday.app.ui.components.TopBarAddButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.alarm.AlarmScheduler
import com.chronoday.app.domain.model.AlarmItem
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.NextAlarmResult
import com.chronoday.app.ui.components.TopFloatingToast
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmScreen(
    viewModel: AlarmViewModel,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<AlarmItem?>(null) }
    var quickTimePickTarget by remember { mutableStateOf<AlarmItem?>(null) }
    var showSleepSettings by remember { mutableStateOf(false) }
    var quickPickSleepBedtime by remember { mutableStateOf(false) }
    var quickPickSleepWake by remember { mutableStateOf(false) }
    var exactAlarmAllowed by remember { mutableStateOf(AlarmScheduler.canScheduleExactAlarms(context)) }
    var ignoringBatteryOpt by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var autoStartDone by remember { mutableStateOf(!needsOemAutoStartPermission() || isAutoStartConfirmed(context)) }
    var fullScreenIntentAllowed by remember { mutableStateOf(canUseFullScreenAlarmIntent(context)) }
    var permHintDismissed by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    // 从系统设置页返回（ON_RESUME）或分屏实时授权时，立即重新检测各项权限状态
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val recheckPermission: () -> Unit = {
            val granted = AlarmScheduler.canScheduleExactAlarms(context)
            if (granted && !exactAlarmAllowed) {
                viewModel.onExactAlarmPermissionGranted()
            }
            exactAlarmAllowed = granted
            ignoringBatteryOpt = isIgnoringBatteryOptimizations(context)
            autoStartDone = !needsOemAutoStartPermission() || isAutoStartConfirmed(context)
            fullScreenIntentAllowed = canUseFullScreenAlarmIntent(context)
        }
        val lifecycleObserver = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                recheckPermission()
            }
        }
        val permReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: Intent?) {
                recheckPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            permReceiver,
            android.content.IntentFilter(android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(permReceiver) }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("节假日闹钟", style = MaterialTheme.typography.titleLarge) },
                    actions = {
                        TopBarAddButton(
                            contentDescription = "新建闹钟",
                            onClick = viewModel::openNewEditor
                        )
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = "设置"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            containerColor = Color.Transparent
        ) { innerPadding ->
            val listState = rememberLazyListState()
            val dragState = rememberLongPressDragReorderState<AlarmDisplayItem>(listState)
            val displayItems = dragState.workingItems ?: state.items

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .longPressDragReorder(
                        state = dragState,
                        items = displayItems,
                        keyOf = { it.alarm.id },
                        groupOf = { false },
                        onCommitOrder = viewModel::reorderAlarms
                    ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 柔和的响铃保障小贴士（各占一行，按钮统一显示「开启」，全部完成后自动隐藏）
                if (!permHintDismissed && (!exactAlarmAllowed || !ignoringBatteryOpt || !autoStartDone || !fullScreenIntentAllowed)) {
                    item(key = "alarm_perm_hint") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "响铃小贴士",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    IconButton(
                                        onClick = { permHintDismissed = true },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "暂不提示",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                if (!exactAlarmAllowed) {
                                    PermissionGuideRow(
                                        label = "1. 精准闹铃权限",
                                        onEnable = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                                        data = Uri.parse("package:${context.packageName}")
                                                    }
                                                )
                                            }
                                        }
                                    )
                                }

                                if (!ignoringBatteryOpt) {
                                    PermissionGuideRow(
                                        label = "2. 忽略电池优化",
                                        onEnable = { requestIgnoreBatteryOptimizations(context) }
                                    )
                                }

                                if (!autoStartDone) {
                                    PermissionGuideRow(
                                        label = "3. 后台自启动",
                                        onEnable = {
                                            markAutoStartConfirmed(context)
                                            openOemAutoStartSettings(context)
                                        }
                                    )
                                }

                                if (!fullScreenIntentAllowed) {
                                    PermissionGuideRow(
                                        label = "4. 锁屏全屏响铃",
                                        onEnable = { openFullScreenIntentSettings(context) }
                                    )
                                }
                            }
                        }
                    }
                }

                // 顶部最近一次闹钟概览卡片
                item(key = "alarm_summary") {
                    NextAlarmSummaryCard(soonest = state.soonestAlarm)
                }

                // 作息闹钟卡片（固定在闹钟列表上方，不参与拖拽）
                item(key = "alarm_sleep_schedule") {
                    SleepScheduleCard(
                        display = state.sleepDisplay,
                        onToggleWakeAlarm = viewModel::toggleSleepWakeAlarm,
                        onEditBedtime = { quickPickSleepBedtime = true },
                        onEditWakeTime = { quickPickSleepWake = true },
                        onOpenSettings = { showSleepSettings = true },
                        onCancelSnooze = viewModel::cancelSleepSnooze,
                        onToggleSkipNext = viewModel::toggleSleepSkipNext
                    )
                }

                if (displayItems.isEmpty()) {
                    item(key = "alarm_empty") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Alarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text("还没有闹钟", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "点击右上角「+」新建闹钟",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(displayItems, key = { it.alarm.id }) { display ->
                        val isDragging = dragState.draggedKey == display.alarm.id
                        Box(
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .draggedItemVisual(isDragging, dragState.dragOffsetY)
                        ) {
                            AlarmItemCard(
                                display = display,
                                onTapTime = { quickTimePickTarget = display.alarm },
                                onToggle = { enabled -> viewModel.toggleEnabled(display.alarm, enabled) },
                                onToggleSkip = { viewModel.toggleSkipNext(display.alarm) },
                                onCancelSnooze = { viewModel.cancelSnooze(display.alarm) },
                                onEdit = { viewModel.openEditEditor(display.alarm) },
                                onDelete = { pendingDelete = display.alarm }
                            )
                        }
                    }
                }

                item(key = "alarm_bottom_spacer") { Spacer(Modifier.height(76.dp)) }
            }
        }

        TopFloatingToast(
            message = state.statusMessage,
            onDismiss = viewModel::clearStatusMessage,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    quickTimePickTarget?.let { target ->
        AlarmTimeWheelPickerDialog(
            initialHour = target.hour,
            initialMinute = target.minute,
            initialSecond = target.second,
            onDismiss = { quickTimePickTarget = null },
            onConfirm = { h, m, s ->
                viewModel.quickUpdateTime(target, h, m, s)
                quickTimePickTarget = null
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除闹钟？") },
            text = { Text("确定删除 ${target.formattedTime()}「${target.label.ifBlank { target.repeatMode.shortLabel }}」吗？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAlarm(target.id)
                        pendingDelete = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }

    val editing = state.editingAlarm
    if (state.isEditorOpen && editing != null) {
        AlarmEditorSheet(
            initial = editing,
            previewNextTrigger = viewModel::previewNextTrigger,
            onSave = viewModel::saveAlarm,
            onDismiss = viewModel::closeEditor
        )
    }

    if (quickPickSleepBedtime) {
        val sleep = state.sleepDisplay.schedule
        AlarmTimeWheelPickerDialog(
            initialHour = sleep.bedtimeHour,
            initialMinute = sleep.bedtimeMinute,
            title = "设置就寝时间",
            showSeconds = false,
            onDismiss = { quickPickSleepBedtime = false },
            onConfirm = { h, m, _ ->
                viewModel.quickUpdateSleepBedtime(h, m)
                quickPickSleepBedtime = false
            }
        )
    }

    if (quickPickSleepWake) {
        val sleep = state.sleepDisplay.schedule
        AlarmTimeWheelPickerDialog(
            initialHour = sleep.wakeHour,
            initialMinute = sleep.wakeMinute,
            title = "设置起床时间",
            showSeconds = false,
            onDismiss = { quickPickSleepWake = false },
            onConfirm = { h, m, _ ->
                viewModel.quickUpdateSleepWakeTime(h, m)
                quickPickSleepWake = false
            }
        )
    }

    if (showSleepSettings) {
        SleepScheduleSettingsSheet(
            initialSchedule = state.sleepDisplay.schedule,
            onDismiss = { showSleepSettings = false },
            onSave = { updated ->
                viewModel.saveSleepSchedule(updated)
                showSleepSettings = false
            },
            onTestBedtimeReminder = viewModel::sendTestBedtimeReminder
        )
    }
}

@Composable
private fun NextAlarmSummaryCard(soonest: AlarmDisplayItem?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (soonest != null && soonest.nextTrigger != null) {
                    val trigger = soonest.nextTrigger
                    val formatter = if (trigger.triggerDateTime.second != 0) {
                        NEXT_ALARM_DATE_HMS_FORMATTER
                    } else {
                        NEXT_ALARM_DATE_HM_FORMATTER
                    }
                    val dateLabel = trigger.triggerDateTime.format(formatter)
                    Text(
                        text = trigger.countdownText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = buildString {
                            append("下次响铃：$dateLabel")
                            if (soonest.alarm.label.isNotBlank()) append(" · ${soonest.alarm.label}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    trigger.holidayNote?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        text = "暂无开启中的闹钟",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    display: AlarmDisplayItem,
    onTapTime: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onToggleSkip: () -> Unit,
    onCancelSnooze: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val alarm = display.alarm
    val next = display.nextTrigger
    val isSnoozing = display.snoozeTriggerAtMillis != null
    val isActive = alarm.enabled || isSnoozing
    val contentAlpha = if (isActive) 1f else 0.52f

    Card(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isSnoozing) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onTapTime,
                            color = Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = alarm.formattedTime(),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontSize = if (alarm.second != 0) 32.sp else 36.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                                modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isActive) 0.78f else 0.4f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(bottom = 5.dp)
                        ) {
                            Text(
                                text = if (isSnoozing) "稍后提醒中" else alarm.repeatMode.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (alarm.label.isNotBlank()) {
                        Text(
                            text = alarm.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (alarm.repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS) {
                        Text(
                            text = alarm.repeatSummary(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
                        )
                    }
                }
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle
                )
            }

            if (isActive && next != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = next.countdownText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    next.holidayNote?.let { note ->
                        Text(
                            text = "· $note",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    isSnoozing -> {
                        TextButton(
                            onClick = onCancelSnooze,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "取消稍后提醒",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    alarm.enabled && alarm.repeatMode != AlarmRepeatMode.ONCE -> {
                        TextButton(
                            onClick = onToggleSkip,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (alarm.skipNextDateIso != null) "取消跳过" else "跳过下一次",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    else -> {
                        Spacer(Modifier.width(4.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("编辑", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("删除", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AlarmEditorSheet(
    initial: AlarmItem,
    previewNextTrigger: (AlarmItem) -> NextAlarmResult?,
    onSave: (AlarmItem) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )

    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var second by remember { mutableIntStateOf(initial.second) }
    var label by remember { mutableStateOf(initial.label) }
    var repeatMode by remember { mutableStateOf(initial.repeatMode) }
    var weekdaysMask by remember { mutableIntStateOf(initial.weekdaysMask) }
    var bigWeekAnchorEpochDay by remember { mutableLongStateOf(initial.bigWeekAnchorEpochDay) }
    var ringtoneUri by remember { mutableStateOf(initial.ringtoneUri) }
    var ringtoneTitle by remember { mutableStateOf(initial.ringtoneTitle) }
    var vibrate by remember { mutableStateOf(initial.vibrate) }
    var crescendo by remember { mutableStateOf(initial.crescendo) }
    var snoozeMinutes by remember { mutableIntStateOf(initial.snoozeMinutes) }

    var showTimeWheel by remember { mutableStateOf(false) }
    var showRingtonePicker by remember { mutableStateOf(false) }

    val draft = AlarmItem(
        id = initial.id,
        hour = hour,
        minute = minute,
        second = second,
        label = label.trim(),
        enabled = true,
        repeatMode = repeatMode,
        weekdaysMask = weekdaysMask,
        bigWeekAnchorEpochDay = bigWeekAnchorEpochDay,
        ringtoneUri = ringtoneUri,
        ringtoneTitle = ringtoneTitle,
        vibrate = vibrate,
        crescendo = crescendo,
        snoozeMinutes = snoozeMinutes,
        skipNextDateIso = null
    )
    val preview = remember(hour, minute, second, repeatMode, weekdaysMask, bigWeekAnchorEpochDay) {
        previewNextTrigger(draft)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.statusBarsPadding().padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initial.id == 0L) "新建闹钟" else "编辑闹钟",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // 点击数字弹出时·分·秒滚轮选择器
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { showTimeWheel = true },
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "%02d:%02d:%02d".format(hour, minute, second),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 40.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "点击数字滚动设置 时 · 分 · 秒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // 常用时间快捷胶囊（含「当前时间」方便测试与今日抢购）
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                val now = java.time.LocalTime.now()
                                hour = now.hour
                                minute = now.minute
                                second = now.second
                                repeatMode = AlarmRepeatMode.ONCE
                            },
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "当前时间",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        listOf(6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30).forEach { (h, m) ->
                            val selected = hour == h && minute == m && second == 0
                            Surface(
                                onClick = {
                                    hour = h
                                    minute = m
                                    second = 0
                                },
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "%02d:%02d".format(h, m),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    preview?.let { p ->
                        Text(
                            text = buildString {
                                append(p.countdownText)
                                p.holidayNote?.let { append(" · $it") }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("闹钟标签（可选）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // 重复规则
            Text("重复规则", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AlarmRepeatMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repeatMode == mode,
                        onClick = { repeatMode = mode },
                        label = { Text(mode.label) }
                    )
                }
            }

            // 自定义星期 7 天选择
            if (repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS) {
                val labels = listOf("一", "二", "三", "四", "五", "六", "日")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    labels.forEachIndexed { idx, txt ->
                        val bit = 1 shl idx
                        val active = (weekdaysMask and bit) != 0
                        Surface(
                            onClick = {
                                weekdaysMask = if (active) weekdaysMask and bit.inv() else weekdaysMask or bit
                            },
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = txt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // 大小周设定（本周为大周还是小周）
            if (repeatMode == AlarmRepeatMode.BIG_SMALL_WEEK) {
                val today = remember { LocalDate.now() }
                val thisWeekMonday = remember(today) { today.with(DayOfWeek.MONDAY).toEpochDay() }
                val nextWeekMonday = remember(today) { today.plusWeeks(1).with(DayOfWeek.MONDAY).toEpochDay() }
                val isThisWeekBig = remember(bigWeekAnchorEpochDay, thisWeekMonday) {
                    val anchorMonday = LocalDate.ofEpochDay(bigWeekAnchorEpochDay).with(DayOfWeek.MONDAY).toEpochDay()
                    (kotlin.math.abs(thisWeekMonday - anchorMonday) / 7L) % 2L == 0L
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isThisWeekBig,
                        onClick = { bigWeekAnchorEpochDay = thisWeekMonday },
                        label = { Text("本周大周（周六响）") }
                    )
                    FilterChip(
                        selected = !isThisWeekBig,
                        onClick = { bigWeekAnchorEpochDay = nextWeekMonday },
                        label = { Text("本周小周（周六休）") }
                    )
                }
            }

            // 铃声选择（App 内置铃声选择器 + 本地音频，彻底告别「总是」误锁）
            Surface(
                onClick = { showRingtonePicker = true },
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("闹钟铃声", style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = ringtoneTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 渐强铃声 + 震动开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("铃声渐强", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = crescendo, onCheckedChange = { crescendo = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("响铃震动", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = vibrate, onCheckedChange = { vibrate = it })
            }

            // 贪睡间隔
            Text("稍后提醒间隔", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlarmItem.SNOOZE_OPTIONS.forEach { min ->
                    FilterChip(
                        selected = snoozeMinutes == min,
                        onClick = { snoozeMinutes = min },
                        label = { Text("${min} 分钟") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = { onSave(draft) },
                    enabled = repeatMode != AlarmRepeatMode.CUSTOM_WEEKDAYS || weekdaysMask != 0,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("保存闹钟")
                }
            }
        }
    }

    if (showTimeWheel) {
        AlarmTimeWheelPickerDialog(
            initialHour = hour,
            initialMinute = minute,
            initialSecond = second,
            onDismiss = { showTimeWheel = false },
            onConfirm = { h, m, s ->
                hour = h
                minute = m
                second = s
                showTimeWheel = false
            }
        )
    }

    if (showRingtonePicker) {
        AlarmRingtonePickerDialog(
            currentUri = ringtoneUri,
            currentTitle = ringtoneTitle,
            onDismiss = { showRingtonePicker = false },
            onConfirm = { uri, title ->
                ringtoneUri = uri
                ringtoneTitle = title
                showRingtonePicker = false
            }
        )
    }
}

private const val PREF_ALARM_PERM = "alarm_permission_prefs"
private const val KEY_AUTOSTART_CONFIRMED = "autostart_confirmed"

@Composable
private fun PermissionGuideRow(
    label: String,
    onEnable: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Surface(
            onClick = onEnable,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = "开启",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

private fun isIgnoringBatteryOptimizations(context: android.content.Context): Boolean {
    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
    return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
}

private fun needsOemAutoStartPermission(): Boolean {
    val brand = "${android.os.Build.MANUFACTURER} ${android.os.Build.BRAND}".lowercase()
    return listOf("xiaomi", "redmi", "poco", "oppo", "oneplus", "realme", "vivo", "iqoo", "huawei", "honor", "meizu")
        .any { brand.contains(it) }
}

private fun isAutoStartConfirmed(context: android.content.Context): Boolean {
    return context.getSharedPreferences(PREF_ALARM_PERM, android.content.Context.MODE_PRIVATE)
        .getBoolean(KEY_AUTOSTART_CONFIRMED, false)
}

private fun markAutoStartConfirmed(context: android.content.Context) {
    context.getSharedPreferences(PREF_ALARM_PERM, android.content.Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_AUTOSTART_CONFIRMED, true)
        .apply()
}

private fun requestIgnoreBatteryOptimizations(context: android.content.Context) {
    val opened = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }.isSuccess
    if (!opened) {
        val openedList = runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.isSuccess
        if (!openedList) {
            openAppDetailsSettings(context)
        }
    }
}

/**
 * 后台按手机品牌智能匹配国产 ROM 自启动管理页一键直达，失败自动兜底跳转应用详情页。
 */
private fun openOemAutoStartSettings(context: android.content.Context) {
    val brand = "${android.os.Build.MANUFACTURER} ${android.os.Build.BRAND}".lowercase()
    val candidates: List<Pair<String, String>> = when {
        brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity"
        )
        brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme") -> listOf(
            "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity"
        )
        brand.contains("vivo") || brand.contains("iqoo") -> listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
        )
        brand.contains("huawei") || brand.contains("honor") -> listOf(
            "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity"
        )
        brand.contains("meizu") -> listOf(
            "com.meizu.safe" to "com.meizu.safe.security.SHOW_APPSEC"
        )
        else -> emptyList()
    }

    for ((pkg, cls) in candidates) {
        val launched = runCatching {
            val intent = Intent().apply {
                component = android.content.ComponentName(pkg, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (pkg == "com.meizu.safe") {
                    putExtra("packageName", context.packageName)
                }
            }
            context.startActivity(intent)
        }.isSuccess
        if (launched) return
    }
    openAppDetailsSettings(context)
}

private val NEXT_ALARM_DATE_HM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm")
private val NEXT_ALARM_DATE_HMS_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm:ss")

private fun openAppDetailsSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }
}

private fun canUseFullScreenAlarmIntent(context: android.content.Context): Boolean {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
    val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
    return nm?.canUseFullScreenIntent() ?: true
}

private fun openFullScreenIntentSettings(context: android.content.Context) {
    val primaryIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    }
    runCatching { context.startActivity(primaryIntent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            )
        }.onFailure {
            openAppDetailsSettings(context)
        }
    }
}
