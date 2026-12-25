package com.chronoday.app.ui.navigation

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
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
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
import com.chronoday.app.ui.weather.HourlyForecastDetailScreen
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
    ANNIVERSARY("anniversary", "纪念日", Icons.AutoMirrored.Rounded.EventNote),
    NOTES("notes", "记事本", Icons.Rounded.EditNote),
    ALARM("alarm", "闹钟", Icons.Rounded.Alarm)
}

private const val ROUTE_MAIN_SHELL = "main_shell"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_HOURLY_FORECAST = "hourly_forecast"
private const val ROUTE_ASTRONOMY_DETAIL = "astronomy_detail"
private const val ROUTE_TIME_MACHINE = "time_machine"

private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

private fun isSecondaryRoute(route: String?): Boolean =
    route == ROUTE_SETTINGS ||
        route == ROUTE_HOURLY_FORECAST ||
        route == ROUTE_ASTRONOMY_DETAIL ||
        route == ROUTE_TIME_MACHINE

@Composable
fun ChronoDayApp(
    container: AppContainer,
    initialTabRoute: String? = null,
    initialTabToken: Long = 0L,
    onInitialTabHandled: () -> Unit = {}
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

    val visitedTabs = remember { mutableStateMapOf<String, Boolean>().apply { put(activeTabRoute, true) } }
    LaunchedEffect(activeTabRoute) {
        visitedTabs[activeTabRoute] = true
    }

    val navigateToTab: (MainTab) -> Unit = { tab ->
        visitedTabs[tab.route] = true
        activeTabRoute = tab.route
    }

    val glass = com.chronoday.app.ui.theme.LocalGlassTheme.current

    com.chronoday.app.ui.theme.GlassBackdrop {
        NavHost(
            navController = navController,
            startDestination = ROUTE_MAIN_SHELL,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                when {
                    targetState.destination.route == ROUTE_HOURLY_FORECAST -> {
                        fadeIn(tween(200, easing = EmphasizedDecelerate))
                    }
                    isSecondaryRoute(targetState.destination.route) -> {
                        slideInHorizontally(tween(280, easing = EmphasizedDecelerate)) { it }
                    }
                    else -> fadeIn(tween(200, easing = FastOutSlowInEasing))
                }
            },
            exitTransition = {
                when {
                    targetState.destination.route == ROUTE_HOURLY_FORECAST -> {
                        fadeOut(tween(150, easing = EmphasizedAccelerate))
                    }
                    isSecondaryRoute(targetState.destination.route) -> {
                        // 主页原地保持不动（0% 位移），仅微微压暗以凸显层级，避免地名等左侧内容被挤到边缘
                        fadeOut(tween(280, easing = EmphasizedDecelerate), targetAlpha = 0.88f)
                    }
                    else -> fadeOut(tween(160, easing = FastOutSlowInEasing))
                }
            },
            popEnterTransition = {
                when {
                    initialState.destination.route == ROUTE_HOURLY_FORECAST -> {
                        fadeIn(tween(220, easing = EmphasizedDecelerate))
                    }
                    isSecondaryRoute(initialState.destination.route) -> {
                        fadeIn(tween(260, easing = EmphasizedDecelerate), initialAlpha = 0.88f)
                    }
                    else -> fadeIn(tween(200, easing = FastOutSlowInEasing))
                }
            },
            popExitTransition = {
                when {
                    initialState.destination.route == ROUTE_HOURLY_FORECAST -> {
                        fadeOut(tween(150, easing = EmphasizedAccelerate))
                    }
                    isSecondaryRoute(initialState.destination.route) -> {
                        slideOutHorizontally(tween(260, easing = EmphasizedDecelerate)) { it }
                    }
                    else -> fadeOut(tween(160, easing = FastOutSlowInEasing))
                }
            }
        ) {
            // 主页容器：底部导航栏与 5 个主标签页绑定为一体，且每个主标签页采用「懒加载 + 访问后保活」
            composable(ROUTE_MAIN_SHELL) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        MainTab.entries.forEach { tab ->
                            val tabRoute = tab.route
                            if (visitedTabs[tabRoute] == true) {
                                val isSelected = activeTabRoute == tabRoute
                                val tabAlpha by animateFloatAsState(
                                    targetValue = if (isSelected) 1f else 0f,
                                    animationSpec = tween(
                                        durationMillis = if (isSelected) 160 else 110,
                                        easing = FastOutSlowInEasing
                                    ),
                                    label = "tab_alpha_$tabRoute"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zIndex(if (isSelected) 1f else 0f)
                                        .layout { measurable, constraints ->
                                            val placeable = measurable.measure(constraints)
                                            layout(constraints.maxWidth, constraints.maxHeight) {
                                                // 仅在选中或淡出过渡期摆放，隐藏态不参与绘制与触摸命中，同时完整保留状态与滚动位置
                                                if (isSelected || tabAlpha > 0.01f) {
                                                    placeable.place(0, 0)
                                                }
                                            }
                                        }
                                        .graphicsLayer { alpha = tabAlpha }
                                ) {
                                    when (tab) {
                                        MainTab.WEATHER -> WeatherScreen(
                                            viewModel = weatherViewModel,
                                            onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                            onOpenHourlyForecast = { navController.navigate(ROUTE_HOURLY_FORECAST) },
                                            onOpenAstronomyDetail = { navController.navigate(ROUTE_ASTRONOMY_DETAIL) },
                                            onOpenTimeMachine = { navController.navigate(ROUTE_TIME_MACHINE) },
                                            isTabActive = isSelected
                                        )
                                        MainTab.CALENDAR -> {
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
                                        MainTab.ANNIVERSARY -> {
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
                                        MainTab.NOTES -> {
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
                                        MainTab.ALARM -> {
                                            val alarmViewModel: AlarmViewModel = viewModel(
                                                viewModelStoreOwner = vmStoreOwner,
                                                factory = AlarmViewModel.factory(container)
                                            )
                                            AlarmScreen(
                                                viewModel = alarmViewModel,
                                                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (visibleTabs.size > 1) {
                        FluidGlassNavigationBar(
                            tabs = visibleTabs,
                            currentRoute = activeTabRoute,
                            containerColor = glass.navBarColor,
                            borderColor = glass.navBarBorderColor,
                            onSelectTab = navigateToTab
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

            composable(ROUTE_HOURLY_FORECAST) {
                HourlyForecastDetailScreen(
                    viewModel = weatherViewModel,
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

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null
                                ) {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(tab)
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
