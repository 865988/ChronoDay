package com.chronoday.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chronoday.app.domain.model.AppThemePreset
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
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val GLASS_BLUR_DP = floatPreferencesKey("glass_blur_dp")
        val GLASS_CARD_OPACITY = floatPreferencesKey("glass_card_opacity")
        val CUSTOM_WALLPAPER_PATH = stringPreferencesKey("custom_wallpaper_path")
        val TEMP_UNIT = stringPreferencesKey("temperature_unit")
        val QWEATHER_API_KEY = stringPreferencesKey("qweather_api_key")
        val QWEATHER_API_HOST = stringPreferencesKey("qweather_api_host")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val MORNING_WEATHER_ENABLED = booleanPreferencesKey("morning_weather_enabled")
        val MORNING_WEATHER_HOUR = intPreferencesKey("morning_weather_hour")
        val MORNING_WEATHER_MINUTE = intPreferencesKey("morning_weather_minute")
        val WEATHER_ANIMATION_ENABLED = booleanPreferencesKey("weather_animation_enabled")
        val DYNAMIC_WEATHER_ICON_ENABLED = booleanPreferencesKey("dynamic_weather_icon_enabled")
        val OPTIONAL_TAB_ORDER = stringPreferencesKey("optional_tab_order")
        val HIDDEN_TABS = stringPreferencesKey("hidden_tabs")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val rawOrder = prefs[Keys.OPTIONAL_TAB_ORDER]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS }
            .orEmpty()
        val normalizedOrder = (rawOrder + UserPreferences.DEFAULT_OPTIONAL_TABS).distinct()
        val normalizedHidden = prefs[Keys.HIDDEN_TABS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS }
            ?.distinct()
            .orEmpty()

        UserPreferences(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            themePreset = runCatching {
                AppThemePreset.valueOf(prefs[Keys.THEME_PRESET] ?: AppThemePreset.MIST_BLUE.name)
            }.getOrDefault(AppThemePreset.MIST_BLUE),
            glassBlurDp = (prefs[Keys.GLASS_BLUR_DP] ?: 18f).coerceIn(0f, 36f),
            glassCardOpacity = (prefs[Keys.GLASS_CARD_OPACITY] ?: 0.74f).coerceIn(0.45f, 0.95f),
            customWallpaperPath = prefs[Keys.CUSTOM_WALLPAPER_PATH] ?: "",
            temperatureUnit = runCatching {
                TemperatureUnit.valueOf(prefs[Keys.TEMP_UNIT] ?: TemperatureUnit.CELSIUS.name)
            }.getOrDefault(TemperatureUnit.CELSIUS),
            qweatherApiKey = prefs[Keys.QWEATHER_API_KEY] ?: "",
            qweatherApiHost = (prefs[Keys.QWEATHER_API_HOST] ?: "").let { host ->
                if ((prefs[Keys.QWEATHER_API_KEY] ?: "").isBlank() && host == "devapi.qweather.com") "" else host
            },
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 9,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            morningWeatherAlertEnabled = prefs[Keys.MORNING_WEATHER_ENABLED] ?: false,
            morningWeatherHour = prefs[Keys.MORNING_WEATHER_HOUR] ?: 7,
            morningWeatherMinute = prefs[Keys.MORNING_WEATHER_MINUTE] ?: 0,
            weatherAnimationEnabled = prefs[Keys.WEATHER_ANIMATION_ENABLED] ?: true,
            dynamicWeatherIconEnabled = prefs[Keys.DYNAMIC_WEATHER_ICON_ENABLED] ?: true,
            optionalTabOrder = normalizedOrder,
            hiddenTabs = normalizedHidden
        )
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferencesFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setThemePreset(preset: AppThemePreset) {
        context.dataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    suspend fun setGlassBlurDp(blurDp: Float) {
        context.dataStore.edit { it[Keys.GLASS_BLUR_DP] = blurDp.coerceIn(0f, 36f) }
    }

    suspend fun setGlassCardOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.GLASS_CARD_OPACITY] = opacity.coerceIn(0.45f, 0.95f) }
    }

    suspend fun setCustomWallpaperPath(path: String) {
        context.dataStore.edit { it[Keys.CUSTOM_WALLPAPER_PATH] = path }
    }

    suspend fun setTemperatureUnit(unit: TemperatureUnit) {
        context.dataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun setWeatherAnimationEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WEATHER_ANIMATION_ENABLED] = enabled }
    }

    suspend fun setDynamicWeatherIconEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_WEATHER_ICON_ENABLED] = enabled }
    }

    suspend fun setOptionalTabConfig(order: List<String>, hidden: List<String>) {
        val normalizedOrder = (order.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS } +
            UserPreferences.DEFAULT_OPTIONAL_TABS).distinct()
        val normalizedHidden = hidden.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS }.distinct()
        context.dataStore.edit {
            it[Keys.OPTIONAL_TAB_ORDER] = normalizedOrder.joinToString(",")
            it[Keys.HIDDEN_TABS] = normalizedHidden.joinToString(",")
        }
    }

    suspend fun setMorningWeatherAlert(enabled: Boolean, hour: Int, minute: Int = 0) {
        context.dataStore.edit {
            it[Keys.MORNING_WEATHER_ENABLED] = enabled
            it[Keys.MORNING_WEATHER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.MORNING_WEATHER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun updateQWeatherConfig(apiKey: String, apiHost: String) {
        val cleanedHost = apiHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        context.dataStore.edit {
            it[Keys.QWEATHER_API_KEY] = apiKey.trim()
            it[Keys.QWEATHER_API_HOST] = cleanedHost
        }
    }

    suspend fun updateReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun applyRestoredPreferences(prefs: UserPreferences) {
        val normalizedOrder = (prefs.optionalTabOrder.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS } +
            UserPreferences.DEFAULT_OPTIONAL_TABS).distinct()
        val normalizedHidden = prefs.hiddenTabs.filter { it in UserPreferences.DEFAULT_OPTIONAL_TABS }.distinct()
        context.dataStore.edit {
            it[Keys.THEME_MODE] = prefs.themeMode.name
            it[Keys.THEME_PRESET] = prefs.themePreset.name
            it[Keys.GLASS_BLUR_DP] = prefs.glassBlurDp.coerceIn(0f, 36f)
            it[Keys.GLASS_CARD_OPACITY] = prefs.glassCardOpacity.coerceIn(0.45f, 0.95f)
            it[Keys.TEMP_UNIT] = prefs.temperatureUnit.name
            it[Keys.REMINDER_HOUR] = prefs.reminderHour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = prefs.reminderMinute.coerceIn(0, 59)
            it[Keys.MORNING_WEATHER_ENABLED] = prefs.morningWeatherAlertEnabled
            it[Keys.MORNING_WEATHER_HOUR] = prefs.morningWeatherHour.coerceIn(0, 23)
            it[Keys.MORNING_WEATHER_MINUTE] = prefs.morningWeatherMinute.coerceIn(0, 59)
            it[Keys.WEATHER_ANIMATION_ENABLED] = prefs.weatherAnimationEnabled
            it[Keys.DYNAMIC_WEATHER_ICON_ENABLED] = prefs.dynamicWeatherIconEnabled
            it[Keys.OPTIONAL_TAB_ORDER] = normalizedOrder.joinToString(",")
            it[Keys.HIDDEN_TABS] = normalizedHidden.joinToString(",")
            if (prefs.qweatherApiKey.isNotBlank()) {
                it[Keys.QWEATHER_API_KEY] = prefs.qweatherApiKey.trim()
            }
            if (prefs.qweatherApiHost.isNotBlank()) {
                it[Keys.QWEATHER_API_HOST] = prefs.qweatherApiHost.trim()
            }
        }
    }
}
