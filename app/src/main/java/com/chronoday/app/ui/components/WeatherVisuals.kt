package com.chronoday.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Waves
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
    WeatherCondition.FOG -> Icons.Rounded.Waves
    WeatherCondition.DRIZZLE -> Icons.Rounded.WaterDrop
    WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> Icons.Rounded.WaterDrop
    WeatherCondition.THUNDERSTORM -> Icons.Rounded.Thunderstorm
    WeatherCondition.SNOW -> Icons.Rounded.AcUnit
    WeatherCondition.WINDY -> Icons.Rounded.Air
    WeatherCondition.UNKNOWN -> Icons.Rounded.Cloud
}

fun WeatherCondition.toIconTint(isDay: Boolean = true): Color = when (this) {
    WeatherCondition.CLEAR -> if (isDay) Color(0xFFD9A05B) else Color(0xFF9399C7)
    WeatherCondition.PARTLY_CLOUDY -> Color(0xFF7BA4C2)
    WeatherCondition.CLOUDY -> Color(0xFF8492A6)
    WeatherCondition.FOG -> Color(0xFF9AA7B5)
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> Color(0xFF5D89A8)
    WeatherCondition.THUNDERSTORM -> Color(0xFF8375A8)
    WeatherCondition.SNOW -> Color(0xFF86AFC9)
    WeatherCondition.WINDY -> Color(0xFF6B9C95)
    WeatherCondition.UNKNOWN -> Color(0xFF8492A6)
}

fun WeatherCondition.toGradientBrush(isDay: Boolean = true): Brush {
    val colors = if (!isDay) {
        listOf(Color(0xFF1E2636), Color(0xFF2D3B55), Color(0xFF424C70))
    } else {
        when (this) {
            WeatherCondition.CLEAR -> listOf(Color(0xFF3E6C96), Color(0xFF5586B2), Color(0xFF76A5CC))
            WeatherCondition.PARTLY_CLOUDY -> listOf(Color(0xFF4A6E8E), Color(0xFF6085A6), Color(0xFF7FA1BF))
            WeatherCondition.CLOUDY -> listOf(Color(0xFF4F5E70), Color(0xFF647488), Color(0xFF7E8EA1))
            WeatherCondition.FOG -> listOf(Color(0xFF51606E), Color(0xFF667684), Color(0xFF7F8F9C))
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN ->
                listOf(Color(0xFF3A5167), Color(0xFF4E6B86), Color(0xFF6988A3))
            WeatherCondition.THUNDERSTORM -> listOf(Color(0xFF353354), Color(0xFF4D4873), Color(0xFF686590))
            WeatherCondition.SNOW -> listOf(Color(0xFF4C6D8E), Color(0xFF6384A5), Color(0xFF80A0BF))
            WeatherCondition.WINDY, WeatherCondition.UNKNOWN -> listOf(Color(0xFF446B70), Color(0xFF5C8489), Color(0xFF78A0A5))
        }
    }
    return Brush.linearGradient(colors)
}

fun aqiColor(aqi: Int): Color = when {
    aqi <= 50 -> Color(0xFF639A7E)
    aqi <= 100 -> Color(0xFFC9A65B)
    aqi <= 150 -> Color(0xFFD18E63)
    aqi <= 200 -> Color(0xFFC47279)
    aqi <= 300 -> Color(0xFF9477A8)
    else -> Color(0xFF8F5B63)
}

fun lifeIndexVisual(type: String): Pair<ImageVector, Color> = when (type) {
    "1" -> Icons.AutoMirrored.Rounded.DirectionsRun to Color(0xFF649488)    // 运动
    "2" -> Icons.Rounded.DirectionsCar to Color(0xFF5E89A6)    // 洗车
    "3" -> Icons.Rounded.Checkroom to Color(0xFF897BA8)        // 穿衣
    "5", "16" -> Icons.Rounded.WbSunny to Color(0xFFC9985A)    // 紫外线 / 防晒
    "8" -> Icons.Rounded.SentimentSatisfied to Color(0xFF67967B) // 舒适度
    "9" -> Icons.Rounded.HealthAndSafety to Color(0xFFC27986)  // 感冒
    "10" -> Icons.Rounded.Air to Color(0xFF6A8CAB)             // 空气扩散
    else -> Icons.Rounded.Spa to Color(0xFF6A99A1)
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

private val UPDATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

fun formatUpdateTime(epochMs: Long): String {
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(UPDATE_TIME_FORMATTER)
}
