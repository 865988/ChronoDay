package com.chronoday.app.domain.weather

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.chronoday.app.domain.model.WeatherCondition

/**
 * 动态桌面图标样式：与 AndroidManifest.xml 中的 <activity-alias> 一一对应。
 */
enum class WeatherIconStyle(val aliasClassName: String) {
    DEFAULT("com.chronoday.app.MainActivityDefault"),   // 雨过天晴（太阳+白云，默认）
    SUNNY("com.chronoday.app.MainActivitySunny"),       // 晴天
    NIGHT("com.chronoday.app.MainActivityNight"),       // 晴夜
    CLOUDY("com.chronoday.app.MainActivityCloudy"),     // 阴天
    RAIN("com.chronoday.app.MainActivityRain"),         // 雨天
    THUNDER("com.chronoday.app.MainActivityThunder"),   // 雷阵雨
    SNOW("com.chronoday.app.MainActivitySnow"),         // 雪天
    FOG("com.chronoday.app.MainActivityFog");           // 雾霾/大风

    companion object {
        fun fromWeather(condition: WeatherCondition, isDay: Boolean): WeatherIconStyle {
            return when (condition) {
                WeatherCondition.CLEAR -> if (isDay) SUNNY else NIGHT
                WeatherCondition.PARTLY_CLOUDY -> if (isDay) DEFAULT else NIGHT
                WeatherCondition.CLOUDY -> CLOUDY
                WeatherCondition.DRIZZLE,
                WeatherCondition.RAIN,
                WeatherCondition.HEAVY_RAIN -> RAIN
                WeatherCondition.THUNDERSTORM -> THUNDER
                WeatherCondition.SNOW -> SNOW
                WeatherCondition.FOG,
                WeatherCondition.WINDY -> FOG
                WeatherCondition.UNKNOWN -> DEFAULT
            }
        }
    }
}

/**
 * 管理 App 桌面图标的动态切换。
 *
 * 安全策略：
 * 1. 先检查目标 alias 是否已经是唯一启用状态，若无变化则完全不调用 PackageManager，零闪烁。
 * 2. 先启用目标 alias，再禁用其他 alias，全程携带 DONT_KILL_APP，防止应用闪退或图标丢失。
 */
object DynamicAppIconManager {

    @Volatile
    private var pendingStyle: WeatherIconStyle? = null

    /**
     * 记录待切换的图标样式（适合在前台拉取天气后调用，等用户切回桌面 onStop 时再真正生效，避免前台闪烁）。
     */
    fun scheduleIconForWeather(
        condition: WeatherCondition,
        isDay: Boolean,
        enabled: Boolean
    ) {
        pendingStyle = if (enabled) {
            WeatherIconStyle.fromWeather(condition, isDay)
        } else {
            WeatherIconStyle.DEFAULT
        }
    }

    /**
     * 在 Activity 进入后台（onStop）时应用挂起的图标切换。
     */
    fun applyPendingIfNeeded(context: Context) {
        val target = pendingStyle ?: return
        pendingStyle = null
        applyStyle(context, target)
    }

    /**
     * 立即应用指定天气对应的图标（适合后台 Worker 刷新或用户在设置页关闭动态图标时调用）。
     */
    fun applyForWeatherNow(
        context: Context,
        condition: WeatherCondition,
        isDay: Boolean,
        enabled: Boolean
    ) {
        val target = if (enabled) {
            WeatherIconStyle.fromWeather(condition, isDay)
        } else {
            WeatherIconStyle.DEFAULT
        }
        pendingStyle = null
        applyStyle(context, target)
    }

    fun resetToDefaultNow(context: Context) {
        pendingStyle = null
        applyStyle(context, WeatherIconStyle.DEFAULT)
    }

    fun applyStyle(context: Context, target: WeatherIconStyle) {
        runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName

            val targetComp = ComponentName(pkg, target.aliasClassName)
            val alreadyMatches = WeatherIconStyle.entries.all { style ->
                val comp = ComponentName(pkg, style.aliasClassName)
                val state = pm.getComponentEnabledSetting(comp)
                val isEffectivelyEnabled = when (state) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                    else -> style == WeatherIconStyle.DEFAULT
                }
                isEffectivelyEnabled == (style == target)
            }
            if (alreadyMatches) return

            // 1. 先启用目标 alias，确保任何时刻都至少存在一个桌面入口
            pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // 2. 再禁用其他所有 alias
            WeatherIconStyle.entries
                .filter { it != target }
                .forEach { other ->
                    val otherComp = ComponentName(pkg, other.aliasClassName)
                    val curState = pm.getComponentEnabledSetting(otherComp)
                    if (curState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            otherComp,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
        }
    }
}
