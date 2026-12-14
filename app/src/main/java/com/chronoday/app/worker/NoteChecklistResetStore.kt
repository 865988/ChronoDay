package com.chronoday.app.worker

import android.content.Context
import java.time.LocalDate

/**
 * 记事本「每日清单自动重置」轻量状态存储（无需改动 Room 数据库表结构）。
 */
object NoteChecklistResetStore {
    private const val PREF_NAME = "chronoday_note_daily_reset"
    private const val KEY_ENABLED_IDS = "enabled_note_ids"
    private const val KEY_LAST_RESET_EPOCH_DAY = "last_reset_epoch_day"

    fun isAutoResetEnabled(context: Context, noteId: Long): Boolean {
        if (noteId <= 0L) return false
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val set = sp.getStringSet(KEY_ENABLED_IDS, emptySet()).orEmpty()
        return noteId.toString() in set
    }

    fun setAutoResetEnabled(context: Context, noteId: Long, enabled: Boolean) {
        if (noteId <= 0L) return
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val updated = sp.getStringSet(KEY_ENABLED_IDS, emptySet()).orEmpty().toMutableSet()
        if (enabled) updated.add(noteId.toString()) else updated.remove(noteId.toString())
        sp.edit().putStringSet(KEY_ENABLED_IDS, updated).apply()
    }

    fun getEnabledIds(context: Context): Set<Long> {
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return sp.getStringSet(KEY_ENABLED_IDS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun shouldResetToday(context: Context, today: LocalDate = LocalDate.now()): Boolean {
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val last = sp.getLong(KEY_LAST_RESET_EPOCH_DAY, -1L)
        return last != today.toEpochDay()
    }

    fun markResetDone(context: Context, today: LocalDate = LocalDate.now()) {
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().putLong(KEY_LAST_RESET_EPOCH_DAY, today.toEpochDay()).apply()
    }
}
