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
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import com.chronoday.app.R
import com.chronoday.app.domain.model.CalendarDayInfo
import com.chronoday.app.domain.model.TemperatureUnit
import com.chronoday.app.domain.model.WeatherBundle
import com.chronoday.app.worker.WorkScheduler
import java.time.LocalDate
import kotlin.math.roundToInt

class RefreshWeatherWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WorkScheduler.triggerImmediateWidgetRefresh(context, forceRefresh = true)
    }
}

class WeatherDateWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ChronoDayApplication
        val today = LocalDate.now()
        val dayInfo = app.container.lunarCalendarEngine.getDayInfo(today, true, today)
        val defaultCity = app.container.cityRepository.getDefaultCityOrNull()
        val prefs = app.container.preferencesRepository.getPreferencesOnce()
        val weather = if (defaultCity != null) {
            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                app.container.weatherRepository.getWeather(defaultCity, prefs, forceRefresh = false).getOrNull()
            } ?: app.container.weatherRepository.getCachedWeather(defaultCity.id)
        } else {
            null
        }

        provideContent {
            GlanceTheme {
                WeatherDateWidgetContent(
                    context = context,
                    dayInfo = dayInfo,
                    cityName = defaultCity?.name ?: "点击定位",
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
        putExtra(MainActivity.EXTRA_START_TAB, "weather")
    }
    val todayDaily = weather?.daily?.firstOrNull()

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_sky_gradient))
            .clickable(actionStartActivity(openIntent))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
                    color = ColorProvider(Color.White.copy(alpha = 0.9f)),
                    fontSize = 13.sp
                )
            )
            val extra = dayInfo.festivals.firstOrNull() ?: dayInfo.solarTerm ?: dayInfo.lunarYearText
            Spacer(modifier = GlanceModifier.height(4.dp))
            Text(
                text = extra,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color(0xFFFEF08A)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }

        Spacer(modifier = GlanceModifier.width(10.dp))

        Column(
            horizontalAlignment = Alignment.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = weather?.cityName ?: cityName,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color.White.copy(alpha = 0.9f)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(8.dp)
                        .background(ColorProvider(Color.White.copy(alpha = 0.2f)))
                        .clickable(actionRunCallback<RefreshWeatherWidgetAction>())
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Spacer(modifier = GlanceModifier.height(2.dp))
            val tempText = weather?.let { formatTempShort(it.current.tempC, unit) } ?: "--°"
            Text(
                text = tempText,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
            )
            val rangeStr = todayDaily?.let {
                " ${formatTempShort(it.tempMinC, unit)}~${formatTempShort(it.tempMaxC, unit)}"
            }.orEmpty()
            Text(
                text = (weather?.current?.conditionText ?: "点击刷新") + rangeStr,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(Color.White.copy(alpha = 0.88f)),
                    fontSize = 11.sp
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
