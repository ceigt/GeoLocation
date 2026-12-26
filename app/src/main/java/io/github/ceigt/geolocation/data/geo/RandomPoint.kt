package io.github.ceigt.geolocation.data.geo

import kotlin.math.*

/** Surface displacement in metres. Callers supply their historical radius model. */
internal fun randomPoint(
    latitude: Double, longitude: Double, radius: Double, distanceSample: Double, angleSample: Double,
    earthRadius: Double = 6_371_000.0
): Pair<Double, Double> {
    if (radius <= 0.0 || !radius.isFinite()) return latitude to longitude
    val distance = sqrt(distanceSample.coerceIn(0.0, 1.0)) * radius.coerceAtMost(20_000_000.0) / earthRadius
    val angle = angleSample * 2 * kotlin.math.PI
    val lat = Math.toRadians(latitude)
    val lon = Math.toRadians(longitude)
    val nextLat = asin((sin(lat) * cos(distance) + cos(lat) * sin(distance) * cos(angle)).coerceIn(-1.0, 1.0))
    val nextLon = lon + atan2(sin(angle) * sin(distance) * cos(lat), cos(distance) - sin(lat) * sin(nextLat))
    return Math.toDegrees(nextLat) to ((Math.toDegrees(nextLon) + 540.0) % 360.0 - 180.0)
}
