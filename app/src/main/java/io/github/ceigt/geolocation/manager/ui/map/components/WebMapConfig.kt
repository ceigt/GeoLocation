package io.github.ceigt.geolocation.manager.ui.map.components

import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.geo.CoordinateTransform
import io.github.ceigt.geolocation.data.geo.GeoPoint

internal data class WebMapConfig(
    val provider: MapProvider,
    val baiduMapAk: String,
    val amapWebKey: String,
    val amapSecurityCode: String,
    val googleMapsApiKey: String
) {

    // Only the selected provider participates in controller identity. Editing an
    // inactive provider must not reload the map or hand it unrelated credentials.
    fun normalized(): WebMapConfig = when (provider) {
        MapProvider.BAIDU -> WebMapConfig(provider, baiduMapAk.trim(), "", "", "")
        MapProvider.AMAP -> WebMapConfig(provider, "", amapWebKey.trim(), amapSecurityCode.trim(), "")
        MapProvider.GOOGLE -> WebMapConfig(provider, "", "", "", googleMapsApiKey.trim())
    }

    override fun toString() = "WebMapConfig(provider=$provider)"
}

internal fun GeoPoint.inBounds() = latitude in -90.0..90.0 && longitude in -180.0..180.0

internal fun MapProvider.fromWgs84(point: GeoPoint): GeoPoint = when (this) {
    MapProvider.BAIDU -> CoordinateTransform.wgs84ToBd09(point)
    MapProvider.AMAP -> CoordinateTransform.wgs84ToGcj02(point.latitude, point.longitude)
    MapProvider.GOOGLE -> point
}

internal fun MapProvider.toWgs84(point: GeoPoint): GeoPoint = when (this) {
    MapProvider.BAIDU -> CoordinateTransform.bd09ToWgs84(point)
    MapProvider.AMAP -> CoordinateTransform.gcj02ToWgs84(point)
    MapProvider.GOOGLE -> point
}
