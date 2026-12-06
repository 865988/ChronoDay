package com.chronoday.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chronoday.app.domain.model.HomeCalendarRange
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.ThemeMode
import com.chronoday.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "chronoday_prefs")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEMP_UNIT = stringPreferencesKey("temperature_unit")
        val HOME_CALENDAR_RANGE = stringPreferencesKey("home_calendar_range")
        val QWEATHER_API_KEY = stringPreferencesKey("qweather_api_key")
        val QWEATHER_API_HOST = stringPreferencesKey("qweather_api_host")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            temperatureUnit = runCatching {
                TemperatureUnit.valueOf(prefs[Keys.TEMP_UNIT] ?: TemperatureUnit.CELSIUS.name)
            }.getOrDefault(TemperatureUnit.CELSIUS),
            homeCalendarRange = runCatching {
                HomeCalendarRange.valueOf(prefs[Keys.HOME_CALENDAR_RANGE] ?: HomeCalendarRange.WEEK.name)
            }.getOrDefault(HomeCalendarRange.WEEK),
            qweatherApiKey = prefs[Keys.QWEATHER_API_KEY] ?: "",
            qweatherApiHost = prefs[Keys.QWEATHER_API_HOST] ?: "devapi.qweather.com",
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 9,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0
        )
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        context.dataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun setHomeCalendarRange(range: HomeCalendarRange) {
        context.dataStore.edit { it[Keys.HOME_CALENDAR_RANGE] = range.name }
    }

    suspend fun updateQWeatherConfig(apiKey: String, apiHost: String) {
        val cleanedHost = apiHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        context.dataStore.edit {
            it[Keys.QWEATHER_API_KEY] = apiKey.trim()
            it[Keys.QWEATHER_API_HOST] = cleanedHost.ifBlank { "devapi.qweather.com" }
        }
    }

    suspend fun updateReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun applyRestoredPreferences(prefs: UserPreferences) {
        context.dataStore.edit {
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.TEMP_UNIT] = prefs.temperatureUnit.name
            it[Keys.HOME_CALENDAR_RANGE] = prefs.homeCalendarRange.name
            it[Keys.REMINDER_HOUR] = prefs.reminderHour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = prefs.reminderMinute.coerceIn(0, 59)
            if (prefs.qweatherApiKey.isNotBlank()) {
                it[Keys.QWEATHER_API_KEY] = prefs.qweatherApiKey.trim()
            }
            if (prefs.qweatherApiHost.isNotBlank()) {
                it[Keys.QWEATHER_API_HOST] = prefs.qweatherApiHost.trim()
            }
        }
    }
}
