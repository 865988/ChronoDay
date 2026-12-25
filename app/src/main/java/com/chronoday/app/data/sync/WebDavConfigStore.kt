package com.chronoday.app.data.sync

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WebDavConfig(
    val serverUrl: String = JIANGUOYUN_URL,
    val username: String = "",
    val password: String = "",
    val remoteDir: String = DEFAULT_REMOTE_DIR,
    val autoSyncEnabled: Boolean = false,
    val includeApiKey: Boolean = false,
    val lastSyncEpochMs: Long = 0L,
    val lastSyncMessage: String = ""
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    companion object {
        const val JIANGUOYUN_URL = "https://dav.jianguoyun.com/dav/"
        const val DEFAULT_REMOTE_DIR = "ChronoDay"
    }
}

/**
 * WebDAV 本地配置存储（单独保存在本机 SharedPreferences 中，绝不写入云端备份 JSON）。
 */
object WebDavConfigStore {
    private const val PREFS_NAME = "chronoday_webdav_prefs"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_USERNAME = "username"
    private const val KEY_PASSWORD = "password"
    private const val KEY_REMOTE_DIR = "remote_dir"
    private const val KEY_AUTO_SYNC = "auto_sync"
    private const val KEY_INCLUDE_API_KEY = "include_api_key"
    private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    private const val KEY_LAST_SYNC_MSG = "last_sync_msg"

    @Volatile
    private var stateFlow: MutableStateFlow<WebDavConfig>? = null

    fun get(context: Context): WebDavConfig {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WebDavConfig(
            serverUrl = sp.getString(KEY_SERVER_URL, WebDavConfig.JIANGUOYUN_URL).orEmpty()
                .ifBlank { WebDavConfig.JIANGUOYUN_URL },
            username = sp.getString(KEY_USERNAME, "").orEmpty(),
            password = sp.getString(KEY_PASSWORD, "").orEmpty(),
            remoteDir = sp.getString(KEY_REMOTE_DIR, WebDavConfig.DEFAULT_REMOTE_DIR).orEmpty()
                .ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR },
            autoSyncEnabled = sp.getBoolean(KEY_AUTO_SYNC, false),
            includeApiKey = sp.getBoolean(KEY_INCLUDE_API_KEY, false),
            lastSyncEpochMs = sp.getLong(KEY_LAST_SYNC_MS, 0L),
            lastSyncMessage = sp.getString(KEY_LAST_SYNC_MSG, "").orEmpty()
        )
    }

    fun observe(context: Context): StateFlow<WebDavConfig> {
        val existing = stateFlow
        if (existing != null) return existing.asStateFlow()
        return synchronized(this) {
            stateFlow ?: MutableStateFlow(get(context)).also { stateFlow = it }
        }.asStateFlow()
    }

    fun save(context: Context, config: WebDavConfig) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit()
            .putString(KEY_SERVER_URL, config.serverUrl.trim())
            .putString(KEY_USERNAME, config.username.trim())
            .putString(KEY_PASSWORD, config.password)
            .putString(KEY_REMOTE_DIR, config.remoteDir.trim().ifBlank { WebDavConfig.DEFAULT_REMOTE_DIR })
            .putBoolean(KEY_AUTO_SYNC, config.autoSyncEnabled)
            .putBoolean(KEY_INCLUDE_API_KEY, config.includeApiKey)
            .putLong(KEY_LAST_SYNC_MS, config.lastSyncEpochMs)
            .putString(KEY_LAST_SYNC_MSG, config.lastSyncMessage)
            .apply()
        stateFlow?.value = config
    }

    fun recordSyncResult(context: Context, message: String, epochMs: Long = System.currentTimeMillis()) {
        val current = get(context)
        save(context, current.copy(lastSyncEpochMs = epochMs, lastSyncMessage = message))
    }
}
