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
 * 纯原生三层高可靠定位提供器（免第三方 SDK，适配国内外安卓设备）：
 * 1. 优先秒读 PASSIVE / NETWORK / GPS / FUSED 的新鲜缓存位置（复用微信/地图等 App 刚获取的精准定位）；
 * 2. 并发竞争请求 NETWORK / FUSED / GPS 实时定位，室内不轻易超时漂移到 IP；
 * 3. 逆地理强制简体中文并精准到「市·区」（如「杭州·西湖」）：和风 GeoAPI → 系统 Geocoder → BigDataCloud(zh-Hans) + 繁转简兜底；
 * 4. 仅在完全无任何硬件定位时才回退公网 IP 定位。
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
        val allProviders = listOf(
            LocationManager.PASSIVE_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.FUSED_PROVIDER,
            LocationManager.GPS_PROVIDER
        )
        val activeProviders = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.FUSED_PROVIDER,
            LocationManager.GPS_PROVIDER
        ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

        val nowMs = System.currentTimeMillis()
        val lastKnownList = allProviders
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }

        // 1. 20 分钟内且精度 <= 1500m 的新鲜定位（含 PASSIVE_PROVIDER 共享定位），直接 0ms 秒用
        val freshAccurate = lastKnownList
            .filter { (nowMs - it.time) in 0L..FRESH_MAX_AGE_MS && (!it.hasAccuracy() || it.accuracy <= 1500f) }
            .sortedWith(compareBy<Location> { if (it.hasAccuracy()) it.accuracy else 999f }.thenByDescending { it.time })
            .firstOrNull()
        if (freshAccurate != null) return freshAccurate

        // 2. 并发请求 NETWORK / FUSED / GPS 实时定位（10 秒超时，室内基站/Wi-Fi 通常 1~3 秒返回）
        if (activeProviders.isNotEmpty()) {
            val liveLocation = withTimeoutOrNull(HARDWARE_TIMEOUT_MS) {
                raceProviders(locationManager, activeProviders)
            }
            if (liveLocation != null) return liveLocation
        }

        // 3. 若实时定位超时，优先复用 24 小时内的历史硬件定位，避免室内轻易漂移到运营商 IP 城市
        return lastKnownList
            .filter { (nowMs - it.time) in 0L..STALE_FALLBACK_MAX_AGE_MS }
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

    private data class SystemGeoResult(
        val displayName: String,
        val adminArea: String,
        val country: String,
        val locationDetail: String
    )

    private suspend fun resolveCityFromCoordinates(
        lat: Double,
        lon: Double,
        prefs: UserPreferences,
        includeStreetDetail: Boolean = true
    ): City {
        // 先尝试获取系统 Geocoder（可提取具体路名/街道，如「文三路附近」）
        val systemGeo = if (includeStreetDetail) reverseGeocodeViaSystem(lat, lon) else null

        // 1. 若已配置和风天气，优先用和风天气 GeoAPI 逆地理（原生简体中文 + 精确到区县 + locationId）
        if (prefs.isQWeatherConfigured) {
            val coordQuery = String.format(Locale.US, "%.2f,%.2f", lon, lat)
            val qCity = runCatching {
                qWeatherSource.searchCities(coordQuery, prefs.qweatherApiKey, prefs.qweatherApiHost)
                    .firstOrNull()
            }.getOrNull()
            if (qCity != null && qCity.name.isNotBlank()) {
                val formatted = formatCityDistrict(
                    cityRaw = qCity.adminArea.ifBlank { qCity.name },
                    districtRaw = qCity.name
                )
                return qCity.copy(
                    name = formatted,
                    latitude = lat,
                    longitude = lon,
                    isCurrentLocation = true,
                    isDefault = true,
                    locationDetail = systemGeo?.locationDetail.orEmpty()
                )
            }
        }

        // 2. 系统 Geocoder（Locale.SIMPLIFIED_CHINESE，精准到 市·区 + 街道/路名）
        if (systemGeo != null) {
            return City(
                name = systemGeo.displayName,
                adminArea = systemGeo.adminArea,
                country = systemGeo.country,
                latitude = lat,
                longitude = lon,
                isCurrentLocation = true,
                isDefault = true,
                locationDetail = systemGeo.locationDetail
            )
        }

        // 3. 在线简体中文逆地理回退（BigDataCloud 强制 zh-Hans，避免返回繁体中文）
        val onlineTriple = reverseGeocodeViaBigDataCloud(lat, lon)
        if (onlineTriple != null) {
            return City(
                name = onlineTriple.first,
                adminArea = onlineTriple.second,
                country = onlineTriple.third,
                latitude = lat,
                longitude = lon,
                isCurrentLocation = true,
                isDefault = true,
                locationDetail = ""
            )
        }

        return City(
            name = "当前位置",
            adminArea = "",
            country = "中国",
            latitude = lat,
            longitude = lon,
            isCurrentLocation = true,
            isDefault = true,
            locationDetail = ""
        )
    }

    private suspend fun reverseGeocodeViaSystem(lat: Double, lon: Double): SystemGeoResult? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.SIMPLIFIED_CHINESE)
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

        val cityRaw = address.locality ?: address.adminArea ?: return null
        val districtRaw = address.subLocality ?: ""
        val displayName = formatCityDistrict(cityRaw, districtRaw)
        if (displayName.isBlank()) return null

        val detail = formatLocationDetail(
            roadRaw = address.thoroughfare.orEmpty(),
            featureRaw = address.featureName.orEmpty(),
            cityRaw = cityRaw,
            districtRaw = districtRaw
        )
        return SystemGeoResult(
            displayName = displayName,
            adminArea = toSimplifiedChinese(address.adminArea.orEmpty()),
            country = toSimplifiedChinese(address.countryName ?: "中国"),
            locationDetail = detail
        )
    }

    private suspend fun reverseGeocodeViaBigDataCloud(lat: Double, lon: Double): Triple<String, String, String>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = String.format(
                    Locale.US,
                    "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.5f&longitude=%.5f&localityLanguage=zh-Hans",
                    lat,
                    lon
                )
                val req = Request.Builder().url(url).build()
                okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string() ?: return@use null
                    val dto = json.decodeFromString<BigDataCloudGeoResponse>(body)
                    val cityRaw = dto.city.ifBlank { dto.principalSubdivision }
                    val districtRaw = dto.locality
                    val displayName = formatCityDistrict(cityRaw, districtRaw)
                    if (displayName.isBlank()) return@use null
                    Triple(
                        displayName,
                        toSimplifiedChinese(dto.principalSubdivision),
                        toSimplifiedChinese(dto.countryName.ifBlank { "中国" })
                    )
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
                val resolved = resolveCityFromCoordinates(
                    lat = dto.latitude,
                    lon = dto.longitude,
                    prefs = prefs,
                    includeStreetDetail = false
                )
                if (resolved.name != "当前位置") {
                    resolved
                } else {
                    City(
                        name = cleanUnitName(dto.city.ifBlank { dto.region }.ifBlank { "当前位置" }),
                        adminArea = toSimplifiedChinese(dto.region),
                        country = toSimplifiedChinese(dto.country.ifBlank { "中国" }),
                        latitude = dto.latitude,
                        longitude = dto.longitude,
                        isCurrentLocation = true,
                        isDefault = true
                    )
                }
            }
        }.getOrNull()
    }

    companion object {
        private const val FRESH_MAX_AGE_MS = 20 * 60 * 1000L          // 20 分钟内直接复用
        private const val STALE_FALLBACK_MAX_AGE_MS = 24 * 60 * 60 * 1000L // 24 小时内历史硬件定位优于 IP
        private const val HARDWARE_TIMEOUT_MS = 10_000L               // 室内基站/Wi-Fi 10 秒超时

        private val TRADITIONAL_TO_SIMPLIFIED = mapOf(
            '紹' to '绍', '興' to '兴', '廣' to '广', '臺' to '台', '廈' to '厦', '門' to '门',
            '長' to '长', '瀋' to '沈', '陽' to '阳', '慶' to '庆', '蘇' to '苏', '無' to '无',
            '錫' to '锡', '溫' to '温', '寧' to '宁', '濟' to '济', '島' to '岛', '鄭' to '郑',
            '蘭' to '兰', '澳' to '澳', '東' to '东', '莞' to '莞', '區' to '区', '縣' to '县',
            '灣' to '湾', '國' to '国', '華' to '华', '滬' to '沪', '漢' to '汉', '濱' to '滨',
            '爾' to '尔', '魯' to '鲁', '烏' to '乌', '齊' to '齐', '連' to '连', '銀' to '银',
            '貴' to '贵', '揚' to '扬', '鎮' to '镇', '鹽' to '盐', '蕪' to '芜', '馬' to '马',
            '鞍' to '鞍', '銅' to '铜', '麗' to '丽', '義' to '义', '臨' to '临', '蕭' to '萧',
            '餘' to '余', '錢' to '钱', '鞏' to '巩', '開' to '开', '雲' to '云',
            '龍' to '龙', '鳳' to '凤', '鶴' to '鹤', '鷹' to '鹰', '寶' to '宝', '雞' to '鸡'
        )

        fun toSimplifiedChinese(input: String): String {
            if (input.isEmpty()) return input
            val sb = StringBuilder(input.length)
            for (ch in input) {
                sb.append(TRADITIONAL_TO_SIMPLIFIED[ch] ?: ch)
            }
            return sb.toString()
        }

        /**
         * 格式化为「市·区」（例如「杭州·西湖」）；若区县缺失或与城市同名，则仅返回城市名（如「杭州」）。
         */
        fun formatCityDistrict(cityRaw: String, districtRaw: String): String {
            val city = cleanUnitName(cityRaw)
            val district = cleanDistrictName(districtRaw)
            return when {
                city.isNotBlank() && district.isNotBlank() && district != city && !city.contains(district) -> "$city·$district"
                city.isNotBlank() -> city
                else -> district
            }
        }

        /**
         * 提取「路名/地标附近」（例如「文三路附近」），过滤纯门牌号或与市/区重复的冗余文案。
         */
        fun formatLocationDetail(
            roadRaw: String,
            featureRaw: String,
            cityRaw: String,
            districtRaw: String
        ): String {
            val cityClean = cleanUnitName(cityRaw)
            val districtClean = cleanDistrictName(districtRaw)
            val road = toSimplifiedChinese(roadRaw.trim())
            if (road.length >= 2 && road != cityClean && road != districtClean && !road.all { it.isDigit() || it == '-' }) {
                return if (road.endsWith("附近")) road else "${road}附近"
            }
            val feature = toSimplifiedChinese(featureRaw.trim())
            val redundant = setOf(cityRaw.trim(), districtRaw.trim(), cityClean, districtClean)
            if (feature.length >= 2 &&
                feature !in redundant &&
                !feature.all { it.isDigit() || it == '-' || it == '号' }
            ) {
                return if (feature.endsWith("附近")) feature else "${feature}附近"
            }
            return ""
        }

        fun cleanUnitName(raw: String): String {
            val simplified = toSimplifiedChinese(raw.trim())
            return simplified
                .removeSuffix("市")
                .removeSuffix("省")
                .removeSuffix("特别行政区")
                .ifBlank { simplified }
        }

        fun cleanDistrictName(raw: String): String {
            val simplified = toSimplifiedChinese(raw.trim())
            // 仅去除末尾的“区/县”，保留2字以上专名（如“西湖区”→“西湖”）
            val stripped = when {
                simplified.length > 2 && simplified.endsWith("区") -> simplified.removeSuffix("区")
                simplified.length > 2 && simplified.endsWith("县") -> simplified.removeSuffix("县")
                simplified.length > 2 && simplified.endsWith("市") -> simplified.removeSuffix("市")
                else -> simplified
            }
            return stripped.ifBlank { simplified }
        }
    }
}
