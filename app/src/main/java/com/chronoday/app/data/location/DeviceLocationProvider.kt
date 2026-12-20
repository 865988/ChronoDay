package com.chronoday.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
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
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 百度优先 + 系统定位纯坐标兜底高精度定位器：
 * 1. 主通道：百度定位 SDK（融合 Wi-Fi / 基站 / GPS），室内室外秒定并直出「市·区 + 街道·社区/小区 POI」，自动将 GCJ-02 转为 WGS-84；
 * 2. 兜底通道：仅当百度定位失败或超时时，使用系统 LocationManager 获取纯 WGS-84 坐标（优先 10 分钟内缓存，其次 5 秒单次定位），
 *    不依赖国产机型易失效的系统 Geocoder，直接通过和风 GeoAPI 反查中文城市名。
 */
class DeviceLocationProvider(
    private val context: Context,
    @Suppress("UNUSED_PARAMETER") private val okHttpClient: OkHttpClient,
    private val qWeatherSource: QWeatherRemoteSource
) {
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
        @Suppress("UNUSED_PARAMETER") allowIpFallback: Boolean = false
    ): Result<City> {
        lastBaiduDiagnostic = null
        if (!hasLocationPermission()) {
            return Result.failure(IllegalStateException("未授予位置权限，请允许定位权限或手动搜索城市"))
        }

        // 1. 主通道：百度定位 SDK
        val baiduLoc = locateViaBaiduSdk()
        if (baiduLoc != null) {
            return Result.success(buildCityFromBaiduLocation(baiduLoc, prefs))
        }

        // 2. 兜底通道：系统原生 LocationManager 纯坐标定位（仅百度失败/超时时触发）
        val sysLoc = locateViaSystemCoordinates()
        if (sysLoc != null) {
            return Result.success(buildCityFromSystemCoordinates(sysLoc.latitude, sysLoc.longitude, prefs))
        }

        return Result.failure(
            IllegalStateException(lastBaiduDiagnostic ?: "定位超时，请检查手机定位开关与网络")
        )
    }

    /**
     * 系统定位纯坐标兜底：优先取 10 分钟内有效缓存坐标，否则请求一次短超时（5 秒）系统融合/网络/GPS 定位。
     */
    @SuppressLint("MissingPermission")
    private suspend fun locateViaSystemCoordinates(): Location? {
        if (!hasLocationPermission()) return null
        val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            if (lm.allProviders.contains(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
            if (lm.allProviders.contains(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
        }
        val nowMs = System.currentTimeMillis()

        // 2.1 优先使用 10 分钟内的有效系统缓存位置（毫秒级响应）
        val freshCached = providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.filter { loc ->
            loc.latitude != 0.0 && loc.longitude != 0.0 && (nowMs - loc.time) in 0L..SYSTEM_CACHE_MAX_AGE_MS
        }.maxByOrNull { it.time }

        if (freshCached != null) return freshCached

        // 2.2 触发一次短超时单次系统定位（Android 11+ getCurrentLocation，minSdk 33 原生支持）
        val activeProvider = providers.firstOrNull { provider ->
            runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
        } ?: providers.firstOrNull() ?: return null

        val liveLoc = withTimeoutOrNull(SYSTEM_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    lm.getCurrentLocation(
                        activeProvider,
                        signal,
                        context.mainExecutor
                    ) { loc ->
                        if (cont.isActive) {
                            val valid = loc != null && loc.latitude != 0.0 && loc.longitude != 0.0
                            cont.resume(if (valid) loc else null)
                        }
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (liveLoc != null) return liveLoc

        // 2.3 实在超时时，若有任意历史缓存坐标也作为最后兜底
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.filter { it.latitude != 0.0 && it.longitude != 0.0 }.maxByOrNull { it.time }
    }

    /**
     * 系统纯 WGS-84 坐标组装 City：不走国产机型易失效的系统 Geocoder，直接用和风 GeoAPI 反查中文城市名与 LocationID。
     */
    private suspend fun buildCityFromSystemCoordinates(
        wgsLat: Double,
        wgsLon: Double,
        prefs: UserPreferences
    ): City {
        var matched: City? = null
        if (prefs.isQWeatherConfigured) {
            val coordQuery = String.format(Locale.US, "%.2f,%.2f", wgsLon, wgsLat)
            matched = runCatching {
                qWeatherSource.searchCities(coordQuery, prefs.qweatherApiKey, prefs.qweatherApiHost).firstOrNull()
            }.getOrNull()
        }

        return City(
            name = matched?.name?.ifBlank { "当前位置" } ?: "当前位置",
            adminArea = matched?.adminArea.orEmpty(),
            country = matched?.country?.ifBlank { "中国" } ?: "中国",
            latitude = wgsLat,
            longitude = wgsLon,
            qweatherLocationId = matched?.qweatherLocationId,
            isCurrentLocation = true,
            isDefault = true,
            locationDetail = ""
        )
    }

    /**
     * 调用百度定位 SDK 高精度定位（自动融合 GPS + Wi-Fi + 基站，返回街道、社区/小区 POI 与语义位置）。
     * 注意：高精度模式下首帧回调常为无逆地理编码地址的纯 GPS(61) 或离线(66)定位，
     * 因此启用 1s 轮询，遇到无地址坐标时先暂存并继续等待最多 4 次回调以获取完整中文地址与 POI，拿到后立即停止。
     */
    private suspend fun locateViaBaiduSdk(): BDLocation? = withContext(Dispatchers.Main) {
        var bestCoordOnly: BDLocation? = null
        val result = withTimeoutOrNull(BAIDU_TIMEOUT_MS) {
            suspendCancellableCoroutine<BDLocation?> { cont ->
                var client: LocationClient? = null
                var coordOnlyCount = 0
                var errorCount = 0
                runCatching {
                    LocationClient.setAgreePrivacy(true)
                    val lc = LocationClient(context.applicationContext)
                    client = lc
                    val option = LocationClientOption().apply {
                        locationMode = LocationClientOption.LocationMode.Hight_Accuracy
                        setCoorType("gcj02")
                        setScanSpan(1000)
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
                            if (location == null) {
                                return
                            }
                            val validCoord = (location.locType == BDLocation.TypeGpsLocation ||
                                location.locType == BDLocation.TypeNetWorkLocation ||
                                location.locType == BDLocation.TypeOffLineLocation) &&
                                location.latitude != 0.0 &&
                                location.longitude != 0.0 &&
                                location.latitude != 4.9E-324

                            if (validCoord) {
                                val hasAddress = !location.city.isNullOrBlank() ||
                                    !location.district.isNullOrBlank() ||
                                    !location.province.isNullOrBlank()
                                if (hasAddress) {
                                    lc.unRegisterLocationListener(this)
                                    runCatching { lc.stop() }
                                    if (cont.isActive) cont.resume(location)
                                    return
                                }
                                // 仅拿到纯坐标（如首帧 GPS/离线定位），暂存并继续等待逆地理编码结果
                                bestCoordOnly = location
                                coordOnlyCount++
                                if (coordOnlyCount >= MAX_COORD_ONLY_ATTEMPTS) {
                                    lc.unRegisterLocationListener(this)
                                    runCatching { lc.stop() }
                                    if (cont.isActive) cont.resume(bestCoordOnly)
                                }
                                return
                            }

                            val locType = location?.locType
                            lastBaiduDiagnostic = formatBaiduError(locType)
                            errorCount++
                            val isFatalError = locType == 167 || locType == 505
                            if (isFatalError || errorCount >= MAX_TRANSIENT_ERROR_ATTEMPTS) {
                                lc.unRegisterLocationListener(this)
                                runCatching { lc.stop() }
                                if (cont.isActive) cont.resume(bestCoordOnly)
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
                    if (cont.isActive) cont.resume(bestCoordOnly)
                }
            }
        }
        val finalResult = result ?: bestCoordOnly
        if (finalResult == null && lastBaiduDiagnostic == null) {
            lastBaiduDiagnostic = "百度定位超时"
        }
        finalResult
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
        val baiduDisplayName = formatCityDistrict(cityRaw, districtRaw)
        val topPoi = bd.poiList?.firstOrNull { !it.name.isNullOrBlank() }?.name.orEmpty()
        val detail = formatCommunityDetail(
            townRaw = bd.town.orEmpty(),
            poiRaw = topPoi,
            streetRaw = bd.street.orEmpty(),
            locationDescribeRaw = bd.locationDescribe.orEmpty(),
            cityRaw = cityRaw,
            districtRaw = districtRaw
        )

        // 若用户配置了和风天气，顺手查一下官方 LocationID（同时在百度仅返回纯坐标时补全中文城市名）
        var matched: City? = null
        if (prefs.isQWeatherConfigured) {
            val coordQuery = String.format(Locale.US, "%.2f,%.2f", wgsLon, wgsLat)
            matched = runCatching {
                qWeatherSource.searchCities(coordQuery, prefs.qweatherApiKey, prefs.qweatherApiHost)
                    .firstOrNull()
            }.getOrNull()
        }

        val finalName = baiduDisplayName
            .ifBlank { matched?.name.orEmpty() }
            .ifBlank { "当前位置" }
        val finalAdmin = toSimplifiedChinese(bd.province.orEmpty())
            .ifBlank { matched?.adminArea.orEmpty() }

        return City(
            name = finalName,
            adminArea = finalAdmin,
            country = toSimplifiedChinese(bd.country.orEmpty().ifBlank { matched?.country.orEmpty().ifBlank { "中国" } }),
            latitude = wgsLat,
            longitude = wgsLon,
            qweatherLocationId = matched?.qweatherLocationId,
            isCurrentLocation = true,
            isDefault = true,
            locationDetail = detail
        )
    }

    companion object {
        private const val BAIDU_TIMEOUT_MS = 10_000L
        private const val MAX_COORD_ONLY_ATTEMPTS = 4
        private const val MAX_TRANSIENT_ERROR_ATTEMPTS = 3
        private const val SYSTEM_TIMEOUT_MS = 5_000L
        private const val SYSTEM_CACHE_MAX_AGE_MS = 10 * 60 * 1000L

        private val TRADITIONAL_TO_SIMPLIFIED: Map<Char, Char> = mapOf(
            '區' to '区', '縣' to '县', '鄉' to '乡', '鎮' to '镇', '島' to '岛',
            '灣' to '湾', '臺' to '台', '廣' to '广', '東' to '东', '門' to '门',
            '廈' to '厦', '紹' to '绍', '興' to '兴', '寧' to '宁', '溫' to '温',
            '蘇' to '苏', '無' to '无', '錫' to '锡', '揚' to '扬', '鎮' to '镇',
            '連' to '连', '雲' to '云', '濟' to '济', '青' to '青', '煙' to '烟',
            '瀋' to '沈', '陽' to '阳', '長' to '长', '哈' to '哈', '爾' to '尔',
            '濱' to '滨', '慶' to '庆', '鄭' to '郑', '漢' to '汉', '長' to '长',
            '貴' to '贵', '蘭' to '兰', '銀' to '银', '烏' to '乌', '魯' to '鲁',
            '齊' to '齐', '華' to '华', '國' to '国', '餘' to '余', '蕭' to '萧',
            '臨' to '临', '義' to '义', '烏' to '乌', '諸' to '诸', '暨' to '暨',
            '麗' to '丽', '衢' to '衢', '樂' to '乐', '龍' to '龙', '鳳' to '凤',
            '寶' to '宝', '錦' to '锦', '豐' to '丰', '順' to '顺', '萬' to '万',
            '開' to '开', '關' to '关', '馬' to '马', '鳥' to '鸟', '魚' to '鱼',
            '黃' to '黄', '紅' to '红', '藍' to '蓝', '綠' to '绿', '邊' to '边',
            '頭' to '头', '橋' to '桥', '樓' to '楼', '園' to '园', '場' to '场',
            '莊' to '庄', '廟' to '庙', '嶺' to '岭', '峽' to '峡', '溪' to '溪',
            '澤' to '泽', '濱' to '滨', '滬' to '沪', '粵' to '粤', '閩' to '闽',
            '贛' to '赣', '魯' to '鲁', '晉' to '晋', '陝' to '陕', '遼' to '辽',
            '瓊' to '琼', '鐵' to '铁', '銅' to '铜', '銀' to '银', '鏡' to '镜',
            '鐘' to '钟', '鎮' to '镇', '飛' to '飞', '風' to '风', '電' to '电',
            '車' to '车', '軍' to '军', '農' to '农', '衛' to '卫', '醫' to '医',
            '學' to '学', '書' to '书', '畫' to '画', '詩' to '诗', '語' to '语',
            '說' to '说', '話' to '话', '請' to '请', '記' to '记', '許' to '许',
            '設' to '设', '計' to '计', '試' to '试', '誠' to '诚', '謝' to '谢',
            '讓' to '让', '議' to '议', '護' to '护', '讀' to '读', '變' to '变',
            '親' to '亲', '見' to '见', '觀' to '观', '覺' to '觉', '視' to '视',
            '覽' to '览', '買' to '买', '賣' to '卖', '貨' to '货', '質' to '质',
            '貿' to '贸', '費' to '费', '賀' to '贺', '資' to '资', '賞' to '赏',
            '賢' to '贤', '貴' to '贵', '達' to '达', '進' to '进', '遠' to '远',
            '運' to '运', '過' to '过', '還' to '还', '這' to '这', '選' to '选',
            '遺' to '遗', '鄭' to '郑', '鄰' to '邻', '鄧' to '邓', '郵' to '邮',
            '錢' to '钱', '錯' to '错', '錄' to '录', '鍵' to '键', '雙' to '双',
            '離' to '离', '難' to '难', '雲' to '云', '霧' to '雾', '響' to '响',
            '頁' to '页', '頂' to '顶', '項' to '项', '順' to '顺', '須' to '须',
            '預' to '预', '領' to '领', '頭' to '头', '題' to '题', '顏' to '颜',
            '願' to '愿', '類' to '类', '顧' to '顾', '顯' to '显', '飯' to '饭',
            '飲' to '饮', '飾' to '饰', '養' to '养', '餘' to '余', '館' to '馆',
            '駐' to '驻', '驅' to '驱', '驗' to '验', '驛' to '驿', '體' to '体',
            '魚' to '鱼', '鮮' to '鲜', '鳴' to '鸣', '鳳' to '凤', '鴻' to '鸿',
            '鵬' to '鹏', '鶴' to '鹤', '鷹' to '鹰', '鹽' to '盐', '麗' to '丽',
            '麥' to '麦', '麵' to '面', '點' to '点', '黨' to '党', '齊' to '齐',
            '齒' to '齿', '齡' to '龄', '龍' to '龙', '龜' to '龟'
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
                city.isNotBlank() && district.isNotBlank() && city != district && !city.contains(district) ->
                    "$city·$district"
                city.isNotBlank() -> city
                district.isNotBlank() -> district
                else -> ""
            }
        }

        /**
         * 格式化百度定位的「街道 · 社区/小区 POI」副标题（例如「西溪街道 · 西溪花园」）。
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
            val poi = toSimplifiedChinese(poiRaw.trim()).removeSuffix("附近").trim()
            val street = toSimplifiedChinese(streetRaw.trim()).removeSuffix("附近").trim()
            val desc = toSimplifiedChinese(locationDescribeRaw.trim())
                .removePrefix("在")
                .removeSuffix("附近")
                .trim()

            val spot = when {
                poi.length >= 2 -> poi
                street.length >= 2 -> street
                desc.length >= 2 -> desc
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
