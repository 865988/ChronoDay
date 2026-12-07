package com.chronoday.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.chronoday.app.di.AppContainer
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.ui.anniversary.AnniversaryScreen
import com.chronoday.app.ui.anniversary.AnniversaryViewModel
import com.chronoday.app.ui.calendar.CalendarScreen
import com.chronoday.app.ui.calendar.CalendarViewModel
import com.chronoday.app.ui.notes.NotesScreen
import com.chronoday.app.ui.notes.NotesViewModel
import com.chronoday.app.ui.settings.SettingsScreen
import com.chronoday.app.ui.settings.SettingsViewModel
import com.chronoday.app.ui.weather.WeatherScreen
import com.chronoday.app.ui.weather.WeatherViewModel

enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    WEATHER("weather", "天气", Icons.Rounded.Cloud),
    CALENDAR("calendar", "万年历", Icons.Rounded.CalendarMonth),
    ANNIVERSARY("anniversary", "纪念日", Icons.AutoMirrored.Rounded.EventNote),
    NOTES("notes", "记事本", Icons.Rounded.EditNote)
}

private const val ROUTE_SETTINGS = "settings"

@Composable
fun ChronoDayApp(
    container: AppContainer,
    initialTabRoute: String? = null,
    onInitialTabHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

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

    val weatherViewModel: WeatherViewModel = viewModel(factory = WeatherViewModel.factory(container))
    val calendarViewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.factory(container))
    val anniversaryViewModel: AnniversaryViewModel = viewModel(factory = AnniversaryViewModel.factory(container))
    val notesViewModel: NotesViewModel = viewModel(factory = NotesViewModel.factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container))

    LaunchedEffect(initialTabRoute) {
        if (!initialTabRoute.isNullOrBlank() && MainTab.entries.any { it.route == initialTabRoute }) {
            navController.navigate(initialTabRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            onInitialTabHandled()
        }
    }

    val navigateToTab: (MainTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showBottomBar = MainTab.entries.any { it.route == currentRoute } && visibleTabs.size > 1
    val glass = com.chronoday.app.ui.theme.LocalGlassTheme.current

    com.chronoday.app.ui.theme.GlassBackdrop {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showBottomBar) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = androidx.compose.ui.unit.Dp(0.6f),
                            color = glass.navBarBorderColor
                        )
                        NavigationBar(
                            containerColor = glass.navBarColor,
                            tonalElevation = androidx.compose.ui.unit.Dp(0f)
                        ) {
                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateToTab(tab) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = MainTab.WEATHER.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(MainTab.WEATHER.route) {
                    WeatherScreen(
                        viewModel = weatherViewModel,
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(MainTab.CALENDAR.route) {
                    CalendarScreen(
                        viewModel = calendarViewModel,
                        lunarEngine = container.lunarCalendarEngine,
                        onAddAnniversaryForDate = { date ->
                            anniversaryViewModel.openNewEditor(prefillDate = date)
                            navigateToTab(MainTab.ANNIVERSARY)
                        },
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(MainTab.ANNIVERSARY.route) {
                    AnniversaryScreen(
                        viewModel = anniversaryViewModel,
                        lunarEngine = container.lunarCalendarEngine,
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(MainTab.NOTES.route) {
                    NotesScreen(
                        viewModel = notesViewModel,
                        lunarEngine = container.lunarCalendarEngine,
                        onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
                    )
                }

                composable(ROUTE_SETTINGS) {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
