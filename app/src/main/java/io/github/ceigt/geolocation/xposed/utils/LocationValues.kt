package io.github.ceigt.geolocation.xposed.utils

import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.geo.CoordinateTransform
import io.github.ceigt.geolocation.data.geo.GeoPoint

/** One read-only set of values per request. Do not log point data. */
internal class LocationValues(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val altitude: Double,
    val verticalAccuracy: Float,
    val meanSeaLevel: Double,
    val meanSeaLevelAccuracy: Float,
    val speed: Float,
    val speedAccuracy: Float
)

internal fun resolveLocationValues(
    config: PreferencesUtil.PreferencesSnapshot,
    targetPackage: String?,
    sample: (Double, Double, Double) -> Pair<Double, Double>
): LocationValues {
    val saved = config.lastClickedLocation
    val point = if (saved == null) GeoPoint(0.0, 0.0) else {
        val stored = GeoPoint(saved.latitude, saved.longitude)
        when (config.appCoordinateSystems[targetPackage] ?: CoordinateSystem.WGS84) {
            CoordinateSystem.WGS84 -> stored
            CoordinateSystem.GCJ02 -> CoordinateTransform.wgs84ToGcj02(stored.latitude, stored.longitude)
            CoordinateSystem.BD09 -> CoordinateTransform.wgs84ToBd09(stored)
        }
    }
    val offset = if (saved != null && config.useRandomize)
        sample(point.latitude, point.longitude, config.randomizeRadius) else null
    return LocationValues(
        offset?.first ?: point.latitude,
        offset?.second ?: point.longitude,
        if (config.useAccuracy) config.accuracy.toFloat() else DEFAULT_ACCURACY.toFloat(),
        if (config.useAltitude) config.altitude else DEFAULT_ALTITUDE,
        if (config.useVerticalAccuracy) config.verticalAccuracy else DEFAULT_VERTICAL_ACCURACY,
        if (config.useMeanSeaLevel) config.meanSeaLevel else DEFAULT_MEAN_SEA_LEVEL,
        if (config.useMeanSeaLevelAccuracy) config.meanSeaLevelAccuracy else DEFAULT_MEAN_SEA_LEVEL_ACCURACY,
        if (config.useSpeed) config.speed else DEFAULT_SPEED,
        if (config.useSpeedAccuracy) config.speedAccuracy else DEFAULT_SPEED_ACCURACY
    )
}
