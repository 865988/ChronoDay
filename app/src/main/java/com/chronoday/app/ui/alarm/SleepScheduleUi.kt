package com.chronoday.app.ui.alarm

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chronoday.app.domain.model.AlarmRepeatMode
import com.chronoday.app.domain.model.SleepSchedule
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

private val BedtimeAccent = Color(0xFF6C63FF)
private val WakeAccent = Color(0xFFF59E0B)

/**
 * 闹钟页顶部的「作息」卡片：
 * - 上半区：作息标题 + 睡眠时长/周期 + 设置入口 + 起床响铃开关；
 * - 下半区：左右并列「就寝时间」与「起床时间」，点按数字直接唤起时分滚轮快速调整。
 */
@Composable
fun SleepScheduleCard(
    display: SleepScheduleDisplay,
    onToggleWakeAlarm: (Boolean) -> Unit,
    onEditBedtime: () -> Unit,
    onEditWakeTime: () -> Unit,
    onOpenSettings: () -> Unit,
    onCancelSnooze: () -> Unit,
    onToggleSkipNext: () -> Unit
) {
    val schedule = display.schedule
    val isActive = schedule.enabled || display.wakeSnoozeTriggerAtMillis != null
    val wakeSwitchChecked = schedule.enabled && schedule.wakeAlarmEnabled
    val isSnoozing = display.wakeSnoozeTriggerAtMillis != null

    Card(
        onClick = onOpenSettings,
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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            // 顶部栏：标题 + 起床响铃开关 + 设置按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "作息",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isActive) 0.7f else 0.35f)
                        ) {
                            Text(
                                text = "${schedule.repeatSummary()} · ${schedule.sleepDurationText()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val subText = when {
                        isSnoozing -> display.nextWakeTrigger?.holidayNote ?: "稍后提醒中"
                        !schedule.enabled -> "点击开启就寝提醒与起床闹铃"
                        wakeSwitchChecked -> display.nextWakeTrigger?.countdownText ?: "起床响铃已开启"
                        else -> "仅开启就寝提醒"
                    }
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "作息设置",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Switch(
                        checked = wakeSwitchChecked,
                        onCheckedChange = onToggleWakeAlarm
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
            Spacer(Modifier.height(12.dp))

            // 下半区：左右并列「就寝时间」与「起床时间」
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左：就寝时间
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onEditBedtime)
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightsStay,
                            contentDescription = null,
                            tint = BedtimeAccent.copy(alpha = if (isActive) 1f else 0.55f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "就寝时间",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = schedule.formattedBedtime(),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    )
                    Spacer(Modifier.height(2.dp))
                    val bedtimeHint = if (!schedule.enabled || schedule.bedtimeRemindMinutesBefore < 0) {
                        "提醒已关闭"
                    } else {
                        val nextTime = display.nextBedtimeReminder?.format(BEDTIME_HM_FORMATTER)
                        if (nextTime != null) "${schedule.bedtimeRemindLabel()} ($nextTime)" else schedule.bedtimeRemindLabel()
                    }
                    Text(
                        text = bedtimeHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 中央竖分隔线
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(52.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                )

                // 右：起床时间
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onEditWakeTime)
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = WakeAccent.copy(alpha = if (wakeSwitchChecked || isSnoozing) 1f else 0.5f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "起床时间",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = schedule.formattedWakeTime(),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (wakeSwitchChecked || isSnoozing) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        }
                    )
                    Spacer(Modifier.height(2.dp))
                    val wakeHint = when {
                        isSnoozing -> "稍后提醒中"
                        !schedule.enabled || !schedule.wakeAlarmEnabled -> "起床响铃已关"
                        else -> schedule.ringtoneTitle
                    }
                    Text(
                        text = wakeHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSnoozing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isSnoozing) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onCancelSnooze)
                ) {
                    Text(
                        text = "取消稍后提醒",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            } else if (schedule.enabled) {
                Spacer(Modifier.height(10.dp))
                val isSkipped = schedule.skipNextWakeDateIso != null
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSkipped) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleSkipNext)
                ) {
                    Text(
                        text = if (isSkipped) "已跳过下次 · 点此恢复" else "跳过下次",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSkipped) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * 作息设置底部面板：
 * - 完全不透明且禁止下滑关闭（防止滚动时误触退出），仅支持点按右上角关闭或「保存作息」；
 * - 支持作息管理总开关、起床响铃、就寝/起床时间、就寝提醒提前量 + 测试提醒、起床铃声、响铃振动、睡眠勿扰与重复周期。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepScheduleSettingsSheet(
    initialSchedule: SleepSchedule,
    onDismiss: () -> Unit,
    onSave: (SleepSchedule) -> Unit,
    onTestBedtimeReminder: (SleepSchedule) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden }
    )
    var enabled by remember(initialSchedule) { mutableStateOf(initialSchedule.enabled) }
    var wakeAlarmEnabled by remember(initialSchedule) { mutableStateOf(initialSchedule.wakeAlarmEnabled) }
    var bedtimeHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule.bedtimeHour) }
    var bedtimeMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule.bedtimeMinute) }
    var wakeHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule.wakeHour) }
    var wakeMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule.wakeMinute) }
    var remindBefore by remember(initialSchedule) { mutableIntStateOf(initialSchedule.bedtimeRemindMinutesBefore) }
    var repeatMode by remember(initialSchedule) { mutableStateOf(initialSchedule.repeatMode) }
    var weekdaysMask by remember(initialSchedule) { mutableIntStateOf(initialSchedule.weekdaysMask) }
    var ringtoneUri by remember(initialSchedule) { mutableStateOf(initialSchedule.ringtoneUri) }
    var ringtoneTitle by remember(initialSchedule) { mutableStateOf(initialSchedule.ringtoneTitle) }
    var vibrate by remember(initialSchedule) { mutableStateOf(initialSchedule.vibrate) }
    var sleepDndEnabled by remember(initialSchedule) { mutableStateOf(initialSchedule.sleepDndEnabled) }
    var sleepDndMode by remember(initialSchedule) { mutableStateOf(initialSchedule.sleepDndMode) }
    var restDayDndStartHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule.restDayDndStartHour) }
    var restDayDndStartMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule.restDayDndStartMinute) }
    var restDayDndEndHour by remember(initialSchedule) { mutableIntStateOf(initialSchedule.restDayDndEndHour) }
    var restDayDndEndMinute by remember(initialSchedule) { mutableIntStateOf(initialSchedule.restDayDndEndMinute) }
    var dndAccessGranted by remember {
        mutableStateOf(
            (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager)
                ?.isNotificationPolicyAccessGranted == true
        )
    }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                val granted = nm?.isNotificationPolicyAccessGranted == true
                if (granted && !dndAccessGranted) {
                    sleepDndEnabled = true
                }
                dndAccessGranted = granted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var pickingBedtime by remember { mutableStateOf(false) }
    var pickingWakeTime by remember { mutableStateOf(false) }
    var pickingRestDndStart by remember { mutableStateOf(false) }
    var pickingRestDndEnd by remember { mutableStateOf(false) }
    var showRemindDialog by remember { mutableStateOf(false) }
    var showRingtonePicker by remember { mutableStateOf(false) }

    val draft = remember(
        enabled, wakeAlarmEnabled, bedtimeHour, bedtimeMinute, wakeHour, wakeMinute,
        remindBefore, repeatMode, weekdaysMask, ringtoneUri, ringtoneTitle, vibrate,
        sleepDndEnabled, sleepDndMode, restDayDndStartHour, restDayDndStartMinute,
        restDayDndEndHour, restDayDndEndMinute, dndAccessGranted
    ) {
        initialSchedule.copy(
            enabled = enabled,
            wakeAlarmEnabled = wakeAlarmEnabled,
            bedtimeHour = bedtimeHour,
            bedtimeMinute = bedtimeMinute,
            wakeHour = wakeHour,
            wakeMinute = wakeMinute,
            bedtimeRemindMinutesBefore = remindBefore,
            repeatMode = repeatMode,
            weekdaysMask = weekdaysMask,
            ringtoneUri = ringtoneUri,
            ringtoneTitle = ringtoneTitle,
            vibrate = vibrate,
            sleepDndEnabled = sleepDndEnabled && dndAccessGranted,
            sleepDndMode = sleepDndMode,
            restDayDndStartHour = restDayDndStartHour,
            restDayDndStartMinute = restDayDndStartMinute,
            restDayDndEndHour = restDayDndEndHour,
            restDayDndEndMinute = restDayDndEndMinute
        )
    }

    val opaqueSheetColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    val opaqueCardColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        modifier = Modifier.statusBarsPadding(),
        containerColor = opaqueSheetColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(opaqueSheetColor)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题栏
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "作息设置",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // 卡片 1：作息管理总开关 + 起床响铃开关
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = opaqueCardColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "作息管理",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "按时提醒就寝，响铃唤醒起床",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "起床响铃",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "关闭后仅发送就寝提醒",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = wakeAlarmEnabled,
                            onCheckedChange = {
                                wakeAlarmEnabled = it
                                if (it && !enabled) enabled = true
                            }
                        )
                    }
                }
            }

            // 卡片 2：就寝与起床时间
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = opaqueCardColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { pickingBedtime = true }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NightsStay,
                                    contentDescription = null,
                                    tint = BedtimeAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text("就寝时间", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = draft.formattedBedtime(),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(46.dp)
                                .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { pickingWakeTime = true }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WbSunny,
                                    contentDescription = null,
                                    tint = WakeAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text("起床时间", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = draft.formattedWakeTime(),
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "预计睡眠 ${draft.sleepDurationText()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }

            // 卡片 3：就寝提醒（+测试提醒）、起床铃声、响铃振动、睡眠勿扰
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = opaqueCardColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    // 就寝提醒 + 测试提醒
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showRemindDialog = true }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "就寝提醒",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onTestBedtimeReminder(draft) }
                            ) {
                                Text(
                                    text = "测试",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = draft.bedtimeRemindLabel(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                    // 起床铃声
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showRingtonePicker = true }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "起床铃声",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp)
                        ) {
                            Text(
                                text = ringtoneTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                    // 响铃时振动
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "响铃时振动",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                    // 睡眠勿扰
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "睡眠勿扰",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (dndAccessGranted) {
                                    "就寝自动进入勿扰，起床自动退出"
                                } else {
                                    "需授予系统勿扰权限后生效"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = sleepDndEnabled && dndAccessGranted,
                            onCheckedChange = { checked ->
                                if (checked && !dndAccessGranted) {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                        )
                                    }
                                } else {
                                    sleepDndEnabled = checked
                                }
                            }
                        )
                    }

                    if (sleepDndEnabled && dndAccessGranted) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "勿扰生效模式",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                com.chronoday.app.domain.model.SleepDndMode.entries.forEach { mode ->
                                    val selected = sleepDndMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        },
                                        border = if (selected) {
                                            BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { sleepDndMode = mode }
                                    ) {
                                        Text(
                                            text = mode.displayName,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        val modeHint = when (sleepDndMode) {
                            com.chronoday.app.domain.model.SleepDndMode.FOLLOW_SCHEDULE ->
                                "仅在作息周期日自动进出勿扰，周末与休息日不生效"
                            com.chronoday.app.domain.model.SleepDndMode.DAILY_SAME ->
                                "每天 ${draft.formattedBedtime()} ~ ${draft.formattedWakeTime()} 自动进出勿扰，周末/节假日不响闹钟"
                            com.chronoday.app.domain.model.SleepDndMode.REST_DAY_CUSTOM ->
                                "工作日 ${draft.formattedBedtime()} ~ ${draft.formattedWakeTime()}，休息日/跳过闹钟时按下方时段静音"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = modeHint,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }

                        if (sleepDndMode == com.chronoday.app.domain.model.SleepDndMode.REST_DAY_CUSTOM) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.26f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "休息日（周末/节假日）勿扰时段",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "不响闹钟",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { pickingRestDndStart = true }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "进入勿扰",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = draft.formattedRestDayDndStart(),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                        Text(
                                            text = "→",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { pickingRestDndEnd = true }
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            ) {
                                                Text(
                                                    text = "退出勿扰",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = draft.formattedRestDayDndEnd(),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }

            // 卡片 4：重复周期
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = opaqueCardColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "重复周期",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SleepSchedule.SUPPORTED_REPEAT_MODES.forEach { mode ->
                            FilterChip(
                                selected = repeatMode == mode,
                                onClick = { repeatMode = mode },
                                label = { Text(mode.shortLabel) },
                                shape = RoundedCornerShape(999.dp)
                            )
                        }
                    }

                    if (repeatMode == AlarmRepeatMode.CUSTOM_WEEKDAYS) {
                        val dayLabels = listOf(
                            DayOfWeek.MONDAY to "一",
                            DayOfWeek.TUESDAY to "二",
                            DayOfWeek.WEDNESDAY to "三",
                            DayOfWeek.THURSDAY to "四",
                            DayOfWeek.FRIDAY to "五",
                            DayOfWeek.SATURDAY to "六",
                            DayOfWeek.SUNDAY to "日"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            dayLabels.forEach { (dow, text) ->
                                val bit = 1 shl (dow.value - 1)
                                val selected = (weekdaysMask and bit) != 0
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            weekdaysMask = if (selected) weekdaysMask and bit.inv() else weekdaysMask or bit
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = text,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 保存按钮
            Button(
                onClick = { onSave(draft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("保存作息", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (pickingBedtime) {
        AlarmTimeWheelPickerDialog(
            initialHour = bedtimeHour,
            initialMinute = bedtimeMinute,
            title = "设置就寝时间",
            showSeconds = false,
            onDismiss = { pickingBedtime = false },
            onConfirm = { h, m, _ ->
                bedtimeHour = h
                bedtimeMinute = m
                pickingBedtime = false
            }
        )
    }

    if (pickingWakeTime) {
        AlarmTimeWheelPickerDialog(
            initialHour = wakeHour,
            initialMinute = wakeMinute,
            title = "设置起床时间",
            showSeconds = false,
            onDismiss = { pickingWakeTime = false },
            onConfirm = { h, m, _ ->
                wakeHour = h
                wakeMinute = m
                pickingWakeTime = false
            }
        )
    }

    if (pickingRestDndStart) {
        AlarmTimeWheelPickerDialog(
            initialHour = restDayDndStartHour,
            initialMinute = restDayDndStartMinute,
            title = "休息日进入勿扰时间",
            showSeconds = false,
            onDismiss = { pickingRestDndStart = false },
            onConfirm = { h, m, _ ->
                restDayDndStartHour = h
                restDayDndStartMinute = m
                pickingRestDndStart = false
            }
        )
    }

    if (pickingRestDndEnd) {
        AlarmTimeWheelPickerDialog(
            initialHour = restDayDndEndHour,
            initialMinute = restDayDndEndMinute,
            title = "休息日退出勿扰时间",
            showSeconds = false,
            onDismiss = { pickingRestDndEnd = false },
            onConfirm = { h, m, _ ->
                restDayDndEndHour = h
                restDayDndEndMinute = m
                pickingRestDndEnd = false
            }
        )
    }

    if (showRemindDialog) {
        AlertDialog(
            onDismissRequest = { showRemindDialog = false },
            title = { Text("就寝提醒") },
            text = {
                Column {
                    SleepSchedule.REMIND_BEFORE_OPTIONS.forEach { minutes ->
                        val label = when (minutes) {
                            SleepSchedule.REMIND_OFF -> "关闭"
                            0 -> "准时提醒"
                            60 -> "提前1小时"
                            else -> "提前${minutes}分钟"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    remindBefore = minutes
                                    showRemindDialog = false
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = remindBefore == minutes,
                                onClick = {
                                    remindBefore = minutes
                                    showRemindDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(text = label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRemindDialog = false }) {
                    Text("取消")
                }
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

private val BEDTIME_HM_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
