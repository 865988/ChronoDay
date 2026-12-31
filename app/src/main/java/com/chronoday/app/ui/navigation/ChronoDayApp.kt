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
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chronoday.app.NotificationDetailPayload
import com.chronoday.app.alarm.AlarmRingingService
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.ui.alarm.AlarmScreen
import com.chronoday.app.ui.alarm.AlarmViewModel
import com.chronoday.app.ui.anniversary.AnniversaryScreen
import com.chronoday.app.ui.anniversary.AnniversaryViewModel
import com.chronoday.app.ui.calendar.CalendarScreen
import com.chronoday.app.ui.calendar.CalendarViewModel
import com.chronoday.app.ui.components.AnimatedWeatherHeroIcon
import com.chronoday.app.ui.components.formatTemperature
import com.chronoday.app.ui.notes.NotesScreen
import com.chronoday.app.ui.notes.NotesViewModel
import com.chronoday.app.ui.settings.SettingsScreen
import com.chronoday.app.ui.settings.SettingsViewModel
import com.chronoday.app.ui.theme.LocalGlassTheme
import com.chronoday.app.ui.weather.AstronomyDetailScreen
import com.chronoday.app.ui.weather.WeatherScreen
import com.chronoday.app.ui.weather.WeatherTimeMachineScreen
import com.chronoday.app.ui.weather.WeatherViewModel
import java.time.DayOfWeek
import java.time.LocalDate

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
                val weatherState by weatherViewModel.uiState.collectAsStateWithLifecycle()
                NotificationDetailFullScreen(
                    payload = payload,
                    weather = weatherState.weather,
                    temperatureUnit = weatherState.temperatureUnit,
                    lunarEngine = container.lunarCalendarEngine,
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
    weather: WeatherBundle?,
    temperatureUnit: TemperatureUnit,
    lunarEngine: LunarCalendarEngine,
    onGoToTab: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val glass = LocalGlassTheme.current
    val bgColors = if (glass.isDark) glass.spec.darkBgGradient else glass.spec.lightBgGradient
    val cardBg = if (glass.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val cardBorder = if (glass.isDark) {
        Color.White.copy(alpha = 0.12f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    val (badgeLabel, badgeIcon, goToLabel, accentColor) = when (payload.type) {
        "weather" -> QuadTuple("早安天气播报", Icons.Rounded.Cloud, "进入天气首页", MaterialTheme.colorScheme.primary)
        "anniversary" -> QuadTuple("倒数日提醒", Icons.AutoMirrored.Rounded.EventNote, "进入倒数日", MaterialTheme.colorScheme.tertiary)
        "notes" -> QuadTuple("记事本提醒", Icons.Rounded.EditNote, "进入记事本", MaterialTheme.colorScheme.secondary)
        else -> QuadTuple("通知详情", Icons.Rounded.NotificationsActive, "进入应用", MaterialTheme.colorScheme.primary)
    }
    val secondaryGlow = MaterialTheme.colorScheme.secondary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = bgColors))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // 柔和径向氛围光晕（纯实底之上，完全遮挡底层首页内容）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val topGlowAlpha = if (glass.isDark) 0.18f else 0.14f
            val bottomGlowAlpha = if (glass.isDark) 0.12f else 0.10f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = topGlowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.12f),
                    radius = size.width * 0.78f
                ),
                radius = size.width * 0.78f,
                center = Offset(size.width * 0.85f, size.height * 0.12f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow.copy(alpha = bottomGlowAlpha), Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.82f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.15f, size.height * 0.82f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // 顶部栏：胶囊标签 + 右上角圆形关闭按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentColor.copy(alpha = if (glass.isDark) 0.20f else 0.14f),
                    border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.24f))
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
                Surface(
                    shape = CircleShape,
                    color = cardBg,
                    border = BorderStroke(0.8.dp, cardBorder),
                    modifier = Modifier.size(38.dp)
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (payload.type == "weather") {
                MorningWeatherBriefingContent(
                    payload = payload,
                    weather = weather,
                    temperatureUnit = temperatureUnit,
                    lunarEngine = lunarEngine,
                    accentColor = accentColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    isDark = glass.isDark,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                CenteredNotificationCardContent(
                    payload = payload,
                    badgeIcon = badgeIcon,
                    accentColor = accentColor,
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onGoToTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = goToLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MorningWeatherBriefingContent(
    payload: NotificationDetailPayload,
    weather: WeatherBundle?,
    temperatureUnit: TemperatureUnit,
    lunarEngine: LunarCalendarEngine,
    accentColor: Color,
    cardBg: Color,
    cardBorder: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val today = remember { LocalDate.now() }
    val dateLunarLine = remember(today, lunarEngine) {
        val dow = when (today.dayOfWeek) {
            DayOfWeek.MONDAY -> "周一"
            DayOfWeek.TUESDAY -> "周二"
            DayOfWeek.WEDNESDAY -> "周三"
            DayOfWeek.THURSDAY -> "周四"
            DayOfWeek.FRIDAY -> "周五"
            DayOfWeek.SATURDAY -> "周六"
            DayOfWeek.SUNDAY -> "周日"
        }
        val lunar = runCatching { lunarEngine.getDayInfo(today).lunarMonthDayText }.getOrNull()
        val base = "${today.monthValue}月${today.dayOfMonth}日 $dow"
        if (!lunar.isNullOrBlank()) "$base · 农历$lunar" else base
    }

    val segments = remember(payload.body) {
        payload.body.split("；", ";", "\n").map { it.trim() }.filter { it.isNotBlank() }
    }
    val alertText = remember(weather, segments) {
        weather?.alerts?.firstOrNull()?.let { alert ->
            if (alert.text.isNotBlank()) "${alert.title}：${alert.text}" else alert.title
        } ?: segments.firstOrNull { it.startsWith("⚠️") || it.contains("预警") }
            ?.removePrefix("⚠️")?.trim()
    }
    val clothingText = remember(weather, segments) {
        weather?.lifeIndices?.firstOrNull { it.type == "3" }?.let { idx ->
            "${idx.category}，${idx.description}"
        } ?: segments.firstOrNull { it.startsWith("穿衣：") || it.startsWith("穿衣:") }
            ?.removePrefix("穿衣：")?.removePrefix("穿衣:")?.trim()
    }
    val extraSummaryText = remember(weather, segments) {
        val liveParts = buildList {
            weather?.yesterdayComparison?.summary?.takeIf { it.isNotBlank() }?.let { add(it) }
            weather?.minutelyPrecip?.summary?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        if (liveParts.isNotEmpty()) {
            liveParts.joinToString("；")
        } else {
            segments.filterNot {
                it.startsWith("⚠️") || it.contains("预警") ||
                    it.startsWith("穿衣：") || it.startsWith("穿衣:")
            }.joinToString("；").takeIf { it.isNotBlank() }
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = dateLunarLine,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (weather != null) {
            val todayDaily = weather.daily.firstOrNull()
            AnimatedWeatherHeroIcon(
                condition = weather.current.condition,
                isDay = weather.current.isDay,
                animate = true,
                modifier = Modifier.size(92.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = weather.cityName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatTemperature(weather.current.tempC, temperatureUnit),
                    fontSize = 60.sp,
                    lineHeight = 64.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-1.5).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val rangeLine = if (todayDaily != null) {
                    "${weather.current.conditionText} · ${formatTemperature(todayDaily.tempMinC, temperatureUnit)} ~ ${formatTemperature(todayDaily.tempMaxC, temperatureUnit)}"
                } else {
                    weather.current.conditionText
                }
                Text(
                    text = rangeLine,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 4 列早间核心气象指标
            val windValue = buildString {
                if (weather.current.windDir.isNotBlank()) append(weather.current.windDir)
                if (weather.current.windScale.isNotBlank()) {
                    append(weather.current.windScale)
                    if (!weather.current.windScale.endsWith("级")) append("级")
                }
            }.ifBlank { "${weather.current.windSpeedKmh.toInt()}km/h" }
            val aqiValue = weather.airQuality?.let { "${it.category} ${it.aqi}" } ?: "--"

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = cardBg,
                border = BorderStroke(0.8.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    BriefingMetricItem(
                        label = "体感",
                        value = formatTemperature(weather.current.feelsLikeC, temperatureUnit),
                        modifier = Modifier.weight(1f)
                    )
                    BriefingMetricItem(
                        label = "湿度",
                        value = "${weather.current.humidityPercent}%",
                        modifier = Modifier.weight(1f)
                    )
                    BriefingMetricItem(
                        label = "风力",
                        value = windValue,
                        modifier = Modifier.weight(1f)
                    )
                    BriefingMetricItem(
                        label = "空气",
                        value = aqiValue,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cloud,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(38.dp)
                )
            }
            val cleanTitle = payload.title.removePrefix("时光天气 · ").trim()
            if (cleanTitle.isNotBlank()) {
                Text(
                    text = cleanTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 气象预警卡片（如有）
        if (!alertText.isNullOrBlank()) {
            val alertBg = if (isDark) Color(0x33EF4444) else Color(0x1AEF4444)
            val alertBorder = if (isDark) Color(0x66F87171) else Color(0x4DEF4444)
            val alertTitleColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = alertBg,
                border = BorderStroke(0.8.dp, alertBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "⚠️ 气象预警",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = alertTitleColor
                    )
                    Text(
                        text = alertText,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // 穿衣建议卡片
        if (!clothingText.isNullOrBlank()) {
            BriefingInfoCard(
                title = "🧥 穿衣建议",
                content = clothingText,
                accentColor = accentColor,
                cardBg = cardBg,
                cardBorder = cardBorder
            )
        }

        // 今日温差与降水卡片
        if (!extraSummaryText.isNullOrBlank()) {
            BriefingInfoCard(
                title = "🌡 今日温差与降水",
                content = extraSummaryText,
                accentColor = accentColor,
                cardBg = cardBg,
                cardBorder = cardBorder
            )
        }

        // 兜底：若以上结构化卡片都为空但有正文，展示完整简报
        if (alertText.isNullOrBlank() && clothingText.isNullOrBlank() && extraSummaryText.isNullOrBlank() && payload.body.isNotBlank()) {
            BriefingInfoCard(
                title = "📋 今日简报",
                content = payload.body,
                accentColor = accentColor,
                cardBg = cardBg,
                cardBorder = cardBorder
            )
        }
    }
}

@Composable
private fun BriefingMetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BriefingInfoCard(
    title: String,
    content: String,
    accentColor: Color,
    cardBg: Color,
    cardBorder: Color
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(0.8.dp, cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
            Text(
                text = content,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun CenteredNotificationCardContent(
    payload: NotificationDetailPayload,
    badgeIcon: ImageVector,
    accentColor: Color,
    cardBg: Color,
    cardBorder: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cardBg,
            border = BorderStroke(0.8.dp, cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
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
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                }

                if (payload.body.isNotBlank()) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                    )
                    Text(
                        text = payload.body,
                        style = MaterialTheme.typography.bodyLarge,
                        lineHeight = 26.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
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
