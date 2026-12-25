package com.chronoday.app.ui.calendar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.model.Anniversary
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.HolidayBadge
import com.chronoday.app.ui.components.CleanMoonPhaseIcon
import com.chronoday.app.ui.components.computeDailyMoonPhaseFraction
import com.chronoday.app.ui.components.resolveChineseMoonPhaseName
import com.chronoday.app.ui.theme.HolidayRestColor
import com.chronoday.app.ui.theme.HolidayWorkColor
import com.chronoday.app.ui.theme.WeekendTextColor
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

private const val CALENDAR_MIN_YEAR = 1901
private const val CALENDAR_MAX_YEAR = 2099
private const val CALENDAR_TOTAL_PAGES = (CALENDAR_MAX_YEAR - CALENDAR_MIN_YEAR + 1) * 12

private fun calendarYearMonthToPage(year: Int, month: Int): Int {
    val y = year.coerceIn(CALENDAR_MIN_YEAR, CALENDAR_MAX_YEAR)
    val m = month.coerceIn(1, 12)
    return ((y - CALENDAR_MIN_YEAR) * 12 + (m - 1)).coerceIn(0, CALENDAR_TOTAL_PAGES - 1)
}

private fun calendarPageToYearMonth(page: Int): Pair<Int, Int> {
    val p = page.coerceIn(0, CALENDAR_TOTAL_PAGES - 1)
    return (CALENDAR_MIN_YEAR + p / 12) to (p % 12 + 1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    lunarEngine: com.chronoday.app.domain.calendar.LunarCalendarEngine,
    onAddAnniversaryForDate: (LocalDate) -> Unit,
    onOpenAnniversary: (Anniversary) -> Unit = {},
    onOpenNote: (com.chronoday.app.domain.model.NoteItem) -> Unit = {},
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showJumpDialog by remember { mutableStateOf(false) }
    var showCalculator by remember { mutableStateOf(false) }
    var showHolidayOverview by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    val pagerState = rememberPagerState(
        initialPage = calendarYearMonthToPage(state.displayYear, state.displayMonth),
        pageCount = { CALENDAR_TOTAL_PAGES }
    )

    // ViewModel 状态变更（点击今天、快速跳转、点击跨月日期）→ 同步到 Pager
    LaunchedEffect(state.displayYear, state.displayMonth) {
        val targetPage = calendarYearMonthToPage(state.displayYear, state.displayMonth)
        if (pagerState.currentPage != targetPage) {
            if (abs(targetPage - pagerState.currentPage) <= 3) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // 用户左右滑动稳定后 → 同步回 ViewModel
    LaunchedEffect(pagerState.settledPage) {
        val (y, m) = calendarPageToYearMonth(pagerState.settledPage)
        viewModel.onMonthChanged(y, m)
    }

    val (headerYear, headerMonth) = calendarPageToYearMonth(pagerState.currentPage)

    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        viewModel.refreshIfDateChanged()
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("万年历", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { showCalculator = true }) {
                        Icon(
                            Icons.Outlined.Calculate,
                            contentDescription = "日期计算器"
                        )
                    }
                    TextButton(onClick = viewModel::jumpToToday) {
                        Text("今天", fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "设置")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = Color.Transparent
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. 下一个法定节假日倒计时条（柔和浅主题渐变 + 图标 + 全年假期胶囊）
            state.nextHoliday?.let { next ->
                item {
                    val primaryTint = MaterialTheme.colorScheme.primary
                    Card(
                        onClick = { showHolidayOverview = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, primaryTint.copy(alpha = 0.22f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            primaryTint.copy(alpha = 0.10f),
                                            primaryTint.copy(alpha = 0.03f),
                                            Color.Transparent
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = primaryTint.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.EventAvailable,
                                            contentDescription = null,
                                            tint = primaryTint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = if (next.isOngoing) {
                                            "${next.span.name}假期进行中"
                                        } else {
                                            "距 ${next.span.name}假期还有 ${next.daysUntil} 天"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "共连休 ${next.span.restDays} 天",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                color = primaryTint.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${headerYear}全年假期",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryTint,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 1. 月历主卡片（支持左右流畅滑动切换月份）
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        // 大气年月导航头（大号月份 + 年份下拉胶囊）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage > 0) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上个月")
                            }
                            Surface(
                                onClick = { showJumpDialog = true },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${headerMonth}月",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${headerYear}年",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "选择年月",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (pagerState.currentPage < CALENDAR_TOTAL_PAGES - 1) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "下个月")
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // 柔和圆角浅底条包裹星期表头（周一开始）
                        val weekHeaders = listOf("一", "二", "三", "四", "五", "六", "日")
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                            ) {
                                weekHeaders.forEachIndexed { idx, label ->
                                    Text(
                                        text = label,
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (idx >= 5) WeekendTextColor else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // 6×7 可左右滑动月视图网格
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxWidth(),
                            beyondViewportPageCount = 1
                        ) { page ->
                            val (pageYear, pageMonth) = calendarPageToYearMonth(page)
                            val pageGrid = remember(pageYear, pageMonth, today) {
                                lunarEngine.getMonthGrid(pageYear, pageMonth, today)
                            }
                            val pageAnniversaries = remember(pageYear, pageMonth, state.allAnniversaries) {
                                viewModel.getAnniversariesForMonth(pageYear, pageMonth)
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                pageGrid.days.chunked(7).forEach { week ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        week.forEach { dayInfo ->
                                            val hasAnniv = !pageAnniversaries[dayInfo.date].isNullOrEmpty()
                                            val hasNote = !state.onceNotesByDate[dayInfo.date].isNullOrEmpty()
                                            val dotColor = pageAnniversaries[dayInfo.date]
                                                ?.firstOrNull()?.colorHex?.let { Color(it) }
                                                ?: state.onceNotesByDate[dayInfo.date]
                                                    ?.firstOrNull()?.colorHex?.let { Color(it) }
                                            CalendarDayCell(
                                                modifier = Modifier.weight(1f),
                                                info = dayInfo,
                                                isSelected = dayInfo.date == state.selectedDate,
                                                hasAnniversary = hasAnniv || hasNote,
                                                anniversaryDotColor = dotColor,
                                                onClick = { viewModel.selectDate(dayInfo.date) }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 2. 选中日期详情卡（含精简现代黄历，点击展开完整黄历与十二时辰吉凶）
            state.selectedDayInfo?.let { selected ->
                item {
                    val selectedAlmanac = remember(selected.date) { lunarEngine.getAlmanacInfo(selected.date) }
                    SelectedDateDetailCard(
                        info = selected,
                        almanac = selectedAlmanac,
                        daysFromToday = state.daysFromToday,
                        anniversaries = state.selectedDayAnniversaries,
                        notes = state.selectedDayNotes,
                        onOpenAnniversary = onOpenAnniversary,
                        onOpenNote = onOpenNote,
                        onAddAnniversary = { onAddAnniversaryForDate(selected.date) }
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showJumpDialog) {
        YearMonthJumpDialog(
            initialYear = headerYear,
            initialMonth = headerMonth,
            onConfirm = { y, m ->
                viewModel.jumpToYearMonth(y, m)
                showJumpDialog = false
            },
            onDismiss = { showJumpDialog = false }
        )
    }

    if (showCalculator) {
        DateCalculatorSheet(
            lunarEngine = lunarEngine,
            onDismiss = { showCalculator = false }
        )
    }

    if (showHolidayOverview) {
        val spans = remember(headerYear) { viewModel.getYearHolidays(headerYear) }
        HolidayOverviewDialog(
            year = headerYear,
            holidays = spans,
            onSelectHoliday = { span ->
                viewModel.selectDate(span.startDate)
                showHolidayOverview = false
            },
            onDismiss = { showHolidayOverview = false }
        )
    }
}

@Composable
private fun CalendarDayCell(
    modifier: Modifier,
    info: CalendarDayInfo,
    isSelected: Boolean,
    hasAnniversary: Boolean,
    anniversaryDotColor: Color?,
    onClick: () -> Unit
) {
    val targetBg = when {
        isSelected -> MaterialTheme.colorScheme.primary
        info.isToday -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else -> Color.Transparent
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 160),
        label = "calendarDayBg"
    )
    val dayTextColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        info.isToday -> MaterialTheme.colorScheme.primary
        info.isWeekend -> WeekendTextColor
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subTextColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
        info.isHighlightLabel -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .aspectRatio(0.86f)
            .alpha(if (info.isCurrentMonth) 1f else 0.34f)
            .clip(RoundedCornerShape(13.dp))
            .background(bgColor)
            .then(
                if (info.isToday && !isSelected) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(13.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        // 精致迷你圆角「休 / 班」角标
        if (info.holidayBadge != HolidayBadge.NONE) {
            val isRest = info.holidayBadge == HolidayBadge.REST
            val badgeAccent = if (isRest) HolidayRestColor else HolidayWorkColor
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (isSelected) Color.White.copy(alpha = 0.24f) else badgeAccent.copy(alpha = 0.14f)
                    )
                    .padding(horizontal = 3.dp, vertical = 0.5.dp)
            ) {
                Text(
                    text = if (isRest) "休" else "班",
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) Color.White else badgeAccent
                )
            }
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${info.date.dayOfMonth}",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isSelected || info.isToday) FontWeight.Bold else FontWeight.Medium,
                color = dayTextColor
            )
            Text(
                text = info.shortLabel,
                fontSize = 10.sp,
                color = subTextColor,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }

        if (hasAnniversary) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Color.White else (anniversaryDotColor ?: MaterialTheme.colorScheme.primary))
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDateDetailCard(
    info: CalendarDayInfo,
    almanac: com.chronoday.app.domain.model.DayAlmanacInfo,
    daysFromToday: Long,
    anniversaries: List<Anniversary>,
    notes: List<com.chronoday.app.domain.model.NoteItem>,
    onOpenAnniversary: (Anniversary) -> Unit,
    onOpenNote: (com.chronoday.app.domain.model.NoteItem) -> Unit,
    onAddAnniversary: () -> Unit
) {
    var showFullAlmanac by remember { mutableStateOf(false) }
    val weekOfYear = remember(info.date) {
        info.date.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
    }
    val constellation = remember(info.date) { chineseConstellation(info.date.monthValue, info.date.dayOfMonth) }
    val dayMoonPhase = remember(info.date) { computeDailyMoonPhaseFraction(info.date) }
    val dayMoonName = remember(dayMoonPhase) { resolveChineseMoonPhaseName(dayMoonPhase) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 现代撕页日历头部：左侧大号日号块 + 右侧公农历/周数/星座/月相
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧大号日历数字块
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.22f))
                ) {
                    Column(
                        modifier = Modifier
                            .width(64.dp)
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        primaryColor.copy(alpha = 0.16f),
                                        primaryColor.copy(alpha = 0.06f)
                                    )
                                )
                            )
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${info.date.dayOfMonth}",
                            fontSize = 26.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryColor
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = info.weekDayText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryColor.copy(alpha = 0.85f)
                        )
                    }
                }

                // 中间公农历 + 干支 + 周数/星座/月相
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "农历 ${info.lunarMonthDayText}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val relativeText = when {
                            daysFromToday == 0L -> "今天"
                            daysFromToday > 0L -> "${daysFromToday}天后"
                            else -> "${abs(daysFromToday)}天前"
                        }
                        Surface(
                            color = primaryColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = relativeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = "${info.date.year}年${info.date.monthValue}月 · ${info.lunarYearText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "第${weekOfYear}周 · $constellation",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            color = Color(0xFF6366F1).copy(alpha = 0.11f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CleanMoonPhaseIcon(
                                    phaseFraction = dayMoonPhase,
                                    litColor = Color(0xFF6366F1),
                                    newMoonDiscColor = Color(0xFF6366F1).copy(alpha = 0.28f),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = dayMoonName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6366F1),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 节日 / 节气 / 调休标签行
            val badges = buildList {
                info.holidayName?.let { name ->
                    val tag = if (info.holidayBadge == HolidayBadge.REST) "$name · 休" else "$name · 调休上班"
                    add(tag)
                }
                info.solarTerm?.let { add("节气 · $it") }
                info.festivals.forEach { if (it != info.holidayName) add(it) }
            }
            if (badges.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    badges.take(4).forEach { tag ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 精简现代黄历（干支/宜忌/冲煞财喜方位，点击展开完整黄历与十二时辰吉凶）
            CompactAlmanacSection(
                almanac = almanac,
                onOpenFull = { showFullAlmanac = true }
            )

            // 当天纪念日列表（左侧圆角彩色竖条指示器）
            if (anniversaries.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                Text(
                    text = "当日纪念日",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                anniversaries.forEach { anniv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onOpenAnniversary(anniv) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(anniv.colorHex))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = anniv.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = anniv.mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 当天单次记事提醒列表（左侧圆角彩色竖条指示器）
            if (notes.isNotEmpty()) {
                if (anniversaries.isEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
                Text(
                    text = "当日记事提醒",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                notes.forEach { note ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onOpenNote(note) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(note.colorHex))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = note.title.ifBlank { note.category },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        val timeStr = note.reminderTimes.firstOrNull()?.formatted().orEmpty()
                        if (timeStr.isNotBlank()) {
                            Text(
                                text = timeStr,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onAddAnniversary,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("为这一天添加纪念日")
            }
        }
    }

    if (showFullAlmanac) {
        FullAlmanacSheet(
            info = info,
            almanac = almanac,
            onDismiss = { showFullAlmanac = false }
        )
    }
}

@Composable
private fun HolidayOverviewDialog(
    year: Int,
    holidays: List<HolidaySpan>,
    onSelectHoliday: (HolidaySpan) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${year}年法定节假日与调休") },
        text = {
            if (holidays.isEmpty()) {
                Text("暂无 ${year} 年法定节假日排期数据", style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    holidays.forEach { span ->
                        val dateRange = if (span.startDate == span.endDate) {
                            "${span.startDate.monthValue}月${span.startDate.dayOfMonth}日"
                        } else {
                            "${span.startDate.monthValue}月${span.startDate.dayOfMonth}日 ~ ${span.endDate.monthValue}月${span.endDate.dayOfMonth}日"
                        }
                        val adjustText = if (span.workAdjustDates.isNotEmpty()) {
                            "调休上班：" + span.workAdjustDates.joinToString("、") { "${it.monthValue}/${it.dayOfMonth}" }
                        } else {
                            "无需调休"
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectHoliday(span) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(span.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "休 ${span.restDays} 天",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(dateRange, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(adjustText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

private fun chineseConstellation(month: Int, day: Int): String = when {
    (month == 1 && day >= 20) || (month == 2 && day <= 18) -> "水瓶座"
    (month == 2 && day >= 19) || (month == 3 && day <= 20) -> "双鱼座"
    (month == 3 && day >= 21) || (month == 4 && day <= 19) -> "白羊座"
    (month == 4 && day >= 20) || (month == 5 && day <= 20) -> "金牛座"
    (month == 5 && day >= 21) || (month == 6 && day <= 21) -> "双子座"
    (month == 6 && day >= 22) || (month == 7 && day <= 22) -> "巨蟹座"
    (month == 7 && day >= 23) || (month == 8 && day <= 22) -> "狮子座"
    (month == 8 && day >= 23) || (month == 9 && day <= 22) -> "处女座"
    (month == 9 && day >= 23) || (month == 10 && day <= 23) -> "天秤座"
    (month == 10 && day >= 24) || (month == 11 && day <= 22) -> "天蝎座"
    (month == 11 && day >= 23) || (month == 12 && day <= 21) -> "射手座"
    else -> "摩羯座"
}

@Composable
private fun YearMonthJumpDialog(
    initialYear: Int,
    initialMonth: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var year by remember { mutableIntStateOf(initialYear) }
    var month by remember { mutableIntStateOf(initialMonth) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("快速跳转年月") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { year = (year - 1).coerceAtLeast(1901) }) { Text("-1年") }
                    Text("$year 年", style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = { year = (year + 1).coerceAtMost(2099) }) { Text("+1年") }
                }
                // 12 个月 4×3 快捷按钮
                (1..12).chunked(4).forEach { rowMonths ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowMonths.forEach { m ->
                            val selected = m == month
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { month = m },
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${m}月",
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    textAlign = TextAlign.Center,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(year, month) }) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
