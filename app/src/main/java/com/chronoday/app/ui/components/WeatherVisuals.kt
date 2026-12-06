package com.chronoday.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherCondition
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

fun WeatherCondition.toIcon(isDay: Boolean = true): ImageVector = when (this) {
    WeatherCondition.CLEAR -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.NightlightRound
    WeatherCondition.PARTLY_CLOUDY -> Icons.Rounded.FilterDrama
    WeatherCondition.CLOUDY -> Icons.Rounded.Cloud
    WeatherCondition.FOG -> Icons.Rounded.BlurOn
    WeatherCondition.DRIZZLE -> Icons.Rounded.Grain
    WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> Icons.Rounded.WaterDrop
    WeatherCondition.THUNDERSTORM -> Icons.Rounded.Thunderstorm
    WeatherCondition.SNOW -> Icons.Rounded.AcUnit
    WeatherCondition.WINDY -> Icons.Rounded.Air
    WeatherCondition.UNKNOWN -> Icons.Rounded.Cloud
}

fun WeatherCondition.toIconTint(isDay: Boolean = true): Color = when (this) {
    WeatherCondition.CLEAR -> if (isDay) Color(0xFFF59E0B) else Color(0xFF818CF8)
    WeatherCondition.PARTLY_CLOUDY -> Color(0xFF38BDF8)
    WeatherCondition.CLOUDY -> Color(0xFF64748B)
    WeatherCondition.FOG -> Color(0xFF94A3B8)
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> Color(0xFF0284C7)
    WeatherCondition.THUNDERSTORM -> Color(0xFF7C3AED)
    WeatherCondition.SNOW -> Color(0xFF60A5FA)
    WeatherCondition.WINDY -> Color(0xFF0D9488)
    WeatherCondition.UNKNOWN -> Color(0xFF64748B)
}

fun WeatherCondition.toGradientBrush(isDay: Boolean = true): Brush {
    val colors = if (!isDay) {
        listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF4338CA))
    } else {
        when (this) {
            WeatherCondition.CLEAR -> listOf(Color(0xFF1D7AFC), Color(0xFF2CA8FF), Color(0xFF38D9F5))
            WeatherCondition.PARTLY_CLOUDY -> listOf(Color(0xFF2563EB), Color(0xFF38BDF8), Color(0xFF60A5FA))
            WeatherCondition.CLOUDY -> listOf(Color(0xFF475569), Color(0xFF64748B), Color(0xFF7DD3FC))
            WeatherCondition.FOG -> listOf(Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFFBAE6FD))
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN ->
                listOf(Color(0xFF1E3A5F), Color(0xFF1D4ED8), Color(0xFF0284C7))
            WeatherCondition.THUNDERSTORM -> listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF3B82F6))
            WeatherCondition.SNOW -> listOf(Color(0xFF2563EB), Color(0xFF60A5FA), Color(0xFFA5F3FC))
            WeatherCondition.WINDY, WeatherCondition.UNKNOWN -> listOf(Color(0xFF0F766E), Color(0xFF0284C7), Color(0xFF38BDF8))
        }
    }
    return Brush.linearGradient(colors)
}

fun aqiColor(aqi: Int): Color = when {
    aqi <= 50 -> Color(0xFF16A34A)
    aqi <= 100 -> Color(0xFFEAB308)
    aqi <= 150 -> Color(0xFFF97316)
    aqi <= 200 -> Color(0xFFEF4444)
    aqi <= 300 -> Color(0xFF9333EA)
    else -> Color(0xFF991B1B)
}

fun lifeIndexVisual(type: String): Pair<ImageVector, Color> = when (type) {
    "1" -> Icons.AutoMirrored.Rounded.DirectionsRun to Color(0xFF0D9488)    // 运动
    "2" -> Icons.Rounded.DirectionsCar to Color(0xFF0284C7)    // 洗车
    "3" -> Icons.Rounded.Checkroom to Color(0xFF7C3AED)        // 穿衣
    "5", "16" -> Icons.Rounded.WbSunny to Color(0xFFF59E0B)    // 紫外线 / 防晒
    "8" -> Icons.Rounded.SentimentSatisfied to Color(0xFF16A34A) // 舒适度
    "9" -> Icons.Rounded.HealthAndSafety to Color(0xFFE11D48)  // 感冒
    "10" -> Icons.Rounded.Air to Color(0xFF2563EB)             // 空气扩散
    else -> Icons.Rounded.Spa to Color(0xFF0EA5E9)
}

fun formatTemperature(tempC: Double, unit: TemperatureUnit, withUnit: Boolean = false): String {
    val converted = if (unit == TemperatureUnit.FAHRENHEIT) {
        tempC * 9.0 / 5.0 + 32.0
    } else {
        tempC
    }
    val rounded = converted.roundToInt()
    return if (withUnit) "$rounded${unit.symbol}" else "$rounded°"
}

fun formatUpdateTime(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs))
}
