package com.chronoday.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chronoday.app.NotificationDetailPayload
import com.chronoday.app.alarm.AlarmRingingService
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.ui.alarm.AlarmScreen
import com.chronoday.app.ui.alarm.AlarmViewModel
import com.chronoday.app.ui.anniversary.AnniversaryScreen
import com.chronoday.app.ui.anniversary.AnniversaryViewModel
import com.chronoday.app.ui.calendar.CalendarScreen
import com.chronoday.app.ui.calendar.CalendarViewModel
import com.chronoday.app.ui.notes.NotesScreen
import com.chronoday.app.ui.notes.NotesViewModel
import com.chronoday.app.ui.settings.SettingsScreen
import com.chronoday.app.ui.settings.SettingsViewModel
import com.chronoday.app.ui.weather.AstronomyDetailScreen
import com.chronoday.app.ui.weather.WeatherScreen
import com.chronoday.app.ui.weather.WeatherTimeMachineScreen
import com.chronoday.app.ui.weather.WeatherViewModel

enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    WEATHER("weather", "天气", Icons.Rounded.Cloud),
    CALENDAR("calendar", "万年历", Icons.Rounded.CalendarMonth),
    ANNIVERSARY("anniversary", "倒数日", Icons.AutoMirrored.Rounded.EventNote),
    NOTES("notes", "记事本", Icons.Rounded.EditNote),
    ALARM("alarm", "闹钟", Icons.Rounded.Alarm)
}

private const val ROUTE_MAIN_SHELL = "main_shell"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_ASTRONOMY_DETAIL = "astronomy_detail"
private const val ROUTE_TIME_MACHINE = "time_machine"

private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

private fun isSecondaryRoute(route: String?): Boolean =
    route == ROUTE_SETTINGS ||
        route == ROUTE_ASTRONOMY_DETAIL ||
        route == ROUTE_TIME_MACHINE

