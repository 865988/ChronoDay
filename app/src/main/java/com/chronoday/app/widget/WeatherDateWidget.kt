package com.chronoday.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.chronoday.app.ChronoDayApplication
import com.chronoday.app.MainActivity
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherBundle
import java.time.LocalDate
import kotlin.math.roundToInt

class WeatherDateWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ChronoDayApplication
        val today = LocalDate.now()
        val dayInfo = app.container.lunarCalendarEngine.getDayInfo(today, true, today)
        val defaultCity = app.container.cityRepository.ensureDefaultCity()
        val prefs = app.container.preferencesRepository.getPreferencesOnce()
        val weather = app.container.weatherRepository.getCachedWeather(defaultCity.id)

        provideContent {
            GlanceTheme {
                WeatherDateWidgetContent(
                    context = context,
                    dayInfo = dayInfo,
                    cityName = defaultCity.name,
                    weather = weather,
                    unit = prefs.temperatureUnit
                )
            }
        }
    }
}

@Composable
private fun WeatherDateWidgetContent(
    context: Context,
    dayInfo: CalendarDayInfo,
    cityName: String,
    weather: WeatherBundle?,
    unit: TemperatureUnit
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, "home")
    }

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(ColorProvider(Color(0xFF1E3A8A)))
            .clickable(actionStartActivity(openIntent))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 左侧：今日公历 + 农历 + 节气/节日
        Column(
            modifier = GlanceModifier.defaultWeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${dayInfo.date.monthValue}月${dayInfo.date.dayOfMonth}日 ${dayInfo.weekDayText}",
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = "农历 ${dayInfo.lunarMonthDayText}",
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.88f)),
                    fontSize = 13.sp
                )
            )
            val extra = dayInfo.festivals.firstOrNull() ?: dayInfo.solarTerm ?: dayInfo.lunarYearText
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = extra,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color(0xFF93C5FD)),
                    fontSize = 12.sp
                )
            )
        }

        Spacer(modifier = GlanceModifier.width(12.dp))

        // 右侧：当前城市实时天气
        Column(
            horizontalAlignment = Alignment.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = weather?.cityName ?: cityName,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.85f)),
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            val tempText = weather?.let { formatTempShort(it.current.tempC, unit) } ?: "--°"
            Text(
                text = tempText,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = weather?.current?.conditionText ?: "点击刷新天气",
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.85f)),
                    fontSize = 12.sp
                )
            )
        }
    }
}

private fun formatTempShort(tempC: Double, unit: TemperatureUnit): String {
    val value = if (unit == TemperatureUnit.FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
    return "${value.roundToInt()}°"
}

class WeatherDateWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherDateWidget()
}
