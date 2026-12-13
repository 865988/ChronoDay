package com.chronoday.app.alarm

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 轻量级持久化存储「正在稍后提醒中」的闹钟触发时间戳（alarmId -> triggerAtMillis），
 * 供闹钟列表卡片与顶部概览实时展示稍后提醒状态，并支持随时一键取消。
 */
object AlarmSnoozeStore {
    private const val PREF_NAME = "alarm_snooze_state"
    private const val KEY_PREFIX = "snooze_"

    private val _snoozesFlow = MutableStateFlow<Map<Long, Long>>(emptyMap())
    @Volatile
    private var initialized = false

    fun observe(context: Context): StateFlow<Map<Long, Long>> {
        ensureLoaded(context)
        return _snoozesFlow.asStateFlow()
    }

    fun setSnooze(context: Context, alarmId: Long, triggerAtMillis: Long) {
        if (alarmId <= 0L) return
        ensureLoaded(context)
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("$KEY_PREFIX$alarmId", triggerAtMillis)
            .apply()
        reloadFromPrefs(context)
    }

    fun clearSnooze(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        ensureLoaded(context)
        context.applicationContext
            .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_PREFIX$alarmId")
            .apply()
        reloadFromPrefs(context)
    }

    private fun ensureLoaded(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    reloadFromPrefs(context)
                    initialized = true
                }
            }
        }
    }

    private fun reloadFromPrefs(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val active = mutableMapOf<Long, Long>()
        val expiredKeys = mutableListOf<String>()
        for ((key, value) in prefs.all) {
            if (!key.startsWith(KEY_PREFIX)) continue
            val id = key.removePrefix(KEY_PREFIX).toLongOrNull() ?: continue
            val triggerMs = (value as? Long) ?: continue
            if (triggerMs > now) {
                active[id] = triggerMs
            } else {
                expiredKeys.add(key)
            }
        }
        if (expiredKeys.isNotEmpty()) {
            prefs.edit().apply {
                expiredKeys.forEach { remove(it) }
            }.apply()
        }
        _snoozesFlow.value = active
    }
}
