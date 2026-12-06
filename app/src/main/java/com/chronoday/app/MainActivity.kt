package com.chronoday.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chronoday.app.domain.model.UserPreferences
import com.chronoday.app.domain.weather.DynamicAppIconManager
import com.chronoday.app.ui.navigation.ChronoDayApp
import com.chronoday.app.ui.theme.ChronoDayTheme

class MainActivity : ComponentActivity() {

    private var requestedTabRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestedTabRoute = intent?.getStringExtra(EXTRA_START_TAB)

        val container = (application as ChronoDayApplication).container

        setContent {
            val prefs by container.preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            ChronoDayTheme(
                themeMode = prefs.themeMode,
                themePreset = prefs.themePreset,
                glassBlurDp = prefs.glassBlurDp,
                glassCardOpacity = prefs.glassCardOpacity,
                customWallpaperPath = prefs.customWallpaperPath
            ) {
                ChronoDayApp(
                    container = container,
                    initialTabRoute = requestedTabRoute
                )
            }
        }
    }

    override fun onStop() {
        super.onStop()
        DynamicAppIconManager.applyPendingIfNeeded(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTabRoute = intent.getStringExtra(EXTRA_START_TAB)
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
    }
}
