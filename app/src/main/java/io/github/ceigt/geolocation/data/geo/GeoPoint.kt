package io.github.ceigt.geolocation.data.geo

/** Coordinates stored by GeoLocation are always WGS-84. */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)
