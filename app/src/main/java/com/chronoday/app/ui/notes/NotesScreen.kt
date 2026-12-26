package com.chronoday.app.ui.notes

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.ui.theme.AnniversaryColorPresets
import com.chronoday.app.domain.model.NoteChecklistItem
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteReminderTime
import com.chronoday.app.domain.model.NoteReminderType
import com.chronoday.app.ui.alarm.AlarmTimeWheelPickerDialog
import com.chronoday.app.ui.components.LunarDatePickerDialog
import com.chronoday.app.ui.components.TopBarAddButton
import com.chronoday.app.ui.components.draggedItemVisual
import com.chronoday.app.ui.components.longPressDragReorder
import com.chronoday.app.ui.components.rememberLongPressDragReorderState
import com.chronoday.app.worker.NoteChecklistResetStore
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    viewModel: NotesViewModel,
    lunarEngine: LunarCalendarEngine,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSearchBar by remember { mutableStateOf(false) }
    var pendingDeleteNote by remember { mutableStateOf<NoteItem?>(null) }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("记事本", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) viewModel.onSearchQueryChange("")
                        }
                    ) {
                        Icon(
                            if (showSearchBar) Icons.Outlined.Close else Icons.Outlined.Search,
                            contentDescription = "搜索记事"
                        )
                    }
                    TopBarAddButton(
                        contentDescription = "新建记事",
                        onClick = viewModel::openBlankEditor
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        val listState = rememberLazyListState()
        val dragState = rememberLongPressDragReorderState<NoteItem>(listState)
        val displayNotes = dragState.workingItems ?: state.filteredNotes

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .longPressDragReorder(
                    state = dragState,
                    items = displayNotes,
                    keyOf = { it.id },
                    groupOf = { it.isPinned },
                    onCommitOrder = viewModel::reorderNotes
                ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showSearchBar) {
                item(key = "notes_search_bar") {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChange,
                        placeholder = { Text("搜索标题、正文或待办项...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }

            if (displayNotes.isEmpty()) {
                item(key = "notes_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.EditNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("还没有记事", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "点击右上角 + 新建记事或待办清单，支持日/周/月/年周期与单条待办定时提醒",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayNotes, key = { it.id }) { note ->
                    val isDragging = dragState.draggedKey == note.id
                    Box(
                        modifier = Modifier
                            .then(if (isDragging) Modifier else Modifier.animateItem())
                            .draggedItemVisual(isDragging, dragState.dragOffsetY)
                    ) {
                        NoteGlassCard(
                            note = note,
                            onClick = { viewModel.openEditNote(note) },
                            onTogglePin = { viewModel.togglePin(note) },
                            onToggleCheck = { itemId -> viewModel.toggleChecklistItem(note, itemId) },
                            onResetChecks = { viewModel.resetChecklist(note) },
                            onDelete = { pendingDeleteNote = note }
                        )
                    }
                }
            }

            item(key = "notes_bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }

    state.editingNote?.let { draft ->
        NoteEditorSheet(
            initial = draft,
            lunarEngine = lunarEngine,
            onSave = { note, autoReset -> viewModel.saveNote(note, autoReset) },
            onDismiss = viewModel::closeEditor
        )
    }

    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("删除记事") },
            text = {
                val summary = target.checklist.firstOrNull()?.text
                    ?: target.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(18)
                Text(
                    if (!summary.isNullOrBlank()) "确定要删除「$summary」吗？"
                    else "确定要删除这条记事吗？"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteNote(target.id)
                        pendingDeleteNote = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun NoteGlassCard(
    note: NoteItem,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCheck: (String) -> Unit,
    onResetChecks: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(note.colorHex)
    val checkedCount = note.checklist.count { it.isChecked }
    val totalCount = note.checklist.size
    val hasActiveReminder = note.reminderType != NoteReminderType.NONE && note.hasAnyReminderTime()
    val badgeLabel = if (totalCount > 0) "待办 $checkedCount/$totalCount" else "随手记"

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (note.isPinned) 1.4.dp else 1.dp,
            color = if (note.isPinned) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (note.isPeriodic() && hasActiveReminder) {
                        Icon(
                            Icons.Rounded.Repeat,
                            contentDescription = note.reminderCycleLabel(),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    if (hasActiveReminder) {
                        Icon(
                            Icons.Rounded.NotificationsActive,
                            contentDescription = "已开启提醒",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "置顶",
                            tint = if (note.isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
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
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // 提醒摘要徽标（周期 + 整体时间 + 独立待办定时数）
            if (note.reminderType != NoteReminderType.NONE && note.hasAnyReminderTime()) {
                val cycle = note.reminderCycleLabel()
                val overallText = note.reminderTimes.takeIf { it.isNotEmpty() }
                    ?.joinToString(" / ") { it.formatted() }
                val timedTodoCount = note.checklist.count { it.hasReminderTime }
                val summaryParts = buildList {
                    if (cycle.isNotBlank()) add(cycle)
                    if (!overallText.isNullOrBlank()) add("整体 $overallText")
                    if (timedTodoCount > 0) add("${timedTodoCount}项待办定时")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = summaryParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 卡片内直接可勾选清单（字号对齐纪念日主正文 titleLarge）
            if (totalCount > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    note.checklist.take(5).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleCheck(item.id) }
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (item.isChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (item.isChecked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            item.formattedReminderTime()?.let { timeStr ->
                                Surface(
                                    color = accent.copy(alpha = if (item.isChecked) 0.08f else 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = timeStr,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (totalCount > 5) {
                        Text(
                            text = "还有 ${totalCount - 5} 项，点击展开全部...",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已完成 $checkedCount / $totalCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                        if (checkedCount > 0) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onResetChecks)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "重置勾选",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "重置勾选",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = if (totalCount == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    color = if (totalCount == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private sealed interface TimePickTarget {
    data object Overall : TimePickTarget
    data class ChecklistItem(val index: Int) : TimePickTarget
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    initial: NoteItem,
    lunarEngine: LunarCalendarEngine,
    onSave: (NoteItem, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val today = remember { LocalDate.now() }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden }
    )
    var content by remember(initial) { mutableStateOf(initial.content) }
    var colorHex by remember(initial) { mutableStateOf(initial.colorHex) }
    var isPinned by remember(initial) { mutableStateOf(initial.isPinned) }
    val checklist = remember(initial) { mutableStateListOf<NoteChecklistItem>().apply { addAll(initial.checklist) } }
    var newChecklistInput by remember { mutableStateOf("") }

    var reminderType by remember(initial) { mutableStateOf(initial.reminderType) }
    var overallTime by remember(initial) { mutableStateOf(initial.reminderTimes.firstOrNull()) }
    var reminderDate by remember(initial) {
        mutableStateOf(
            initial.reminderDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: today
        )
    }
    var weekdaysMask by remember(initial) {
        mutableIntStateOf(
            if (initial.reminderWeekdaysMask != 0) initial.reminderWeekdaysMask
            else (1 shl (today.dayOfWeek.value - 1))
        )
    }
    var dayOfMonth by remember(initial) {
        mutableIntStateOf(
            if (initial.id == 0L && initial.reminderType == NoteReminderType.NONE) today.dayOfMonth
            else initial.reminderDayOfMonth.coerceIn(1, 31)
        )
    }
    var yearlyMonth by remember(initial) {
        mutableIntStateOf(
            if (initial.id == 0L && initial.reminderType == NoteReminderType.NONE) today.monthValue
            else initial.reminderMonth.coerceIn(1, 12)
        )
    }

    var autoResetPeriodic by remember(initial) {
        mutableStateOf(
            if (initial.id > 0L) {
                NoteChecklistResetStore.isAutoResetEnabled(context, initial.id)
            } else {
                true
            }
        )
    }

    var editingChecklistIndex by remember { mutableStateOf<Int?>(null) }
    var editingChecklistText by remember { mutableStateOf("") }
    var timePickTarget by remember { mutableStateOf<TimePickTarget?>(null) }
    var showOnceDatePicker by remember { mutableStateOf(false) }
    var showYearlyDatePicker by remember { mutableStateOf(false) }
    var showMonthDayPicker by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureCycleActive() {
        if (reminderType == NoteReminderType.NONE) {
            reminderType = NoteReminderType.DAILY
        }
        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun buildCurrentNote(): NoteItem {
        val cleanedChecklist = if (reminderType == NoteReminderType.NONE) {
            checklist.map { it.copy(reminderHour = null, reminderMinute = null) }
        } else {
            checklist.toList()
        }
        val hasTimedTodos = cleanedChecklist.any { it.hasReminderTime }
        val cleanedOverall = if (reminderType == NoteReminderType.NONE || hasTimedTodos) {
            emptyList()
        } else {
            listOfNotNull(overallTime)
        }
        val hasAnyTime = cleanedOverall.isNotEmpty() || hasTimedTodos
        val finalType = if (hasAnyTime) reminderType else NoteReminderType.NONE
        return initial.copy(
            title = "",
            content = content.trim(),
            checklist = cleanedChecklist,
            colorHex = colorHex,
            isPinned = isPinned,
            reminderType = finalType,
            reminderTimes = cleanedOverall,
            reminderDateEpochDay = if (finalType == NoteReminderType.ONCE) reminderDate.toEpochDay() else null,
            reminderWeekdaysMask = if (finalType == NoteReminderType.WEEKLY) weekdaysMask else 0,
            reminderDayOfMonth = dayOfMonth.coerceIn(1, 31),
            reminderMonth = yearlyMonth.coerceIn(1, 12)
        )
    }

    val isPeriodicCycle = reminderType == NoteReminderType.DAILY ||
        reminderType == NoteReminderType.WEEKLY ||
        reminderType == NoteReminderType.MONTHLY ||
        reminderType == NoteReminderType.YEARLY

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .statusBarsPadding()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initial.id == 0L) "新建记事" else "编辑记事",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            // 莫兰迪色卡标记
            Text("色卡标记", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnniversaryColorPresets.forEach { hex ->
                    val selected = colorHex == hex
                    Box(
                        modifier = Modifier
                            .size(28.dp)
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

            // 待办事项区（每条均可单独设置或清除提醒时间）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "待办事项 (${checklist.size}) · 可单独设提醒时间",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (checklist.any { it.isChecked }) {
                    TextButton(onClick = {
                        for (i in checklist.indices) {
                            checklist[i] = checklist[i].copy(isChecked = false)
                        }
                    }) {
                        Text("全部重置")
                    }
                }
            }

            checklist.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { checklist[idx] = item.copy(isChecked = !item.isChecked) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            if (item.isChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = Color(colorHex),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                editingChecklistIndex = idx
                                editingChecklistText = item.text
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "编辑此项",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // 该待办的独立提醒时间胶囊（默认不设置，点击可设/改/清除）
                    val itemTimeStr = item.formattedReminderTime()
                    if (itemTimeStr != null) {
                        Surface(
                            onClick = { timePickTarget = TimePickTarget.ChecklistItem(idx) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(colorHex).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color(colorHex).copy(alpha = 0.42f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = itemTimeStr,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(colorHex)
                                )
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "清除此待办提醒",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            checklist[idx] = item.copy(reminderHour = null, reminderMinute = null)
                                        }
                                )
                            }
                        }
                    } else {
                        IconButton(
                            onClick = { timePickTarget = TimePickTarget.ChecklistItem(idx) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Rounded.AccessTime,
                                contentDescription = "为此待办设置提醒时间",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { checklist.removeAt(idx) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newChecklistInput,
                    onValueChange = { newChecklistInput = it },
                    placeholder = { Text("添加待办事项（如：早饭后吃药）") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = {
                        val trimmed = newChecklistInput.trim()
                        if (trimmed.isNotBlank()) {
                            checklist.add(NoteChecklistItem(text = trimmed))
                            newChecklistInput = ""
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("添加")
                }
            }

            // 自由正文备注
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("正文 / 备注说明") },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // 周期提醒设置（不提醒 / 单次 / 每天 / 每周 / 每月 / 每年）
            Text("提醒周期", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NoteReminderType.entries) { type ->
                    FilterChip(
                        selected = reminderType == type,
                        onClick = {
                            reminderType = type
                            if (type != NoteReminderType.NONE) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        label = { Text(type.label) }
                    )
                }
            }

            // 各周期对应日期/星期选择器
            when (reminderType) {
                NoteReminderType.ONCE -> {
                    OutlinedButton(
                        onClick = { showOnceDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("提醒日期：${reminderDate.year}年${reminderDate.monthValue}月${reminderDate.dayOfMonth}日")
                    }
                }
                NoteReminderType.WEEKLY -> {
                    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        weekLabels.forEachIndexed { idx, label ->
                            val bit = 1 shl idx
                            val selected = (weekdaysMask and bit) != 0
                            Surface(
                                onClick = {
                                    val next = if (selected) weekdaysMask and bit.inv() else weekdaysMask or bit
                                    if (next != 0) weekdaysMask = next
                                },
                                shape = CircleShape,
                                color = if (selected) Color(colorHex) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                NoteReminderType.MONTHLY -> {
                    OutlinedButton(
                        onClick = { showMonthDayPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("每月提醒日期：每月 ${dayOfMonth} 日（小月自动顺落月末）")
                    }
                }
                NoteReminderType.YEARLY -> {
                    OutlinedButton(
                        onClick = { showYearlyDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("每年提醒日期：每年 ${yearlyMonth} 月 ${dayOfMonth} 日")
                    }
                }
                else -> Unit
            }

            // 整体提醒时间（与待办独立提醒时间互斥：只要有待办设了时间，就隐藏整体时间设置）
            if (reminderType != NoteReminderType.NONE) {
                val timedTodoCount = checklist.count { it.hasReminderTime }
                if (timedTodoCount > 0) {
                    Text(
                        text = "已按 $timedTodoCount 条待办独立定时提醒（清除待办时间后可改设整体时间）",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(colorHex)
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "整体提醒时间（可选）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "未给单条待办设时间时，可设一个整条记事的提醒时间",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val overall = overallTime
                        if (overall != null) {
                            Surface(
                                onClick = { timePickTarget = TimePickTarget.Overall },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(colorHex).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(colorHex).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AccessTime,
                                        contentDescription = null,
                                        tint = Color(colorHex),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = overall.formatted(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "清除整体提醒时间",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .clickable { overallTime = null }
                                    )
                                }
                            }
                        } else {
                            TextButton(onClick = { timePickTarget = TimePickTarget.Overall }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("设置时间")
                            }
                        }
                    }
                }
            }

            if (isPeriodicCycle && checklist.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "新周期自动重置待办勾选",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Switch(
                        checked = autoResetPeriodic,
                        onCheckedChange = { autoResetPeriodic = it }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("置顶", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = isPinned, onCheckedChange = { isPinned = it })
            }

            Button(
                onClick = { onSave(buildCurrentNote(), autoResetPeriodic) },
                enabled = checklist.isNotEmpty() || content.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("保存记事", modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }

    // 弹窗编辑待办项文字
    editingChecklistIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingChecklistIndex = null },
            title = { Text("编辑待办事项") },
            text = {
                OutlinedTextField(
                    value = editingChecklistText,
                    onValueChange = { editingChecklistText = it },
                    label = { Text("待办内容") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = editingChecklistText.trim()
                        if (trimmed.isNotBlank() && idx in checklist.indices) {
                            checklist[idx] = checklist[idx].copy(text = trimmed)
                        }
                        editingChecklistIndex = null
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingChecklistIndex = null }) { Text("取消") }
            }
        )
    }

    // 复用带机械音效与震动的时分滚轮选择器（支持整体时间与单条待办独立时间）
    timePickTarget?.let { target ->
        val (initH, initM, dialogTitle) = when (target) {
            TimePickTarget.Overall -> Triple(
                overallTime?.hour ?: 9,
                overallTime?.minute ?: 0,
                "设置整体提醒时间"
            )
            is TimePickTarget.ChecklistItem -> {
                val item = checklist.getOrNull(target.index)
                Triple(
                    item?.reminderHour ?: 8,
                    item?.reminderMinute ?: 30,
                    "设置「${item?.text?.take(10).orEmpty()}」提醒时间"
                )
            }
        }
        AlarmTimeWheelPickerDialog(
            initialHour = initH,
            initialMinute = initM,
            title = dialogTitle,
            showSeconds = false,
            showCurrentTimeAction = true,
            onConfirm = { h, m, _ ->
                ensureCycleActive()
                when (target) {
                    TimePickTarget.Overall -> overallTime = NoteReminderTime(h, m)
                    is TimePickTarget.ChecklistItem -> {
                        if (target.index in checklist.indices) {
                            overallTime = null
                            checklist[target.index] = checklist[target.index].copy(
                                reminderHour = h,
                                reminderMinute = m
                            )
                        }
                    }
                }
                timePickTarget = null
            },
            onDismiss = { timePickTarget = null }
        )
    }

    if (showOnceDatePicker) {
        LunarDatePickerDialog(
            initialDate = reminderDate,
            lunarEngine = lunarEngine,
            onConfirm = { picked ->
                reminderDate = picked
                showOnceDatePicker = false
            },
            onDismiss = { showOnceDatePicker = false }
        )
    }

    if (showYearlyDatePicker) {
        val seed = runCatching { LocalDate.of(today.year, yearlyMonth, dayOfMonth.coerceIn(1, 28)) }.getOrDefault(today)
        LunarDatePickerDialog(
            initialDate = seed,
            lunarEngine = lunarEngine,
            onConfirm = { picked ->
                yearlyMonth = picked.monthValue
                dayOfMonth = picked.dayOfMonth
                showYearlyDatePicker = false
            },
            onDismiss = { showYearlyDatePicker = false }
        )
    }

    if (showMonthDayPicker) {
        AlertDialog(
            onDismissRequest = { showMonthDayPicker = false },
            title = { Text("选择每月提醒日") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..31).chunked(7).forEach { rowDays ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            rowDays.forEach { d ->
                                val selected = d == dayOfMonth
                                Surface(
                                    onClick = {
                                        dayOfMonth = d
                                        showMonthDayPicker = false
                                    },
                                    shape = CircleShape,
                                    color = if (selected) Color(colorHex) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "$d",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            repeat(7 - rowDays.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMonthDayPicker = false }) { Text("关闭") }
            }
        )
    }
}
