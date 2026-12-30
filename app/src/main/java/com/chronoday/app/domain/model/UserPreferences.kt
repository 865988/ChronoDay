package com.chronoday.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色模式"),
    DARK("深色模式")
}

@Serializable
enum class TemperatureUnit(val label: String, val symbol: String) {
    CELSIUS("摄氏度 (°C)", "°C"),
    FAHRENHEIT("华氏度 (°F)", "°F")
}

@Serializable
enum class AppThemePreset(val label: String) {
    MIST_BLUE("雾霭蓝"),
    SAGE_GREEN("鼠尾草"),
    BLUSH_ROSE("浅樱粉"),
    LAVENDER_MIST("丁香紫"),
    OAT_MILK("燕麦奶"),
    SEA_SALT("海盐青"),
    AURORA_NIGHT("极光夜"),
    SUNSET_GLOW("落日暮霞"),
    OBSIDIAN_MINIMAL("曜石极简"),
    MOUNTAIN_INK("远山青黛")
}

@Serializable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePreset: AppThemePreset = AppThemePreset.MIST_BLUE,
    val glassBlurDp: Float = 18f,
    val glassCardOpacity: Float = 0.74f,
    val customWallpaperPath: String = "",
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val qweatherApiKey: String = "",
    val qweatherApiHost: String = "",
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val morningWeatherAlertEnabled: Boolean = false,
    val morningWeatherHour: Int = 7,
    val morningWeatherMinute: Int = 0,
    val weatherAnimationEnabled: Boolean = true,
    val dynamicWeatherIconEnabled: Boolean = true,
    val optionalTabOrder: List<String> = DEFAULT_OPTIONAL_TABS,
    val hiddenTabs: List<String> = emptyList()
) {
    val isQWeatherConfigured: Boolean
        get() = qweatherApiKey.isNotBlank() && qweatherApiHost.isNotBlank()

    companion object {
        val DEFAULT_OPTIONAL_TABS: List<String> = listOf("calendar", "anniversary", "notes", "alarm")
    }
}
