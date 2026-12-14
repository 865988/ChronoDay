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
import androidx.glance.layout.fillMaxWidth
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
import com.chronoday.app.ui.components.aqiColor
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
        val appWidgetId = runCatching {
            androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(id)
        }.getOrDefault(-1)
        val boundCityId = WeatherWidgetStore.getCityId(context, appWidgetId)
        val targetCity = if (boundCityId > 0L) {
            app.container.cityRepository.getAllOnce().firstOrNull { it.id == boundCityId }
                ?: app.container.cityRepository.getDefaultCityOrNull()
        } else {
            app.container.cityRepository.getDefaultCityOrNull()
        }
        val prefs = app.container.preferencesRepository.getPreferencesOnce()
        val palette = resolveWidgetThemePalette(context, prefs)
        val weather = if (targetCity != null) {
            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                app.container.weatherRepository.getWeather(targetCity, prefs, forceRefresh = false).getOrNull()
            } ?: app.container.weatherRepository.getCachedWeather(targetCity.id)
        } else {
            null
        }

        provideContent {
            GlanceTheme {
                WeatherDateWidgetContent(
                    context = context,
                    dayInfo = dayInfo,
                    cityName = targetCity?.name ?: "点击定位",
                    locationDetail = targetCity?.locationDetail.orEmpty(),
                    weather = weather,
                    unit = prefs.temperatureUnit,
                    palette = palette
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
    locationDetail: String,
    weather: WeatherBundle?,
    unit: TemperatureUnit,
    palette: WidgetThemePalette
) {
    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(MainActivity.EXTRA_START_TAB, "weather")
    }
    val todayDaily = weather?.daily?.firstOrNull()
    val nextHours = weather?.hourly?.take(4).orEmpty()

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(ColorProvider(palette.cardBackground))
            .clickable(actionStartActivity(openIntent))
            .padding(horizontal = 15.dp, vertical = 12.dp)
    ) {
        // 1. 顶栏：城市/社区定位 + AQI 徽章 + 刷新按钮
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                val locLine = buildString {
                    append(weather?.cityName ?: cityName)
                    if (locationDetail.isNotBlank()) {
                        append(" · ")
                        append(locationDetail.substringAfter(" · ", locationDetail))
                    }
                }
                Text(
                    text = locLine,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            weather?.airQuality?.let { air ->
                val airTint = aqiColor(air.aqi)
                Text(
                    text = "${air.category} ${air.aqi}",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = GlanceModifier
                        .cornerRadius(9.dp)
                        .background(ColorProvider(airTint.copy(alpha = 0.88f)))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
            }
            Text(
                text = "↻",
                style = TextStyle(
                    color = ColorProvider(palette.accent),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier
                    .cornerRadius(9.dp)
                    .background(ColorProvider(palette.subtlePillBg))
                    .clickable(actionRunCallback<RefreshWeatherWidgetAction>())
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // 2. 中间核心区：左日期农历 + 右核心气温
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${dayInfo.date.monthValue}月${dayInfo.date.dayOfMonth}日",
                        style = TextStyle(
                            color = ColorProvider(palette.textPrimary),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = dayInfo.weekDayText,
                        style = TextStyle(
                            color = ColorProvider(palette.textSecondary),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "农历 ${dayInfo.lunarMonthDayText}",
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(palette.textSecondary),
                            fontSize = 11.sp
                        )
                    )
                    val extra = dayInfo.festivals.firstOrNull() ?: dayInfo.solarTerm
                    if (!extra.isNullOrBlank()) {
                        Spacer(modifier = GlanceModifier.width(5.dp))
                        Text(
                            text = extra,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(palette.accentPillText),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = GlanceModifier
                                .cornerRadius(7.dp)
                                .background(ColorProvider(palette.accentPillBg))
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                val tempText = weather?.let { formatTempShort(it.current.tempC, unit) } ?: "--°"
                Text(
                    text = tempText,
                    style = TextStyle(
                        color = ColorProvider(palette.accent),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                val rangeStr = todayDaily?.let {
                    " · ${formatTempShort(it.tempMinC, unit)}~${formatTempShort(it.tempMaxC, unit)}"
                }.orEmpty()
                Text(
                    text = (weather?.current?.conditionText ?: "点击刷新") + rangeStr,
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // 3. 底部信息条：未来 4 小时预报小卡片（无逐小时数据时回退展示体感/湿度/风力）
        if (nextHours.isNotEmpty()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                nextHours.forEachIndexed { idx, h ->
                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .cornerRadius(12.dp)
                            .background(ColorProvider(palette.subtlePillBg))
                            .padding(vertical = 5.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = h.displayHour,
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(palette.textSecondary),
                                fontSize = 10.sp
                            )
                        )
                        Text(
                            text = "${formatTempShort(h.tempC, unit)} ${h.conditionText.take(2)}",
                            maxLines = 1,
                            style = TextStyle(
                                color = ColorProvider(palette.textPrimary),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    if (idx < nextHours.lastIndex) {
                        Spacer(modifier = GlanceModifier.width(6.dp))
                    }
                }
            }
        } else if (weather != null) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(12.dp)
                    .background(ColorProvider(palette.subtlePillBg))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val c = weather.current
                val wind = if (c.windDir.isNotBlank() || c.windScale.isNotBlank()) {
                    "${c.windDir}${if (c.windScale.isNotBlank()) "${c.windScale}级" else ""}"
                } else {
                    "${c.windSpeedKmh.toInt()}km/h"
                }
                Text(
                    text = "体感 ${formatTempShort(c.feelsLikeC, unit)}   ·   湿度 ${c.humidityPercent}%   ·   $wind",
                    maxLines = 1,
                    style = TextStyle(
                        color = ColorProvider(palette.textSecondary),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }
    }
}

private fun formatTempShort(tempC: Double, unit: TemperatureUnit): String {
    val value = if (unit == TemperatureUnit.FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
    return "${value.roundToInt()}°"
}

class WeatherDateWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherDateWidget()

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { WeatherWidgetStore.remove(context, it) }
    }
}
