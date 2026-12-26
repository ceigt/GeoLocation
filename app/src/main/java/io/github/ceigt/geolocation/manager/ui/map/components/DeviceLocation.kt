package io.github.ceigt.geolocation.manager.ui.map.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import io.github.ceigt.geolocation.data.geo.GeoPoint

internal fun isUsableDeviceFix(mock: Boolean, timestamp: Long, now: Long): Boolean =
    !mock && timestamp > 0L && now >= timestamp && now - timestamp <= 120_000_000_000L

internal fun getLastKnownDeviceLocation(context: Context): DeviceLocation? {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) return null

    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    val providers = runCatching { locationManager.getProviders(true) }.getOrDefault(emptyList())
    val bestLocation = providers
        .mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }
        .filter { fix ->
            @Suppress("DEPRECATION")
            val mock = if (android.os.Build.VERSION.SDK_INT >= 31) fix.isMock else fix.isFromMockProvider
            isUsableDeviceFix(mock, fix.elapsedRealtimeNanos, android.os.SystemClock.elapsedRealtimeNanos()) &&
                fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0
        }
        .maxByOrNull { it.elapsedRealtimeNanos }
        ?: return null

    return DeviceLocation(
        point = GeoPoint(bestLocation.latitude, bestLocation.longitude),
        accuracy = bestLocation.accuracy.takeIf { it > 0f } ?: 5f
    )
}

internal data class DeviceLocation(
    val point: GeoPoint,
    val accuracy: Float
)
