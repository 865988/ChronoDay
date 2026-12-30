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
import com.chronoday.app.ui.navigation.ChronoDayApp
import com.chronoday.app.ui.theme.ChronoDayTheme

data class NotificationDetailPayload(
    val type: String,
    val title: String,
    val body: String,
    val tabRoute: String
)

class MainActivity : ComponentActivity() {

    private var requestedTabRoute by mutableStateOf<String?>(null)
    private var requestedTabToken by mutableStateOf(0L)
    private var requestedNotification by mutableStateOf<NotificationDetailPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeTabIntent(intent)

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
                    initialTabRoute = requestedTabRoute,
                    initialTabToken = requestedTabToken,
                    onInitialTabHandled = { requestedTabRoute = null },
                    notificationDetail = requestedNotification,
                    onDismissNotificationDetail = { requestedNotification = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeTabIntent(intent)
    }

    private fun consumeTabIntent(intent: Intent?) {
        val route = intent?.getStringExtra(EXTRA_START_TAB)?.takeIf { it.isNotBlank() }
        if (route != null) {
            requestedTabRoute = route
            requestedTabToken += 1L
        }
        val title = intent?.getStringExtra(EXTRA_NOTIF_TITLE)?.trim().orEmpty()
        val body = intent?.getStringExtra(EXTRA_NOTIF_BODY)?.trim().orEmpty()
        if (title.isNotBlank() || body.isNotBlank()) {
            val type = intent?.getStringExtra(EXTRA_NOTIF_TYPE)?.takeIf { it.isNotBlank() }
                ?: route
                ?: "weather"
            requestedNotification = NotificationDetailPayload(
                type = type,
                title = title,
                body = body,
                tabRoute = route ?: type
            )
        }
    }

    companion object {
        const val EXTRA_START_TAB = "extra_start_tab"
        const val EXTRA_NOTIF_TYPE = "extra_notif_type"
        const val EXTRA_NOTIF_TITLE = "extra_notif_title"
        const val EXTRA_NOTIF_BODY = "extra_notif_body"

        fun createOpenTabIntent(
            context: android.content.Context,
            tabRoute: String,
            notifTitle: String? = null,
            notifBody: String? = null,
            notifType: String? = null
        ): Intent {
            return Intent(context, MainActivity::class.java).apply {
                action = "com.chronoday.app.ACTION_OPEN_TAB_$tabRoute"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_START_TAB, tabRoute)
                if (!notifTitle.isNullOrBlank()) putExtra(EXTRA_NOTIF_TITLE, notifTitle)
                if (!notifBody.isNullOrBlank()) putExtra(EXTRA_NOTIF_BODY, notifBody)
                if (!notifType.isNullOrBlank()) putExtra(EXTRA_NOTIF_TYPE, notifType)
            }
        }
    }
}
