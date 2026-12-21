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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.chronoday.app.ui.components.draggedItemVisual
import com.chronoday.app.ui.components.longPressDragReorder
import com.chronoday.app.ui.components.rememberLongPressDragReorderState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import com.chronoday.app.ui.components.TopBarAddButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.BuiltInNoteTemplates
import com.chronoday.app.domain.model.NoteChecklistItem
import com.chronoday.app.domain.model.NoteItem
import com.chronoday.app.domain.model.NoteReminderTime
import com.chronoday.app.domain.model.NoteReminderType
import com.chronoday.app.domain.model.NoteTemplate
import com.chronoday.app.ui.components.LunarDatePickerDialog
import com.chronoday.app.ui.theme.AnniversaryColorPresets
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
    var pendingDeleteTemplate by remember { mutableStateOf<NoteTemplate?>(null) }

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
                            if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "搜索记事",
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    TopBarAddButton(
                        contentDescription = "新建空白记事",
                        onClick = viewModel::openBlankEditor
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "设置",
                            modifier = Modifier.size(26.dp)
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
                        placeholder = { Text("搜索标题、正文或清单项...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }

            // 1. 常用模板快捷区（内置 6 大高频模板 + 用户自定义模板）
            item(key = "notes_templates") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "快速从模板新建",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "点击模板一键套用",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            TemplateQuickChip(
                                name = "空白记事",
                                icon = Icons.Rounded.EditNote,
                                accentColor = MaterialTheme.colorScheme.primary,
                                canDelete = false,
                                onClick = viewModel::openBlankEditor,
                                onDelete = {}
                            )
                        }
                        items(state.allTemplates, key = { it.id }) { tpl ->
                            TemplateQuickChip(
                                name = tpl.name,
                                icon = templateIconForKey(tpl.iconKey),
                                accentColor = Color(tpl.colorHex),
                                canDelete = !tpl.isBuiltIn,
                                onClick = { viewModel.openFromTemplate(tpl) },
                                onDelete = { pendingDeleteTemplate = tpl }
                            )
                        }
                    }
                }
            }

            // 2. 分类筛选条
            item(key = "notes_category_bar") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BuiltInNoteTemplates.categories) { cat ->
                        FilterChip(
                            selected = state.selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            // 3. 记事列表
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
                            Text("还没有相关记事", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "点击上方「吃药打卡」「旅游攻略」等模板快速开始，或点右下角 + 新建随记",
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

    // 记事编辑器弹窗
    state.editingNote?.let { draft ->
        NoteEditorSheet(
            initial = draft,
            lunarEngine = lunarEngine,
            onSave = { note, autoReset -> viewModel.saveNote(note, autoReset) },
            onSaveAsTemplate = viewModel::saveAsCustomTemplate,
            onDismiss = viewModel::closeEditor
        )
    }

    // 删除记事确认
    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("删除记事") },
            text = { Text("确定要删除「${target.title.ifBlank { "未命名记事" }}」吗？") },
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

    // 删除自定义模板确认
    pendingDeleteTemplate?.let { tpl ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTemplate = null },
            title = { Text("删除自定义模板") },
            text = { Text("确定删除模板「${tpl.name}」吗？（不会影响已创建的记事）") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCustomTemplate(tpl.id)
                        pendingDeleteTemplate = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTemplate = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun TemplateQuickChip(
    name: String,
    icon: ImageVector,
    accentColor: Color,
    canDelete: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (canDelete) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "删除模板",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDelete)
                )
            }
        }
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

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = note.title.ifBlank { "未命名记事" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = note.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "置顶",
                            tint = if (note.isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            // 提醒状态徽标（支持多时间点展示）
            if (note.reminderType != NoteReminderType.NONE && note.reminderTimes.isNotEmpty()) {
                val timesText = note.reminderTimes.joinToString(" · ") { it.formatted() }
                val countSuffix = if (note.reminderTimes.size > 1) "（共${note.reminderTimes.size}次）" else ""
                val reminderLabel = when (note.reminderType) {
                    NoteReminderType.DAILY -> "每日 $timesText 提醒$countSuffix"
                    NoteReminderType.ONCE -> {
                        val dateStr = note.reminderDateEpochDay?.let { LocalDate.ofEpochDay(it).toString() } ?: "今日"
                        "$dateStr $timesText 提醒$countSuffix"
                    }
                    NoteReminderType.NONE -> ""
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = reminderLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 卡片内直接可勾选清单（支持吃药打卡、行李清单等）
            if (totalCount > 0) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    note.checklist.take(5).forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleCheck(item.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (item.isChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = null,
                                tint = if (item.isChecked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (item.isChecked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (totalCount > 5) {
                        Text(
                            text = "还有 ${totalCount - 5} 项，点击展开全部...",
                            style = MaterialTheme.typography.labelSmall,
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
                            style = MaterialTheme.typography.labelSmall,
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
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "重置勾选",
                                    style = MaterialTheme.typography.labelSmall,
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
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditorSheet(
    initial: NoteItem,
    lunarEngine: LunarCalendarEngine,
    onSave: (NoteItem, Boolean) -> Unit,
    onSaveAsTemplate: (String, NoteItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != androidx.compose.material3.SheetValue.Hidden }
    )
    var title by remember(initial) { mutableStateOf(initial.title) }
    var content by remember(initial) { mutableStateOf(initial.content) }
    var category by remember(initial) { mutableStateOf(initial.category) }
    var colorHex by remember(initial) { mutableStateOf(initial.colorHex) }
    val checklist = remember(initial) { mutableStateListOf<NoteChecklistItem>().apply { addAll(initial.checklist) } }
    var newChecklistInput by remember { mutableStateOf("") }
    var autoResetDaily by remember(initial) {
        mutableStateOf(
            if (initial.id > 0L) {
                com.chronoday.app.worker.NoteChecklistResetStore.isAutoResetEnabled(context, initial.id)
            } else {
                initial.reminderType == NoteReminderType.DAILY && initial.checklist.isNotEmpty()
            }
        )
    }

    // 清单项弹窗编辑状态
    var editingChecklistIndex by remember { mutableStateOf<Int?>(null) }
    var editingChecklistText by remember { mutableStateOf("") }

    // 自定义多时间点提醒状态
    var reminderType by remember(initial) { mutableStateOf(initial.reminderType) }
    val reminderTimes = remember(initial) {
        mutableStateListOf<NoteReminderTime>().apply { addAll(initial.reminderTimes.sorted()) }
    }
    var reminderDate by remember(initial) {
        mutableStateOf(
            initial.reminderDateEpochDay?.let { LocalDate.ofEpochDay(it) } ?: LocalDate.now()
        )
    }
    // null = 隐藏；-1 = 新增时间点；>= 0 = 编辑对应索引时间点
    var editingTimeIndex by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSaveTemplateDialog by remember { mutableStateOf(false) }
    var templateNameInput by remember { mutableStateOf("") }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun buildCurrentNote(): NoteItem {
        val cleanedTimes = if (reminderType == NoteReminderType.NONE) emptyList() else reminderTimes.distinct().sorted()
        return initial.copy(
            title = title.trim().ifBlank { category },
            content = content.trim(),
            checklist = checklist.toList(),
            category = category,
            colorHex = colorHex,
            reminderType = if (cleanedTimes.isEmpty()) NoteReminderType.NONE else reminderType,
            reminderTimes = cleanedTimes,
            reminderDateEpochDay = if (reminderType == NoteReminderType.ONCE) reminderDate.toEpochDay() else null
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.statusBarsPadding().padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 18.dp, bottom = 28.dp),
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
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭")
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )

            // 分类选择
            Text("分类标签", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val editableCategories = BuiltInNoteTemplates.categories.filter { it != "全部" && it != "置顶" }
                items(editableCategories) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat) }
                    )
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

            // 可勾选清单区（点击文字弹窗编辑，避免列表误触）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "清单 / 打卡项 (${checklist.size}) · 点击文字可修改",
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
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "编辑此项",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(14.dp)
                        )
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
                    placeholder = { Text("添加清单项") },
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

            // 自定义多时间点定时提醒
            Text("定时通知提醒", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteReminderType.entries.forEach { type ->
                    FilterChip(
                        selected = reminderType == type,
                        onClick = {
                            reminderType = type
                            if (type != NoteReminderType.NONE) {
                                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                if (reminderTimes.isEmpty()) {
                                    reminderTimes.add(NoteReminderTime(9, 0))
                                }
                            }
                        },
                        label = { Text(type.label) }
                    )
                }
            }

            if (reminderType != NoteReminderType.NONE) {
                if (reminderType == NoteReminderType.ONCE) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("提醒日期：${reminderDate.year}年${reminderDate.monthValue}月${reminderDate.dayOfMonth}日")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "提醒时间（共 ${reminderTimes.size} 次）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { editingTimeIndex = -1 }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("添加时间")
                    }
                }

                if (reminderTimes.isEmpty()) {
                    Text(
                        text = "暂未设置时间，点击右上角「+ 添加时间」自定义提醒时刻",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(reminderTimes.size) { idx ->
                            val time = reminderTimes[idx]
                            Surface(
                                onClick = { editingTimeIndex = idx },
                                shape = RoundedCornerShape(14.dp),
                                color = Color(colorHex).copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, Color(colorHex).copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
                                        text = time.formatted(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "删除此提醒时间",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape)
                                            .clickable { reminderTimes.removeAt(idx) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (reminderType == NoteReminderType.DAILY && checklist.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "次日自动重置清单勾选",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    androidx.compose.material3.Switch(
                        checked = autoResetDaily,
                        onCheckedChange = { autoResetDaily = it }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // 底部保存 & 另存为模板按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        templateNameInput = title.trim().ifBlank { category }
                        showSaveTemplateDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("存为模板")
                }
                Button(
                    onClick = { onSave(buildCurrentNote(), autoResetDaily) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("保存记事")
                }
            }
        }
    }

    // 弹窗编辑清单项（在原内容基础上修改）
    editingChecklistIndex?.let { idx ->
        AlertDialog(
            onDismissRequest = { editingChecklistIndex = null },
            title = { Text("编辑清单项") },
            text = {
                OutlinedTextField(
                    value = editingChecklistText,
                    onValueChange = { editingChecklistText = it },
                    label = { Text("清单内容") },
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

    // 复用带机械音效与震动的时分滚轮选择器
    editingTimeIndex?.let { targetIdx ->
        val initialTime = if (targetIdx in reminderTimes.indices) {
            reminderTimes[targetIdx]
        } else {
            NoteReminderTime(12, 0)
        }
        com.chronoday.app.ui.alarm.AlarmTimeWheelPickerDialog(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            title = if (targetIdx < 0) "添加提醒时间" else "修改提醒时间",
            showSeconds = false,
            onConfirm = { h, m, _ ->
                val newTime = NoteReminderTime(h, m)
                if (targetIdx in reminderTimes.indices) {
                    reminderTimes[targetIdx] = newTime
                } else {
                    reminderTimes.add(newTime)
                }
                val sorted = reminderTimes.distinct().sorted()
                reminderTimes.clear()
                reminderTimes.addAll(sorted)
                editingTimeIndex = null
            },
            onDismiss = { editingTimeIndex = null }
        )
    }

    if (showDatePicker) {
        LunarDatePickerDialog(
            initialDate = reminderDate,
            lunarEngine = lunarEngine,
            onConfirm = { picked ->
                reminderDate = picked
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showSaveTemplateDialog) {
        AlertDialog(
            onDismissRequest = { showSaveTemplateDialog = false },
            title = { Text("另存为我的模板") },
            text = {
                OutlinedTextField(
                    value = templateNameInput,
                    onValueChange = { templateNameInput = it },
                    label = { Text("模板名称（如：出差清单）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveAsTemplate(templateNameInput, buildCurrentNote())
                        showSaveTemplateDialog = false
                    }
                ) {
                    Text("保存模板")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveTemplateDialog = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    title: String,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true
    )
    var useKeyboardInput by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                    Icon(
                        imageVector = if (useKeyboardInput) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                        contentDescription = if (useKeyboardInput) "切换为表盘选择" else "切换为键盘输入"
                    )
                }
            }
        },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (useKeyboardInput) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(timePickerState.hour, timePickerState.minute) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun templateIconForKey(key: String): ImageVector = when (key) {
    "medication" -> Icons.Rounded.Medication
    "flight" -> Icons.Rounded.FlightTakeoff
    "shopping" -> Icons.Rounded.ShoppingBag
    "checklist" -> Icons.Rounded.Checklist
    "receipt" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "fitness" -> Icons.AutoMirrored.Rounded.DirectionsRun
    else -> Icons.Rounded.Star
}
