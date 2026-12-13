package com.chronoday.app.alarm

import android.content.Context
import com.chronoday.app.domain.model.SleepSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 作息闹钟轻量持久化存储（SharedPreferences + JSON + 响应式 StateFlow）。
 */
object SleepScheduleStore {
    private const val PREF_NAME = "chronoday_sleep_schedule"
    private const val KEY_JSON = "sleep_schedule_json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val stateFlow = MutableStateFlow<SleepSchedule?>(null)

    fun observe(context: Context): StateFlow<SleepSchedule> {
        if (stateFlow.value == null) {
            stateFlow.value = read(context)
        }
        @Suppress("UNCHECKED_CAST")
        return stateFlow.asStateFlow() as StateFlow<SleepSchedule>
    }

    fun get(context: Context): SleepSchedule {
        val cached = stateFlow.value
        if (cached != null) return cached
        val loaded = read(context)
        stateFlow.value = loaded
        return loaded
    }

    fun save(context: Context, schedule: SleepSchedule) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val encoded = runCatching { json.encodeToString(schedule) }.getOrNull() ?: return
        prefs.edit().putString(KEY_JSON, encoded).apply()
        stateFlow.value = schedule
    }

    fun isDndActivatedByApp(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_DND_BY_APP, false)
    }

    fun setDndActivatedByApp(context: Context, active: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_DND_BY_APP, active).apply()
    }

    private const val KEY_DND_BY_APP = "sleep_dnd_activated_by_app"

    private fun read(context: Context): SleepSchedule {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_JSON, null) ?: return SleepSchedule()
        return runCatching { json.decodeFromString<SleepSchedule>(raw) }.getOrDefault(SleepSchedule())
    }
}
