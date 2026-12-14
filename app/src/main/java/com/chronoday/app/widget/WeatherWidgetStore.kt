package com.chronoday.app.widget

import android.content.Context

/**
 * 记录每个桌面天气小组件实例（appWidgetId）绑定的城市 ID：
 * - 值为 CITY_ID_DEFAULT (-1L) 或未设置时，跟随 App 默认/当前定位城市；
 * - 值为具体 cityId (> 0L) 时，固定展示该城市的天气（支持桌面同时挂多个城市）。
 */
object WeatherWidgetStore {
    private const val PREF_NAME = "chronoday_weather_widget_bindings"
    const val CITY_ID_DEFAULT = -1L

    fun getCityId(context: Context, appWidgetId: Int): Long {
        if (appWidgetId <= 0) return CITY_ID_DEFAULT
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return sp.getLong(key(appWidgetId), CITY_ID_DEFAULT)
    }

    fun setCityId(context: Context, appWidgetId: Int, cityId: Long) {
        if (appWidgetId <= 0) return
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().putLong(key(appWidgetId), cityId).apply()
    }

    fun remove(context: Context, appWidgetId: Int) {
        if (appWidgetId <= 0) return
        val sp = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        sp.edit().remove(key(appWidgetId)).apply()
    }

    private fun key(appWidgetId: Int) = "widget_city_$appWidgetId"
}
