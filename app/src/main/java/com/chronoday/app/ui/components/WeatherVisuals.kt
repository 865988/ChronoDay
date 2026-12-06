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
        listOf(Color(0xFF222A3A), Color(0xFF33415C), Color(0xFF4A5378))
    } else {
        when (this) {
            WeatherCondition.CLEAR -> listOf(Color(0xFF5C87AB), Color(0xFF7AA7C7), Color(0xFFA2C6DC))
            WeatherCondition.PARTLY_CLOUDY -> listOf(Color(0xFF668BA8), Color(0xFF85AAC4), Color(0xFFAEC8DA))
            WeatherCondition.CLOUDY -> listOf(Color(0xFF6D7B8D), Color(0xFF8896A8), Color(0xFFA8B5C4))
            WeatherCondition.FOG -> listOf(Color(0xFF7E8C99), Color(0xFF9BA8B4), Color(0xFFBDC7D0))
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN ->
                listOf(Color(0xFF465E75), Color(0xFF5C7B96), Color(0xFF7A99B3))
            WeatherCondition.THUNDERSTORM -> listOf(Color(0xFF3D3B5E), Color(0xFF58537E), Color(0xFF74729B))
            WeatherCondition.SNOW -> listOf(Color(0xFF6C8EAC), Color(0xFF8FAEC8), Color(0xFFB7CDE0))
            WeatherCondition.WINDY, WeatherCondition.UNKNOWN -> listOf(Color(0xFF5B8388), Color(0xFF779EA3), Color(0xFF9EBDC1))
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

fun formatUpdateTime(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    return formatter.format(Instant.ofEpochMilli(epochMs))
}
