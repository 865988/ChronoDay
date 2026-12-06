package com.chronoday.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.chronoday.app.data.remote.qweather.QWeatherRemoteSource
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import kotlin.coroutines.resume

@Serializable
private data class BigDataCloudGeoResponse(
    val city: String = "",
    val locality: String = "",
    val principalSubdivision: String = "",
    val countryName: String = ""
)

@Serializable
private data class IpWhoIsResponse(
    val success: Boolean = false,
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

/**
 * 三层高可靠定位提供器（适配国内外安卓设备，无需 Google Play Services）：
 * 1. 硬件定位：并发竞争请求 NETWORK / GPS / FUSED，优先取新鲜定位；
 * 2. 中文逆地理：优先和风天气 GeoAPI（若已配置）→ 系统 Geocoder → BigDataCloud 中文逆地理接口；
 * 3. IP 城市兜底：室内无 GPS/基站信号超时或无定位权限时，自动通过公网 IP 获取所在城市与经纬度。
 */
class DeviceLocationProvider(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val qWeatherSource: QWeatherRemoteSource
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCity(
        prefs: UserPreferences = UserPreferences(),
        allowIpFallback: Boolean = true
    ): Result<City> {
        if (hasLocationPermission()) {
            val hwLocation = acquireHardwareLocation()
            if (hwLocation != null) {
                val city = resolveCityFromCoordinates(
                    lat = hwLocation.latitude,
                    lon = hwLocation.longitude,
                    prefs = prefs
                )
                return Result.success(city)
            }
        }

        if (allowIpFallback) {
            val ipCity = resolveCityByIp(prefs)
            if (ipCity != null) {
                return Result.success(ipCity)
            }
        }

        val reason = if (!hasLocationPermission()) {
            "未授予位置权限，且网络 IP 定位不可用"
        } else {
            "无法获取当前位置，请检查定位开关与网络后重试"
        }
        return Result.failure(IllegalStateException(reason))
    }

    @SuppressLint("MissingPermission")
    private suspend fun acquireHardwareLocation(): Location? {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val candidateProviders = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.FUSED_PROVIDER
        ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

        if (candidateProviders.isEmpty()) return null

        // 1. 若有 30 分钟内的新鲜缓存位置，直接使用
        val nowMs = System.currentTimeMillis()
        val freshLastKnown = candidateProviders
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .filter { (nowMs - it.time) in 0L..LAST_KNOWN_MAX_AGE_MS }
            .maxByOrNull { it.time }
        if (freshLastKnown != null) return freshLastKnown

        // 2. 并发请求所有可用 Provider，谁先返回有效经纬度就立刻采用
        val liveLocation = withTimeoutOrNull(HARDWARE_TIMEOUT_MS) {
            raceProviders(locationManager, candidateProviders)
        }
        if (liveLocation != null) return liveLocation

        // 3. 若实时定位超时，退而求其次使用任何可用的历史定位
        return candidateProviders
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun raceProviders(
        locationManager: LocationManager,
        providers: List<String>
    ): Location? = coroutineScope {
        val resultChannel = Channel<Location?>(capacity = providers.size)
        val signals = providers.map { CancellationSignal() }

        providers.forEachIndexed { index, provider ->
            launch {
                val loc = suspendCancellableCoroutine { cont ->
                    val signal = signals[index]
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        locationManager.getCurrentLocation(
                            provider,
                            signal,
                            context.mainExecutor
                        ) { location ->
                            if (cont.isActive) cont.resume(location)
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
                resultChannel.trySend(loc)
            }
        }

        var received = 0
        var winner: Location? = null
        while (received < providers.size && winner == null) {
            val candidate = resultChannel.receive()
            received++
            if (candidate != null) {
                winner = candidate
            }
        }
        signals.forEach { runCatching { it.cancel() } }
        resultChannel.close()
        winner
    }

    private suspend fun resolveCityFromCoordinates(
        lat: Double,
        lon: Double,
        prefs: UserPreferences
    ): City {
        // 1. 若已配置和风天气，优先用和风天气 GeoAPI 逆地理（精准中文名 + locationId）
        if (prefs.isQWeatherConfigured) {
            val coordQuery = String.format(Locale.US, "%.2f,%.2f", lon, lat)
            val qCity = runCatching {
                qWeatherSource.searchCities(coordQuery, prefs.qweatherApiKey, prefs.qweatherApiHost)
                    .firstOrNull()
            }.getOrNull()
            if (qCity != null && qCity.name.isNotBlank()) {
                return qCity.copy(
                    latitude = lat,
                    longitude = lon,
                    isCurrentLocation = true,
                    isDefault = true
                )
            }
        }

        // 2. 系统 Geocoder（国内部分机型可能不可用）
        val geocoderTriple = reverseGeocodeViaSystem(lat, lon)
        if (geocoderTriple != null) {
            return City(
                name = geocoderTriple.first,
                adminArea = geocoderTriple.second,
                country = geocoderTriple.third,
                latitude = lat,
                longitude = lon,
                isCurrentLocation = true,
                isDefault = true
            )
        }

        // 3. 在线中文逆地理回退（BigDataCloud 免费免 Key，国内可直连）
        val onlineTriple = reverseGeocodeViaBigDataCloud(lat, lon)
        if (onlineTriple != null) {
            return City(
                name = onlineTriple.first,
                adminArea = onlineTriple.second,
                country = onlineTriple.third,
                latitude = lat,
                longitude = lon,
                isCurrentLocation = true,
                isDefault = true
            )
        }

        return City(
            name = "当前位置",
            adminArea = "",
            country = "中国",
            latitude = lat,
            longitude = lon,
            isCurrentLocation = true,
            isDefault = true
        )
    }

    private suspend fun reverseGeocodeViaSystem(lat: Double, lon: Double): Triple<String, String, String>? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.CHINA)
        val address: Address = withTimeoutOrNull(3_500L) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(lat, lon, 1) { addresses ->
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } ?: return null

        val rawCity = address.locality ?: address.subAdminArea ?: address.adminArea ?: return null
        val cleanName = cleanCityName(rawCity)
        if (cleanName.isBlank()) return null
        return Triple(cleanName, address.adminArea.orEmpty(), address.countryName ?: "中国")
    }

    private suspend fun reverseGeocodeViaBigDataCloud(lat: Double, lon: Double): Triple<String, String, String>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = String.format(
                    Locale.US,
                    "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.5f&longitude=%.5f&localityLanguage=zh",
                    lat,
                    lon
                )
                val req = Request.Builder().url(url).build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    val dto = json.decodeFromString<BigDataCloudGeoResponse>(body)
                    val raw = dto.city.ifBlank { dto.locality }.ifBlank { dto.principalSubdivision }
                    val clean = cleanCityName(raw)
                    if (clean.isBlank()) return@use null
                    Triple(clean, dto.principalSubdivision, dto.countryName.ifBlank { "中国" })
                }
            }.getOrNull()
        }

    private suspend fun resolveCityByIp(prefs: UserPreferences): City? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://ipwho.is/?lang=zh-CN")
                .header("User-Agent", "ChronoDay-Android")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val dto = json.decodeFromString<IpWhoIsResponse>(body)
                if (!dto.success || (dto.latitude == 0.0 && dto.longitude == 0.0)) return@use null
                // 用经纬度再过一次中文逆地理，确保城市名是中文（如 "杭州" 而非 "Hangzhou"）
                val resolved = resolveCityFromCoordinates(dto.latitude, dto.longitude, prefs)
                if (resolved.name != "当前位置") {
                    resolved
                } else {
                    City(
                        name = cleanCityName(dto.city.ifBlank { dto.region }.ifBlank { "当前位置" }),
                        adminArea = dto.region,
                        country = dto.country.ifBlank { "中国" },
                        latitude = dto.latitude,
                        longitude = dto.longitude,
                        isCurrentLocation = true,
                        isDefault = true
                    )
                }
            }
        }.getOrNull()
    }

    private fun cleanCityName(raw: String): String {
        val trimmed = raw.trim()
        return trimmed.removeSuffix("市").ifBlank { trimmed }
    }

    companion object {
        private const val LAST_KNOWN_MAX_AGE_MS = 30 * 60 * 1000L
        private const val HARDWARE_TIMEOUT_MS = 6_000L
    }
}
