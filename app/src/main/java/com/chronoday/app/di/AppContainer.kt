package com.chronoday.app.di

import android.content.Context
import com.chronoday.app.data.local.ChronoDayDatabase
import com.chronoday.app.data.location.DeviceLocationProvider
import com.chronoday.app.data.preferences.UserPreferencesRepository
import com.chronoday.app.data.remote.openmeteo.OpenMeteoApi
import com.chronoday.app.data.remote.openmeteo.OpenMeteoDataSource
import com.chronoday.app.data.remote.qweather.QWeatherApi
import com.chronoday.app.data.remote.qweather.QWeatherDataSource
import com.chronoday.app.data.repository.AlarmRepository
import com.chronoday.app.data.repository.AnniversaryRepository
import com.chronoday.app.data.repository.CityRepository
import com.chronoday.app.data.repository.NoteRepository
import com.chronoday.app.data.repository.RoomWeatherCacheStore
import com.chronoday.app.data.repository.WeatherRepository
import com.chronoday.app.data.update.AppUpdateRepository
import com.chronoday.app.domain.alarm.AlarmScheduleCalculator
import com.chronoday.app.domain.anniversary.AnniversaryCalculator
import com.chronoday.app.domain.backup.BackupManager
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * 依赖容器：所有重型组件（OkHttp、Retrofit、Room、assets 节假日解析、各 Repository）均采用懒加载，
 * 避免在 Application.onCreate 主线程集中初始化，显著缩短冷启动首帧耗时。
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val json by lazy(LazyThreadSafetyMode.PUBLICATION) {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
    }

    val okHttpClient: OkHttpClient by lazy(LazyThreadSafetyMode.PUBLICATION) {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit: Retrofit by lazy(LazyThreadSafetyMode.PUBLICATION) {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    private val qWeatherApi: QWeatherApi by lazy(LazyThreadSafetyMode.PUBLICATION) {
        retrofit.create(QWeatherApi::class.java)
    }

    private val openMeteoApi: OpenMeteoApi by lazy(LazyThreadSafetyMode.PUBLICATION) {
        retrofit.create(OpenMeteoApi::class.java)
    }

    private val qWeatherDataSource by lazy(LazyThreadSafetyMode.PUBLICATION) {
        QWeatherDataSource(qWeatherApi)
    }

    val database: ChronoDayDatabase by lazy(LazyThreadSafetyMode.PUBLICATION) {
        ChronoDayDatabase.getInstance(appContext)
    }

    val preferencesRepository: UserPreferencesRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        UserPreferencesRepository(appContext)
    }

    val anniversaryRepository: AnniversaryRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AnniversaryRepository(database.anniversaryDao())
    }

    val alarmRepository: AlarmRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AlarmRepository(database.alarmDao())
    }

    val noteRepository: NoteRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        NoteRepository(database.noteDao(), database.noteTemplateDao())
    }

    val cityRepository: CityRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        CityRepository(database.cityDao())
    }

    val weatherRepository: WeatherRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        WeatherRepository(
            qWeatherSource = qWeatherDataSource,
            openMeteoSource = OpenMeteoDataSource(openMeteoApi),
            cacheStore = RoomWeatherCacheStore(database.weatherCacheDao())
        )
    }

    val locationProvider: DeviceLocationProvider by lazy(LazyThreadSafetyMode.PUBLICATION) {
        DeviceLocationProvider(
            context = appContext,
            okHttpClient = okHttpClient,
            qWeatherSource = qWeatherDataSource
        )
    }

    val appUpdateRepository: AppUpdateRepository by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AppUpdateRepository(okHttpClient)
    }

    val lunarCalendarEngine: LunarCalendarEngine by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val rawHolidays = runCatching {
            appContext.assets.open("china_holidays.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        LunarCalendarEngine.fromHolidayJson(rawHolidays)
    }

    val alarmScheduleCalculator: AlarmScheduleCalculator by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AlarmScheduleCalculator(lunarCalendarEngine)
    }

    val anniversaryCalculator: AnniversaryCalculator by lazy(LazyThreadSafetyMode.PUBLICATION) {
        AnniversaryCalculator(lunarCalendarEngine)
    }

    val backupManager: BackupManager by lazy(LazyThreadSafetyMode.PUBLICATION) {
        BackupManager()
    }

    val webDavSyncClient: com.chronoday.app.data.sync.WebDavSyncClient by lazy(LazyThreadSafetyMode.PUBLICATION) {
        com.chronoday.app.data.sync.WebDavSyncClient(okHttpClient)
    }
}
