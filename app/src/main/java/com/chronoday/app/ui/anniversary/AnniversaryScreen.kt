package com.chronoday.app.ui.anniversary

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.chronoday.app.ui.components.draggedItemVisual
import com.chronoday.app.ui.components.longPressDragReorder
import com.chronoday.app.ui.components.rememberLongPressDragReorderState
import com.chronoday.app.ui.components.TopBarAddButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Widgets
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.AnniversaryCategory
import com.chronoday.app.domain.model.AnniversaryComputed
import com.chronoday.app.domain.model.AnniversaryMode
import com.chronoday.app.domain.model.DisplayFormat
import com.chronoday.app.domain.model.RepeatType
import com.chronoday.app.ui.theme.AnniversaryColorPresets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnniversaryScreen(
    viewModel: AnniversaryViewModel,
    lunarEngine: LunarCalendarEngine,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<Anniversary?>(null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val showToast: (String) -> Unit = { msg ->
        scope.launch {
            toastMessage = null
            kotlinx.coroutines.delay(16L)
            toastMessage = msg
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("纪念日与倒计时", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    TopBarAddButton(
                        contentDescription = "添加纪念日",
                        onClick = { viewModel.openNewEditor() }
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = "设置"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        val listState = rememberLazyListState()
        val dragState = rememberLongPressDragReorderState<AnniversaryComputed>(listState)
        val displayItems = dragState.workingItems ?: state.filteredItems

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .longPressDragReorder(
                    state = dragState,
                    items = displayItems,
                    keyOf = { it.anniversary.id },
                    groupOf = { it.anniversary.isPinned },
                    onCommitOrder = viewModel::reorderAnniversaries
                ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 分类与模式筛选条
            item(key = "anniv_filter_bar") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AnniversaryFilter.entries) { filter ->
                        FilterChip(
                            selected = state.selectedFilter == filter,
                            onClick = { viewModel.selectFilter(filter) },
                            label = { Text(filter.label) }
                        )
                    }
                }
            }

            if (displayItems.isEmpty()) {
                item(key = "anniv_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("还没有相关纪念日", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "点击右下角「+」添加纪念日",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayItems, key = { it.anniversary.id }) { computed ->
                    val isDragging = dragState.draggedKey == computed.anniversary.id
                    Box(
                        modifier = Modifier
                            .then(if (isDragging) Modifier else Modifier.animateItem())
                            .draggedItemVisual(isDragging, dragState.dragOffsetY)
                    ) {
                        AnniversaryItemCard(
                            computed = computed,
                            onPinToWidget = {
                                val ok = com.chronoday.app.widget.AnniversaryWidgetBindings
                                    .requestPinForAnniversary(context, computed.anniversary.id)
                                showToast(
                                    if (ok) "已将「${computed.anniversary.title}」发送到桌面小组件"
                                    else "桌面暂未响应，可在桌面长按 → 添加小部件手动添加"
                                )
                            },
                            onTogglePin = { viewModel.togglePinned(computed.anniversary) },
                            onToggleFormat = { viewModel.toggleDisplayFormat(computed.anniversary) },
                            onEdit = { viewModel.openEditEditor(computed.anniversary) },
                            onDelete = { pendingDelete = computed.anniversary }
                        )
                    }
                }
            }

            item(key = "anniv_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    com.chronoday.app.ui.components.TopFloatingToast(
        message = toastMessage,
        onDismiss = { toastMessage = null },
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("确认删除纪念日？") },
            text = { Text("确定要删除「${target.title}」吗？删除后无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAnniversary(target.id)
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

    val editingTarget = state.editingAnniversary
    if (state.isEditorOpen && editingTarget != null) {
        AnniversaryEditorSheet(
            initial = editingTarget,
            defaultReminderHour = state.defaultReminderHour,
            defaultReminderMinute = state.defaultReminderMinute,
            lunarEngine = lunarEngine,
            onSave = viewModel::saveAnniversary,
            onDismiss = viewModel::closeEditor
        )
    }
}

@Composable
private fun AnniversaryItemCard(
    computed: AnniversaryComputed,
    onPinToWidget: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFormat: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val item = computed.anniversary
    val accent = Color(item.colorHex)

    Card(
        onClick = onToggleFormat,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = item.mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (item.repeatType != RepeatType.NONE) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = item.repeatType.label,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (item.reminderEnabled) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = "已开启提醒",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Row {
                    IconButton(onClick = onPinToWidget, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Widgets,
                            contentDescription = "添加到桌面小组件",
                            tint = accent,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                val intent = com.chronoday.app.domain.anniversary.AnniversaryPosterHelper
                                    .buildSharePosterIntent(context, computed)
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "分享纪念日海报",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                val intent = com.chronoday.app.domain.anniversary.SystemCalendarHelper
                                    .buildInsertCalendarEventIntent(computed)
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Rounded.EventAvailable,
                            contentDescription = "写入系统日历提醒",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "置顶",
                            tint = if (item.isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "编辑",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = computed.dateDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    computed.milestoneHint?.let { hint ->
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            color = Color(0xFFFEF3C7),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "✦ $hint",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (item.note.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = item.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = computed.prefixLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = computed.primaryDisplayText,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.SwapHoriz,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = computed.secondaryDisplayText,
                            style = MaterialTheme.typography.labelSmall,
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
private fun AnniversaryEditorSheet(
    initial: Anniversary,
    defaultReminderHour: Int,
    defaultReminderMinute: Int,
    lunarEngine: LunarCalendarEngine,
    onSave: (Anniversary) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden }
    )
    val initialDate = runCatching { LocalDate.parse(initial.targetDateIso) }.getOrElse { LocalDate.now() }
    val initialLunar = lunarEngine.solarToLunarParts(initialDate)

    var title by remember { mutableStateOf(initial.title) }
    var note by remember { mutableStateOf(initial.note) }
    var mode by remember { mutableStateOf(initial.mode) }
    var isLunar by remember { mutableStateOf(initial.isLunar) }
    var solarDate by remember { mutableStateOf(initialDate) }
    var lunarYear by remember { mutableIntStateOf(initial.lunarYear ?: initialLunar.year) }
    var lunarMonth by remember { mutableIntStateOf(initial.lunarMonth ?: initialLunar.month) }
    var lunarDay by remember { mutableIntStateOf(initial.lunarDay ?: initialLunar.day) }
    var isLeapMonth by remember { mutableStateOf(initial.isLeapMonth) }
    var repeatType by remember { mutableStateOf(initial.repeatType) }
    var displayFormat by remember { mutableStateOf(initial.displayFormat) }
    var isPinned by remember { mutableStateOf(initial.isPinned) }
    var colorHex by remember { mutableLongStateOf(initial.colorHex) }
    var syncToSystemCalendar by remember { mutableStateOf(false) }
    var reminderEnabled by remember { mutableStateOf(initial.reminderEnabled) }
    var reminderDaysBefore by remember { mutableIntStateOf(initial.reminderDaysBefore) }
    var reminderHour by remember { mutableStateOf(initial.reminderHour) }
    var reminderMinute by remember { mutableStateOf(initial.reminderMinute) }

    var showSolarDatePicker by remember { mutableStateOf(false) }
    var showReminderTimePicker by remember { mutableStateOf(false) }
    val selectedSolarDayInfo = remember(solarDate) { lunarEngine.getDayInfo(solarDate) }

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
                .fillMaxHeight()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initial.id == 0L) "新建纪念日" else "编辑纪念日",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.Close,
                        contentDescription = "关闭"
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("标题") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            // 倒数日 / 正数日切换
            Text("计时模式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnniversaryMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = {
                            Text(if (m == AnniversaryMode.COUNTDOWN) "倒数日" else "正数日")
                        }
                    )
                }
            }

            // 公历 / 农历日期切换
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("使用农历日期", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = isLunar, onCheckedChange = { isLunar = it })
            }

            if (!isLunar) {
                val holidayHint = when (selectedSolarDayInfo.holidayBadge) {
                    com.chronoday.app.domain.model.HolidayBadge.REST -> " · ${selectedSolarDayInfo.holidayName ?: ""}休"
                    com.chronoday.app.domain.model.HolidayBadge.WORK -> " · 调休班"
                    com.chronoday.app.domain.model.HolidayBadge.NONE -> ""
                }
                OutlinedButton(
                    onClick = { showSolarDatePicker = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "${solarDate.year}年${solarDate.monthValue}月${solarDate.dayOfMonth}日（农历${selectedSolarDayInfo.lunarMonthDayText}$holidayHint）",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "农历：$lunarYear 年 ${lunarEngine.formatLunarMonthDay(lunarMonth, lunarDay, isLeapMonth)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("年份")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { lunarYear = (lunarYear - 1).coerceAtLeast(1901) }) { Text("-") }
                                Text("$lunarYear")
                                TextButton(onClick = { lunarYear = (lunarYear + 1).coerceAtMost(2099) }) { Text("+") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("农历月")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { lunarMonth = if (lunarMonth <= 1) 12 else lunarMonth - 1 }) { Text("-") }
                                Text("${lunarMonth}月")
                                TextButton(onClick = { lunarMonth = if (lunarMonth >= 12) 1 else lunarMonth + 1 }) { Text("+") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("农历日")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { lunarDay = if (lunarDay <= 1) 30 else lunarDay - 1 }) { Text("-") }
                                Text("${lunarDay}日")
                                TextButton(onClick = { lunarDay = if (lunarDay >= 30) 1 else lunarDay + 1 }) { Text("+") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("闰月", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = isLeapMonth, onCheckedChange = { isLeapMonth = it })
                        }
                    }
                }
            }

            // 重复周期（仅倒数日展示）
            if (mode == AnniversaryMode.COUNTDOWN) {
                Text("重复周期", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RepeatType.entries.forEach { rt ->
                        FilterChip(
                            selected = repeatType == rt,
                            onClick = { repeatType = rt },
                            label = { Text(rt.label) }
                        )
                    }
                }
            }

            // 显示格式
            Text("天数显示格式", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DisplayFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = displayFormat == fmt,
                        onClick = { displayFormat = fmt },
                        label = { Text(fmt.label) }
                    )
                }
            }

            // 卡片配色
            Text("卡片主题色", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnniversaryColorPresets.forEach { hex ->
                    val selected = colorHex == hex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .then(
                                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                else Modifier
                            )
                            .clickable { colorHex = hex }
                    )
                }
            }

            // 置顶与提醒开关
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("置顶", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = isPinned, onCheckedChange = { isPinned = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("写入系统日历提醒", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = syncToSystemCalendar, onCheckedChange = { syncToSystemCalendar = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("开启本地通知提醒", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
            }

            if (reminderEnabled) {
                val options = listOf(0 to "当天", 1 to "提前1天", 3 to "提前3天", 7 to "提前7天")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (days, label) ->
                        FilterChip(
                            selected = reminderDaysBefore == days,
                            onClick = { reminderDaysBefore = days },
                            label = { Text(label) }
                        )
                    }
                }

                val hasCustomTime = reminderHour != null && reminderMinute != null
                val displayTimeText = if (hasCustomTime) {
                    "%02d:%02d（已自定义）".format(reminderHour, reminderMinute)
                } else {
                    "跟随全局默认（%02d:%02d）".format(defaultReminderHour, defaultReminderMinute)
                }
                Surface(
                    onClick = { showReminderTimePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("提醒时间", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = displayTimeText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasCustomTime) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hasCustomTime) {
                            TextButton(
                                onClick = {
                                    reminderHour = null
                                    reminderMinute = null
                                }
                            ) {
                                Text("跟随默认")
                            }
                        } else {
                            Text(
                                text = "自定义",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("备注（可选）") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isNotEmpty()) {
                        val savedItem = initial.copy(
                            title = trimmedTitle,
                            note = note.trim(),
                            targetDateIso = solarDate.toString(),
                            isLunar = isLunar,
                            lunarYear = if (isLunar) lunarYear else null,
                            lunarMonth = if (isLunar) lunarMonth else null,
                            lunarDay = if (isLunar) lunarDay else null,
                            isLeapMonth = if (isLunar) isLeapMonth else false,
                            mode = mode,
                            repeatType = if (mode == AnniversaryMode.COUNTUP) RepeatType.NONE else repeatType,
                            category = initial.category,
                            displayFormat = displayFormat,
                            isPinned = isPinned,
                            colorHex = colorHex,
                            reminderEnabled = reminderEnabled,
                            reminderDaysBefore = reminderDaysBefore,
                            reminderHour = if (reminderEnabled) reminderHour else null,
                            reminderMinute = if (reminderEnabled) reminderMinute else null
                        )
                        onSave(savedItem)
                        if (syncToSystemCalendar) {
                            runCatching {
                                val computed = com.chronoday.app.domain.anniversary.AnniversaryCalculator(lunarEngine)
                                    .compute(savedItem, LocalDate.now())
                                val intent = com.chronoday.app.domain.anniversary.SystemCalendarHelper
                                    .buildInsertCalendarEventIntent(computed)
                                context.startActivity(intent)
                            }
                        }
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("保存纪念日", modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }

    if (showSolarDatePicker) {
        com.chronoday.app.ui.components.LunarDatePickerDialog(
            initialDate = solarDate,
            lunarEngine = lunarEngine,
            onConfirm = { picked ->
                solarDate = picked
                val lp = lunarEngine.solarToLunarParts(picked)
                lunarYear = lp.year
                lunarMonth = lp.month
                lunarDay = lp.day
                isLeapMonth = lp.isLeapMonth
                showSolarDatePicker = false
            },
            onDismiss = { showSolarDatePicker = false }
        )
    }

    if (showReminderTimePicker) {
        com.chronoday.app.ui.alarm.AlarmTimeWheelPickerDialog(
            initialHour = reminderHour ?: defaultReminderHour,
            initialMinute = reminderMinute ?: defaultReminderMinute,
            title = "设置纪念日提醒时间",
            showSeconds = false,
            onDismiss = { showReminderTimePicker = false },
            onConfirm = { h, m, _ ->
                reminderHour = h
                reminderMinute = m
                showReminderTimePicker = false
            }
        )
    }
}