@Composable
fun ChronoDayApp(
    container: AppContainer,
    initialTabRoute: String? = null,
    initialTabToken: Long = 0L,
    onInitialTabHandled: () -> Unit = {},
    notificationDetail: NotificationDetailPayload? = null,
    onDismissNotificationDetail: () -> Unit = {}
) {
    val navController = rememberNavController()
    var activeTabRoute by rememberSaveable { mutableStateOf(MainTab.WEATHER.route) }

    val prefs by container.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences()
    )
    val visibleTabs = buildList {
        add(MainTab.WEATHER)
        prefs.optionalTabOrder
            .filterNot { it in prefs.hiddenTabs }
            .forEach { route ->
                MainTab.entries.firstOrNull { it.route == route }?.let { add(it) }
            }
    }

    val vmStoreOwner = checkNotNull(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current)
    val weatherViewModel: WeatherViewModel = viewModel(
        viewModelStoreOwner = vmStoreOwner,
        factory = WeatherViewModel.factory(container)
    )

    LaunchedEffect(Unit) {
        // 等首帧天气完整渲染后再后台预热天文月相日历，不与冷启动抢占主线程/CPU
        kotlinx.coroutines.delay(1200L)
        com.chronoday.app.ui.weather.prewarmAstronomyData(container.lunarCalendarEngine)
    }

    LaunchedEffect(initialTabRoute, initialTabToken) {
        if (!initialTabRoute.isNullOrBlank() && MainTab.entries.any { it.route == initialTabRoute }) {
            activeTabRoute = initialTabRoute
            if (navController.currentDestination?.route != ROUTE_MAIN_SHELL) {
                navController.popBackStack(ROUTE_MAIN_SHELL, inclusive = false)
            }
            onInitialTabHandled()
        }
    }

    val navigateToTab: (MainTab) -> Unit = { tab ->
        activeTabRoute = tab.route
    }

    val glass = com.chronoday.app.ui.theme.LocalGlassTheme.current
    val ringingAlarm by AlarmRingingService.ringingState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tabIndexOf: (String?) -> Int = { route ->
        visibleTabs.indexOfFirst { it.route == route }
    }

    com.chronoday.app.ui.theme.GlassBackdrop {
        Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_MAIN_SHELL,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                when {
                    isSecondaryRoute(targetState.destination.route) -> {
                        slideInHorizontally(tween(280, easing = EmphasizedDecelerate)) { it }
                    }
                    else -> fadeIn(tween(200, easing = FastOutSlowInEasing))
                }
            },
            exitTransition = {
                when {
                    isSecondaryRoute(targetState.destination.route) -> {
                        // 主页原地保持不动（0% 位移），仅微微压暗以凸显层级，避免地名等左侧内容被挤到边缘
                        fadeOut(tween(280, easing = EmphasizedDecelerate), targetAlpha = 0.88f)
                    }
                    else -> fadeOut(tween(160, easing = FastOutSlowInEasing))
                }
            },
            popEnterTransition = {
                when {
                    isSecondaryRoute(initialState.destination.route) -> {
                        fadeIn(tween(260, easing = EmphasizedDecelerate), initialAlpha = 0.88f)
                    }
                    else -> fadeIn(tween(200, easing = FastOutSlowInEasing))
                }
            },
            popExitTransition = {
                when {
                    isSecondaryRoute(initialState.destination.route) -> {
                        slideOutHorizontally(tween(260, easing = EmphasizedDecelerate)) { it }
                    }
                    else -> fadeOut(tween(160, easing = FastOutSlowInEasing))
                }
            }
        ) {
            // 主页容器：底部导航栏与 5 个主标签页绑定为一体，进出二级页时随主页整体保持静止
            composable(ROUTE_MAIN_SHELL) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = activeTabRoute,
                            transitionSpec = {
                                val fromIdx = tabIndexOf(initialState)
                                val toIdx = tabIndexOf(targetState)
                                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                    val dir = if (toIdx > fromIdx) 1 else -1
                                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { dir * (it * 0.08f).toInt() } +
                                        fadeIn(tween(220, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * (it * 0.06f).toInt() } +
                                                fadeOut(tween(170, easing = FastOutSlowInEasing))
                                        )
                                } else {
                                    fadeIn(tween(200, easing = FastOutSlowInEasing))
                                        .togetherWith(fadeOut(tween(160, easing = FastOutSlowInEasing)))
                                }
                            },
                            label = "main_tab_content"
                        ) { tabRoute ->
                            when (tabRoute) {
                                MainTab.WEATHER.route -> WeatherScreen(
                                    viewModel = weatherViewModel,
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenAstronomyDetail = { navController.navigate(ROUTE_ASTRONOMY_DETAIL) },
                                    onOpenTimeMachine = { navController.navigate(ROUTE_TIME_MACHINE) }
                                )
                                MainTab.CALENDAR.route -> {
                                    val calendarViewModel: CalendarViewModel = viewModel(
                                        viewModelStoreOwner = vmStoreOwner,
                                        factory = CalendarViewModel.factory(container)
                                    )
                                    CalendarScreen(
                                        viewModel = calendarViewModel,
                                        lunarEngine = container.lunarCalendarEngine,
                                        onAddAnniversaryForDate = { date ->
                                            val annivVm = androidx.lifecycle.ViewModelProvider(
                                                vmStoreOwner,
                                                AnniversaryViewModel.factory(container)
                                            )[AnniversaryViewModel::class.java]
                                            annivVm.openNewEditor(prefillDate = date)
                                            navigateToTab(MainTab.ANNIVERSARY)
                                        },
                                        onOpenAnniversary = { anniv ->
                                            val annivVm = androidx.lifecycle.ViewModelProvider(
                                                vmStoreOwner,
                                                AnniversaryViewModel.factory(container)
                                            )[AnniversaryViewModel::class.java]
                                            annivVm.openEditEditor(anniv)
                                            navigateToTab(MainTab.ANNIVERSARY)
                                        },
                                        onOpenNote = { note ->
                                            val notesVm = androidx.lifecycle.ViewModelProvider(
                                                vmStoreOwner,
                                                NotesViewModel.factory(container)
                                            )[NotesViewModel::class.java]
                                            notesVm.openEditNote(note)
                                            navigateToTab(MainTab.NOTES)
                                        },
                                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                    )
                                }
                                MainTab.ANNIVERSARY.route -> {
                                    val anniversaryViewModel: AnniversaryViewModel = viewModel(
                                        viewModelStoreOwner = vmStoreOwner,
                                        factory = AnniversaryViewModel.factory(container)
                                    )
                                    AnniversaryScreen(
                                        viewModel = anniversaryViewModel,
                                        lunarEngine = container.lunarCalendarEngine,
                                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                    )
                                }
                                MainTab.NOTES.route -> {
                                    val notesViewModel: NotesViewModel = viewModel(
                                        viewModelStoreOwner = vmStoreOwner,
                                        factory = NotesViewModel.factory(container)
                                    )
                                    NotesScreen(
                                        viewModel = notesViewModel,
                                        lunarEngine = container.lunarCalendarEngine,
                                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                    )
                                }
                                MainTab.ALARM.route -> {
                                    val alarmViewModel: AlarmViewModel = viewModel(
                                        viewModelStoreOwner = vmStoreOwner,
                                        factory = AlarmViewModel.factory(container)
                                    )
                                    AlarmScreen(
                                        viewModel = alarmViewModel,
                                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                    )
                                }
                                else -> WeatherScreen(
                                    viewModel = weatherViewModel,
                                    onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                    onOpenAstronomyDetail = { navController.navigate(ROUTE_ASTRONOMY_DETAIL) },
                                    onOpenTimeMachine = { navController.navigate(ROUTE_TIME_MACHINE) }
                                )
                            }
                        }
                    }

                    if (visibleTabs.size > 1) {
                        FluidGlassNavigationBar(
                            tabs = visibleTabs,
                            currentRoute = activeTabRoute,
                            containerColor = glass.navBarColor,
                            borderColor = glass.navBarBorderColor,
                            onSelectTab = navigateToTab,
                            onDoubleTapTab = { tab ->
                                if (tab == MainTab.WEATHER) {
                                    weatherViewModel.refresh(scrollToTop = true)
                                }
                            }
                        )
                    }
                }
            }

            composable(ROUTE_SETTINGS) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    viewModelStoreOwner = vmStoreOwner,
                    factory = SettingsViewModel.factory(container)
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ROUTE_ASTRONOMY_DETAIL) {
                AstronomyDetailScreen(
                    viewModel = weatherViewModel,
                    lunarEngine = container.lunarCalendarEngine,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(ROUTE_TIME_MACHINE) {
                WeatherTimeMachineScreen(
                    viewModel = weatherViewModel,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        AnimatedVisibility(
            visible = ringingAlarm != null,
            enter = slideInVertically(tween(220)) { -it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { -it } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            ringingAlarm?.let { state ->
                GlobalRingingAlarmBanner(
                    state = state,
                    onOpenScreen = { AlarmRingingService.openRingingScreen(context, state) },
                    onSnooze = { AlarmRingingService.snoozeRinging(context, state) },
                    onDismiss = { AlarmRingingService.dismissRinging(context) }
                )
            }
        }
        AnimatedVisibility(
            visible = notificationDetail != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            notificationDetail?.let { payload ->
                NotificationDetailFullScreen(
                    payload = payload,
                    onGoToTab = {
                        if (MainTab.entries.any { it.route == payload.tabRoute }) {
                            activeTabRoute = payload.tabRoute
                            if (navController.currentDestination?.route != ROUTE_MAIN_SHELL) {
                                navController.popBackStack(ROUTE_MAIN_SHELL, inclusive = false)
                            }
                        }
                        onDismissNotificationDetail()
                    },
                    onDismiss = onDismissNotificationDetail
                )
            }
        }
        }
    }
}

@Composable
private fun NotificationDetailFullScreen(
    payload: NotificationDetailPayload,
    onGoToTab: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val (badgeLabel, badgeIcon, goToLabel, accentColor) = when (payload.type) {
        "weather" -> QuadTuple("早安天气播报", Icons.Rounded.WbSunny, "查看天气详情", MaterialTheme.colorScheme.primary)
        "anniversary" -> QuadTuple("倒数日提醒", Icons.AutoMirrored.Rounded.EventNote, "进入倒数日", MaterialTheme.colorScheme.tertiary)
        "notes" -> QuadTuple("记事本提醒", Icons.Rounded.EditNote, "进入记事本", MaterialTheme.colorScheme.secondary)
        else -> QuadTuple("通知详情", Icons.Rounded.NotificationsActive, "进入应用", MaterialTheme.colorScheme.primary)
    }

    val segments = remember(payload.type, payload.body) {
        if (payload.type == "weather") {
            payload.body.split("；", ";", "\n").map { it.trim() }.filter { it.isNotBlank() }
        } else {
            payload.body.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(34.dp)
                    )
                }

                if (payload.title.isNotBlank()) {
                    Text(
                        text = payload.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))

                if (segments.size > 1 && payload.type == "weather") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        segments.forEach { seg ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = seg,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                } else if (payload.body.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = payload.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("关闭")
                }
                Button(
                    onClick = onGoToTab,
                    modifier = Modifier.weight(1.3f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(goToLabel)
                }
            }
        }
    }
}

