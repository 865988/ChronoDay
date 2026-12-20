package com.chronoday.app.di

import android.content.Context
import com.chronoday.app.data.local.ChronoDayDatabase
import com.chronoday.app.data.location.DeviceLocationProvider
import com.chronoday.app.data.preferences.UserPreferencesRepository
import com.chronoday.app.data.remote.openmeteo.OpenMeteoApi
import com.chronoday.app.data.remote.openmeteo.OpenMeteoDataSource
import com.chronoday.app.data.remote.qweather.QWeatherApi
import com.chronoday.app.data.remote.qweather.QWeatherDataSource
import com.chronoday.app.data.repository.AnniversaryRepository
import com.chronoday.app.data.repository.CityRepository
import com.chronoday.app.data.repository.RoomWeatherCacheStore
import com.chronoday.app.data.repository.WeatherRepository
import com.chronoday.app.domain.anniversary.AnniversaryCalculator
import com.chronoday.app.domain.backup.BackupManager
import com.chronoday.app.domain.calendar.LunarCalendarEngine
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    private val qWeatherApi: QWeatherApi = retrofit.create(QWeatherApi::class.java)
    private val openMeteoApi: OpenMeteoApi = retrofit.create(OpenMeteoApi::class.java)

    private val qWeatherDataSource = QWeatherDataSource(qWeatherApi)

    val database: ChronoDayDatabase = ChronoDayDatabase.getInstance(appContext)
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val anniversaryRepository: AnniversaryRepository = AnniversaryRepository(database.anniversaryDao())
    val alarmRepository: com.chronoday.app.data.repository.AlarmRepository =
        com.chronoday.app.data.repository.AlarmRepository(database.alarmDao())
    val noteRepository: com.chronoday.app.data.repository.NoteRepository =
        com.chronoday.app.data.repository.NoteRepository(database.noteDao(), database.noteTemplateDao())
    val cityRepository: CityRepository = CityRepository(database.cityDao())
    val weatherRepository: WeatherRepository = WeatherRepository(
        qWeatherSource = qWeatherDataSource,
        openMeteoSource = OpenMeteoDataSource(openMeteoApi),
        cacheStore = RoomWeatherCacheStore(database.weatherCacheDao())
    )
    val locationProvider: DeviceLocationProvider = DeviceLocationProvider(
        context = appContext,
        okHttpClient = okHttpClient,
        qWeatherSource = qWeatherDataSource
    )
    val appUpdateRepository: com.chronoday.app.data.update.AppUpdateRepository =
        com.chronoday.app.data.update.AppUpdateRepository(okHttpClient)

    val lunarCalendarEngine: LunarCalendarEngine = run {
        val rawHolidays = runCatching {
            appContext.assets.open("china_holidays.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        LunarCalendarEngine.fromHolidayJson(rawHolidays)
    }

    val alarmScheduleCalculator: com.chronoday.app.domain.alarm.AlarmScheduleCalculator =
        com.chronoday.app.domain.alarm.AlarmScheduleCalculator(lunarCalendarEngine)
    val anniversaryCalculator: AnniversaryCalculator = AnniversaryCalculator(lunarCalendarEngine)
    val backupManager: BackupManager = BackupManager()
}
