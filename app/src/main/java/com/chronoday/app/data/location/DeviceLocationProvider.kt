package com.chronoday.app.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.chronoday.app.domain.model.City
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * 基于 Android 原生 LocationManager 与 Geocoder 的定位提供器（Android 13+），
 * 不强制依赖 Google Play Services，兼容国内外所有安卓设备。
 */
class DeviceLocationProvider(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCity(): Result<City> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("未授予位置权限"))
        }
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(
            LocationManager.FUSED_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER
        ).filter { runCatching { locationManager.isProviderEnabled(it) }.getOrDefault(false) }

        val bestLastKnown: Location? = providers
            .mapNotNull { runCatching { locationManager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

        val location = bestLastKnown ?: withTimeoutOrNull(8_000L) {
            requestSingleLocation(locationManager, providers.firstOrNull() ?: LocationManager.NETWORK_PROVIDER)
        } ?: return Result.failure(IllegalStateException("无法获取当前位置，请检查定位开关后重试"))

        val (cityName, adminArea, country) = reverseGeocode(location.latitude, location.longitude)
        return Result.success(
            City(
                name = cityName,
                adminArea = adminArea,
                country = country,
                latitude = location.latitude,
                longitude = location.longitude,
                isCurrentLocation = true,
                isDefault = true
            )
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleLocation(
        locationManager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { cont ->
        runCatching {
            locationManager.getCurrentLocation(
                provider,
                null,
                context.mainExecutor
            ) { loc ->
                if (cont.isActive) cont.resume(loc)
            }
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): Triple<String, String, String> {
        if (!Geocoder.isPresent()) {
            return Triple("当前位置", "", "中国")
        }
        val geocoder = Geocoder(context, Locale.CHINA)
        val address: Address? = withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    geocoder.getFromLocation(lat, lon, 1) { addresses ->
                        if (cont.isActive) cont.resume(addresses.firstOrNull())
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        val locality = address?.locality
            ?: address?.subAdminArea
            ?: address?.adminArea
            ?: "当前位置"
        val cleanName = locality.removeSuffix("市").ifBlank { locality }
        return Triple(cleanName, address?.adminArea.orEmpty(), address?.countryName ?: "中国")
    }
}
