// LocationUtil.kt
package io.github.ceigt.geolocation.xposed.utils

import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.Random
import io.github.ceigt.geolocation.data.geo.randomPoint

object LocationUtil {
    private const val TAG = "[LocationUtil]"

    @Volatile
    var logger: ((priority: Int, tag: String, message: String) -> Unit)? = null

    private fun log(message: String, priority: Int = Log.INFO) {
        logger?.invoke(priority, TAG, message)
    }

    private const val DEBUG: Boolean = false

    private val random: Random = Random()
    @Volatile private var canAttemptMockProviderHide: Boolean = true
    private var cached: AppliedLocation? = null
    private var offset: Offset? = null

    private class AppliedLocation(
        val config: PreferencesUtil.PreferencesSnapshot,
        val targetPackage: String?,
        val timestamp: Long,
        val values: LocationValues
    )

    private class Offset(
        val latitude: Double,
        val longitude: Double,
        val radius: Double,
        val timestamp: Long,
        val point: Pair<Double, Double>
    )

    @Volatile var targetPackageName: String? = null

    @Synchronized
    fun createFakeLocation(
        originalLocation: Location? = null,
        provider: String = LocationManager.GPS_PROVIDER,
        targetPackage: String? = targetPackageName
    ): Location {
        val config = PreferencesUtil.snapshot()
        val values = valuesFor(config, targetPackage)

        val nowMillis = System.currentTimeMillis()
        val nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
        val sourceProvider = originalLocation?.provider?.takeIf { it.isNotBlank() } ?: provider
        val fakeLocation = if (originalLocation == null) {
            Location(sourceProvider).apply {
                time = nowMillis
                elapsedRealtimeNanos = nowElapsedNanos
                // Location#isComplete requires accuracy. Several one-shot and vendor location
                // clients discard a newly constructed Location when this flag is absent.
                accuracy = FALLBACK_ACCURACY_METERS
            }
        } else {
            Location(sourceProvider).apply {
                // Emit a fresh, complete fix. Preserving a stale timestamp can make Tencent and
                // fused clients ignore an otherwise valid replacement.
                time = nowMillis
                accuracy = if (originalLocation.hasAccuracy() && originalLocation.accuracy.isFinite()) {
                    originalLocation.accuracy.coerceAtLeast(0F)
                } else FALLBACK_ACCURACY_METERS
                if (originalLocation.hasBearing()) bearing = originalLocation.bearing
                if (originalLocation.hasBearingAccuracy()) bearingAccuracyDegrees = originalLocation.bearingAccuracyDegrees
                elapsedRealtimeNanos = nowElapsedNanos
                if (originalLocation.hasVerticalAccuracy()) verticalAccuracyMeters = originalLocation.verticalAccuracyMeters
            }
        }

        fakeLocation.latitude = values.latitude
        fakeLocation.longitude = values.longitude

        if (config.useAccuracy) {
            fakeLocation.accuracy = values.accuracy
        }

        if (config.useAltitude) {
            fakeLocation.altitude = values.altitude
        }

        if (config.useVerticalAccuracy) {
            fakeLocation.verticalAccuracyMeters = values.verticalAccuracy
        }

        if (config.useSpeed) {
            fakeLocation.speed = values.speed
        }

        val adjustedSpeed = compatibleSpeed(targetPackage, fakeLocation.speed)
        if (adjustedSpeed != fakeLocation.speed) {
            fakeLocation.speed = adjustedSpeed
        }

        if (config.useSpeedAccuracy) {
            fakeLocation.speedAccuracyMetersPerSecond = values.speedAccuracy
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (config.useMeanSeaLevel) {
                fakeLocation.mslAltitudeMeters = values.meanSeaLevel
            }

            if (config.useMeanSeaLevelAccuracy) {
                fakeLocation.mslAltitudeAccuracyMeters = values.meanSeaLevelAccuracy
            }
        }

        // Keep the Location payload consistent with the synthetic GNSS status dispatched by the
        // system hook. AMap 6.x treats an otherwise valid GPS fix with a missing/zero `satellites`
        // extra as simulated and discards it before the application callback.
        fakeLocation.extras = Bundle().apply {
            putInt("satellites", SYNTHETIC_SATELLITE_COUNT)
        }

        attemptHideMockProvider(fakeLocation)

        return fakeLocation
    }

    private const val SYNTHETIC_SATELLITE_COUNT = 8

    private fun attemptHideMockProvider(fakeLocation: Location) {
        if (!canAttemptMockProviderHide) return
        try {
            HiddenApiBypass.invoke(fakeLocation.javaClass, fakeLocation, "setIsFromMockProvider", false)
            if (DEBUG) {
                log("invoked hidden API - setIsFromMockProvider: false)")
            }
        } catch (e: Exception) {
            // A missing/blocked hidden API will fail the same way for every Location instance.
            // Circuit-break after the first failure instead of paying exception cost per update.
            canAttemptMockProviderHide = false
            log("Not possible to hide mock provider - ${e.message}", priority = Log.ERROR)
        }
    }

    @Synchronized
    internal fun valuesFor(
        config: PreferencesUtil.PreferencesSnapshot,
        targetPackage: String? = targetPackageName
    ): LocationValues {
        val now = SystemClock.elapsedRealtimeNanos()
        val previous = cached
        if (previous != null && config === previous.config && targetPackage == previous.targetPackage &&
            (!config.useRandomize || now - previous.timestamp < RANDOMIZATION_INTERVAL_NANOS)) {
            return previous.values
        }
        val values = resolveLocationValues(config, targetPackage) { lat, lon, radius ->
            val saved = offset
            if (saved != null && saved.latitude == lat && saved.longitude == lon && saved.radius == radius &&
                now - saved.timestamp < RANDOMIZATION_INTERVAL_NANOS) {
                saved.point
            } else {
                randomPoint(lat, lon, radius, random.nextDouble(), random.nextDouble(), 6_378_137.0)
                    .also { offset = Offset(lat, lon, radius, now, it) }
            }
        }
        cached = AppliedLocation(config, targetPackage, now, values)
        return values
    }

    private const val RANDOMIZATION_INTERVAL_NANOS = 1_000_000_000L
    private const val FALLBACK_ACCURACY_METERS = 5F
}
