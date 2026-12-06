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
import com.baidu.location.BDAbstractLocationListener
import com.baidu.location.BDLocation
import com.baidu.location.LocationClient
import com.baidu.location.LocationClientOption
import com.chronoday.app.data.remote.qweather.QWeatherRemoteSource
import com.chronoday.app.domain.model.City
import com.chronoday.app.domain.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
private data class IpWhoIsResponse(
    val success: Boolean = false,
    val city: String = "",
    val region: String = "",
    val country: String = "中国",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

@Serializable
private data class BigDataCloudGeoResponse(
    val city: String = "",
    val locality: String = "",
    val principalSubdivision: String = "",
    val countryName: String = "中国"
)

/**
 * 基于百度定位 SDK（优先）+ Android 原生兜底的高精度定位器：
 * 1. 优先使用百度定位 SDK（融合 Wi-Fi / 基站 / GPS），室内秒定并直出「市·区 + 街道·社区/小区 POI」；
 * 2. 自动将百度 GCJ-02 坐标转为标准 WGS-84 经纬度供和风天气 / Open-Meteo 精准查询；
 * 3. 若百度 SDK 超时或异常，平滑回退至 Android 原生定位与 IP 定位。
 */
class DeviceLocationProvider(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val qWeatherSource: QWeatherRemoteSource
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    var lastBaiduDiagnostic: String? = null
        private set

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    suspend fun getCurrentCity(
        prefs: UserPreferences,
        allowIpFallback: Boolean = true
    ): Result<City> {
        lastBaiduDiagnostic = null
        // 1. 优先使用百度定位 SDK（室内/室外高精度 + 社区/小区 POI 直出）
        if (hasLocationPermission()) {
            val baiduLoc = locateViaBaiduSdk()
            if (baiduLoc != null) {
                return Result.success(buildCityFromBaiduLocation(baiduLoc, prefs))
            }

            // 2. 百度 SDK 异常或超时时回退 Android 原生定位
            val nativeLoc = fetchBestNativeLocation()
            if (nativeLoc != null) {
                return Result.success(resolveCityFromCoordinates(nativeLoc.latitude, nativeLoc.longitude, prefs))
            }
        }

        // 3. 兜底 IP 定位
        if (allowIpFallback) {
            val ipCity = resolveCityByIp(prefs)
            if (ipCity != null) {
                return Result.success(ipCity)
            }
        }

        return Result.failure(
            IllegalStateException(
                if (!hasLocationPermission()) {
                    "未授予位置权限，请允许定位权限或手动搜索城市"
                } else {
                    lastBaiduDiagnostic ?: "定位超时，请检查手机定位开关与网络连接"
                }
            )
        )
    }

    /**
     * 调用百度定位 SDK 单次高精度定位（自动融合 GPS + Wi-Fi + 基站，返回街道、社区/小区 POI 与语义位置）。
     */
    private suspend fun locateViaBaiduSdk(): BDLocation? = withContext(Dispatchers.Main) {
        val result = withTimeoutOrNull(BAIDU_TIMEOUT_MS) {
            suspendCancellableCoroutine<BDLocation?> { cont ->
                var client: LocationClient? = null
                runCatching {
                    LocationClient.setAgreePrivacy(true)
                    val lc = LocationClient(context.applicationContext)
                    client = lc
                    val option = LocationClientOption().apply {
                        locationMode = LocationClientOption.LocationMode.Hight_Accuracy
                        setCoorType("gcj02")
                        setScanSpan(0)
                        setOpenGnss(true)
                        setIsNeedAddress(true)
                        setIsNeedLocationDescribe(true)
                        setIsNeedLocationPoiList(true)
                        setNeedNewVersionRgc(true)
                        setIgnoreKillProcess(false)
                    }
                    lc.locOption = option

                    val listener = object : BDAbstractLocationListener() {
                        override fun onReceiveLocation(location: BDLocation?) {
                            lc.unRegisterLocationListener(this)
                            runCatching { lc.stop() }
                            val valid = location != null &&
                                (location.locType == BDLocation.TypeGpsLocation ||
                                    location.locType == BDLocation.TypeNetWorkLocation ||
                                    location.locType == BDLocation.TypeOffLineLocation) &&
                                location.latitude != 0.0 &&
                                location.longitude != 0.0 &&
                                location.latitude != 4.9E-324
                            if (!valid) {
                                lastBaiduDiagnostic = formatBaiduError(location?.locType)
                            }
                            if (cont.isActive) {
                                cont.resume(if (valid) location else null)
                            }
                        }
                    }
                    lc.registerLocationListener(listener)
                    lc.start()

                    cont.invokeOnCancellation {
                        runCatching {
                            lc.unRegisterLocationListener(listener)
                            lc.stop()
                        }
                    }
                }.onFailure { err ->
                    lastBaiduDiagnostic = "百度定位异常(${err.javaClass.simpleName})"
                    runCatching { client?.stop() }
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (result == null && lastBaiduDiagnostic == null) {
            lastBaiduDiagnostic = "百度定位超时"
        }
        result
    }

    private fun formatBaiduError(locType: Int?): String = when (locType) {
        null -> "百度定位无返回"
        62 -> "百度定位失败(62:网络或基站扫描异常)"
        63 -> "百度定位失败(63:网络异常)"
        167 -> "百度定位失败(167:权限不足)"
        505 -> "百度定位失败(505:AK或SHA1校验未通过)"
        else -> "百度定位返回码($locType)"
    }

    private suspend fun buildCityFromBaiduLocation(
        bd: BDLocation,
        prefs: UserPreferences
    ): City {
        // 将百度 GCJ-02 转为标准 WGS-84，确保和风天气与 Open-Meteo 坐标零偏移
        val (wgsLat, wgsLon) = gcj02ToWgs84(bd.latitude, bd.longitude)

        val cityRaw = bd.city.orEmpty().ifBlank { bd.province.orEmpty() }
        val districtRaw = bd.district.orEmpty()
        val topPoi = bd.poiList?.firstOrNull { !it.name.isNullOrBlank() }?.name.orEmpty()
        val detail = formatCommunityDetail(
            townRaw = bd.town.orEmpty(),
            poiRaw = topPoi,
            streetRaw = bd.street.orEmpty(),
            locationDescribeRaw = bd.locationDescribe.orEmpty(),
            cityRaw = cityRaw,
            districtRaw = districtRaw
        )

        if (cityRaw.isBlank() && districtRaw.isBlank()) {
            val resolved = resolveCityFromCoordinates(wgsLat, wgsLon, prefs)
            return if (detail.isNotBlank() && resolved.locationDetail.isBlank()) {
                resolved.copy(locationDetail = detail)
            } else {
                resolved
            }
        }

        val displayName = formatCityDistrict(cityRaw, districtRaw).ifBlank { "当前位置" }

        // 若用户配置了和风天气，顺手查一下官方 LocationID（时光机/天文接口更精准）
        var qLocationId: String? = null
        if (prefs.isQWeatherConfigured) {
            val coordQuery = String.format(Locale.US, "%.2f,%.2f", wgsLon, wgsLat)
            qLocationId = runCatching {
                qWeatherSource.searchCities(coordQuery, prefs.qweatherApiKey, prefs.qweatherApiHost)
                    .firstOrNull()?.qweatherLocationId
            }.getOrNull()
        }

        return City(
            name = displayName,
            adminArea = toSimplifiedChinese(bd.province.orEmpty()),
            country = toSimplifiedChinese(bd.country.orEmpty().ifBlank { "中国" }),
            latitude = wgsLat,
            longitude = wgsLon,
            qweatherLocationId = qLocationId,
            isCurrentLocation = true,
            isDefault = true,
            locationDetail = detail
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchBestNativeLocation(): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val now = System.currentTimeMillis()

        val cachedCandidates = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }

        val fresh = cachedCandidates
            .filter { loc ->
                val age = now - loc.time
                age in 0..FRESH_MAX_AGE_MS && (!loc.hasAccuracy() || loc.accuracy <= 1500f)
            }
            .minByOrNull { loc ->
                val acc = if (loc.hasAccuracy()) loc.accuracy else 800f
                acc + ((now - loc.time) / 10_000f)
            }
        if (fresh != null) return fresh

        val live = raceNativeLiveProviders(manager)
        if (live != null) return live

        return cachedCandidates
            .filter { loc -> (now - loc.time) in 0..STALE_FALLBACK_MAX_AGE_MS }
            .maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    private suspend fun raceNativeLiveProviders(manager: LocationManager): Location? = coroutineScope {
        val enabledProviders = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER
        ).filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
        if (enabledProviders.isEmpty()) return@coroutineScope null

        val tasks = enabledProviders.map { provider ->
            async {
                withTimeoutOrNull(NATIVE_TIMEOUT_MS) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        runCatching {
                            manager.getCurrentLocation(
                                provider,
                                signal,
                                context.mainExecutor
                            ) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        }.onFailure {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
            }
        }

        val remaining = tasks.toMutableList()
        var winner: Location? = null
        while (remaining.isNotEmpty() && winner == null) {
            val (finishedTask, loc) = select {
                remaining.forEach { task ->
                    task.onAwait { result -> task to result }
                }
            }
            remaining.remove(finishedTask)
            if (loc != null) winner = loc
        }
        remaining.forEach { it.cancel() }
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
        val systemGeo = if (includeStreetDetail) reverseGeocodeViaSystem(lat, lon) else null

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
        private const val BAIDU_TIMEOUT_MS = 10_000L
        private const val FRESH_MAX_AGE_MS = 20 * 60 * 1000L
        private const val STALE_FALLBACK_MAX_AGE_MS = 24 * 60 * 60 * 1000L
        private const val NATIVE_TIMEOUT_MS = 8_000L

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
         * 格式化百度定位的「街道 · 社区/小区 POI」副标题（例如「西溪街道 · 西溪花园附近」）。
         */
        fun formatCommunityDetail(
            townRaw: String,
            poiRaw: String,
            streetRaw: String,
            locationDescribeRaw: String,
            cityRaw: String,
            districtRaw: String
        ): String {
            val town = toSimplifiedChinese(townRaw.trim())
            val poi = toSimplifiedChinese(poiRaw.trim())
            val street = toSimplifiedChinese(streetRaw.trim())
            val desc = toSimplifiedChinese(locationDescribeRaw.trim())
                .removePrefix("在")
                .trim()

            val spot = when {
                poi.length >= 2 -> if (poi.endsWith("附近")) poi else "${poi}附近"
                street.length >= 2 -> if (street.endsWith("附近")) street else "${street}附近"
                desc.length >= 2 -> if (desc.endsWith("附近")) desc else "${desc}附近"
                else -> ""
            }

            val cityClean = cleanUnitName(cityRaw)
            val districtClean = cleanDistrictName(districtRaw)
            val validTown = town.takeIf { it.length >= 2 && it != cityClean && it != districtClean } ?: ""

            return when {
                validTown.isNotBlank() && spot.isNotBlank() && !spot.contains(validTown) -> "$validTown · $spot"
                spot.isNotBlank() -> spot
                validTown.isNotBlank() -> validTown
                else -> ""
            }
        }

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
            val stripped = when {
                simplified.length > 2 && simplified.endsWith("区") -> simplified.removeSuffix("区")
                simplified.length > 2 && simplified.endsWith("县") -> simplified.removeSuffix("县")
                simplified.length > 2 && simplified.endsWith("市") -> simplified.removeSuffix("市")
                else -> simplified
            }
            return stripped.ifBlank { simplified }
        }

        /**
         * 将中国大陆 GCJ-02 火星坐标转换为 WGS-84 标准经纬度（精度约 1~2 米）。
         */
        fun gcj02ToWgs84(gcjLat: Double, gcjLon: Double): Pair<Double, Double> {
            if (gcjLon < 72.004 || gcjLon > 137.8347 || gcjLat < 0.8293 || gcjLat > 55.8271) {
                return gcjLat to gcjLon
            }
            val a = 6378245.0
            val ee = 0.00669342162296594323
            var dLat = transformLat(gcjLon - 105.0, gcjLat - 35.0)
            var dLon = transformLon(gcjLon - 105.0, gcjLat - 35.0)
            val radLat = gcjLat / 180.0 * PI
            var magic = sin(radLat)
            magic = 1 - ee * magic * magic
            val sqrtMagic = sqrt(magic)
            dLat = (dLat * 180.0) / ((a * (1 - ee)) / (magic * sqrtMagic) * PI)
            dLon = (dLon * 180.0) / (a / sqrtMagic * cos(radLat) * PI)
            return (gcjLat - dLat) to (gcjLon - dLon)
        }

        private fun transformLat(x: Double, y: Double): Double {
            var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
            ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
            ret += (160.0 * sin(y / 12.0 * PI) + 320 * sin(y * PI / 30.0)) * 2.0 / 3.0
            return ret
        }

        private fun transformLon(x: Double, y: Double): Double {
            var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
            ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
            ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
            ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
            return ret
        }
    }
}
