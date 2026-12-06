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
enum class HomeCalendarRange(val label: String) {
    DAY("一天"),
    WEEK("一周"),
    MONTH("一个月")
}

@Serializable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val temperatureUnit: TemperatureUnit = TemperatureUnit.CELSIUS,
    val homeCalendarRange: HomeCalendarRange = HomeCalendarRange.WEEK,
    val qweatherApiKey: String = "",
    val qweatherApiHost: String = "devapi.qweather.com",
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val morningWeatherAlertEnabled: Boolean = false,
    val morningWeatherHour: Int = 7,
    val weatherAnimationEnabled: Boolean = true,
    val dynamicWeatherIconEnabled: Boolean = true
) {
    val isQWeatherConfigured: Boolean
        get() = qweatherApiKey.isNotBlank() && qweatherApiHost.isNotBlank()
}