private data class QuadTuple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun GlobalRingingAlarmBanner(
    state: AlarmRingingService.RingingAlarmState,
    onOpenScreen: () -> Unit,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        onClick = onOpenScreen,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = "闹钟响铃中",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "闹钟响铃中 · ${state.label.ifBlank { "起床啦" }}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "点击打开响铃页",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f),
                    maxLines = 1
                )
            }
            Surface(
                onClick = onSnooze,
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Text(
                    text = "稍后",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError
            ) {
                Text(
                    text = "关闭",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * 流体弹簧底部导航栏：
 * - 选中胶囊指示条按弹簧曲线在标签间丝滑滑动；
 * - 图标选中时轻微 Q 弹缩放并平滑过渡颜色，配合细腻轻触觉反馈。
 */
@Composable
private fun FluidGlassNavigationBar(
    tabs: List<MainTab>,
    currentRoute: String?,
    containerColor: Color,
    borderColor: Color,
    onSelectTab: (MainTab) -> Unit,
    onDoubleTapTab: (MainTab) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val pillColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val pillBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val activeContentColor = MaterialTheme.colorScheme.primary
    val inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)

    Surface(
        modifier = modifier,
        color = containerColor,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.6.dp, color = borderColor)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(68.dp)
                    .padding(horizontal = 8.dp)
            ) {
                val tabCount = tabs.size.coerceAtLeast(1)
                val slotWidth = maxWidth / tabCount
                val pillWidth = (slotWidth - 10.dp).coerceIn(60.dp, 82.dp)
                val pillHeight = 52.dp
                val pillOffsetX by animateDpAsState(
                    targetValue = slotWidth * selectedIndex + (slotWidth - pillWidth) / 2f,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = 400f
                    ),
                    label = "navPillOffset"
                )

                // 流体滑动选中大胶囊背景（整体包裹图标 + 文字，带微弱玻璃高光描边）
                Surface(
                    modifier = Modifier
                        .offset(x = pillOffsetX, y = (68.dp - pillHeight) / 2f)
                        .width(pillWidth)
                        .height(pillHeight),
                    color = pillColor,
                    shape = RoundedCornerShape(26.dp),
                    border = androidx.compose.foundation.BorderStroke(0.8.dp, pillBorderColor),
                    tonalElevation = 0.dp
                ) {}

                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    tabs.forEach { tab ->
                        val selected = tab.route == currentRoute
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = 0.58f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "navIconScale"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (selected) activeContentColor else inactiveContentColor,
                            animationSpec = tween(200),
                            label = "navTint"
                        )
                        val interactionSource = remember { MutableInteractionSource() }
                        var lastSelectedTapAtMs by remember(tab.route) { mutableLongStateOf(0L) }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null
                                ) {
                                    if (!selected) {
                                        lastSelectedTapAtMs = 0L
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(tab)
                                    } else {
                                        val now = android.os.SystemClock.elapsedRealtime()
                                        if (now - lastSelectedTapAtMs <= 350L) {
                                            lastSelectedTapAtMs = 0L
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDoubleTapTab(tab)
                                        } else {
                                            lastSelectedTapAtMs = now
                                        }
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
