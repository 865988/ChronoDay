package com.chronoday.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.FilterDrama
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.NightlightRound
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

fun WeatherCondition.toGradientBrush(isDay: Boolean = true): Brush {
    val colors = if (!isDay) {
        listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF312E81))
    } else {
        when (this) {
            WeatherCondition.CLEAR -> listOf(Color(0xFF1D4ED8), Color(0xFF2563EB), Color(0xFF38BDF8))
            WeatherCondition.PARTLY_CLOUDY -> listOf(Color(0xFF2563EB), Color(0xFF3B82F6), Color(0xFF64748B))
            WeatherCondition.CLOUDY -> listOf(Color(0xFF475569), Color(0xFF64748B), Color(0xFF94A3B8))
            WeatherCondition.FOG -> listOf(Color(0xFF64748B), Color(0xFF94A3B8), Color(0xFFCBD5E1))
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN ->
                listOf(Color(0xFF1E3A5F), Color(0xFF2B5876), Color(0xFF4E4376))
            WeatherCondition.THUNDERSTORM -> listOf(Color(0xFF1E1B4B), Color(0xFF312E81), Color(0xFF475569))
            WeatherCondition.SNOW -> listOf(Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFF93C5FD))
            WeatherCondition.WINDY, WeatherCondition.UNKNOWN -> listOf(Color(0xFF0F766E), Color(0xFF0284C7))
        }
    }
    return Brush.linearGradient(colors)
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
