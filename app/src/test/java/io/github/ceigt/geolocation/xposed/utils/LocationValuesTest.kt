package io.github.ceigt.geolocation.xposed.utils

import io.github.ceigt.geolocation.data.model.LastClickedLocation
import org.junit.Assert.*
import org.junit.Test

class LocationValuesTest {
    private val settings = PreferencesUtil.PreferencesSnapshot(
        lastClickedLocation = LastClickedLocation(1.0, 2.0),
        useAccuracy = true, accuracy = 8.0, useAltitude = true, altitude = 50.0
    )

    @Test fun immutableValuesDoNotChangeWhenNextPointIsRead() {
        val first = resolveLocationValues(settings, null) { _, _, _ -> error("Unexpected sample") }
        val next = settings.copy(lastClickedLocation = LastClickedLocation(3.0, 4.0), useAccuracy = false)
        val second = resolveLocationValues(next, null) { _, _, _ -> error("Unexpected sample") }
        assertEquals(1.0, first.latitude, 0.0)
        assertEquals(8f, first.accuracy, 0f)
        assertEquals(3.0, second.latitude, 0.0)
        assertEquals(0f, second.accuracy, 0f)
    }

    @Test fun clearedPointCannotReusePreviousCoordinates() {
        val cleared = settings.copy(lastClickedLocation = null, useRandomize = true)
        val value = resolveLocationValues(cleared, null) { _, _, _ -> error("Unexpected sample") }
        assertEquals(0.0, value.latitude, 0.0)
        assertEquals(0.0, value.longitude, 0.0)
    }

    @Test fun optionalValuesUseDefaultsAfterSwitchOff() {
        val disabled = settings.copy(useAltitude = false, speed = 20f, useSpeed = false)
        val value = resolveLocationValues(disabled, null) { _, _, _ -> error("Unexpected sample") }
        assertEquals(0.0, value.altitude, 0.0)
        assertEquals(0f, value.speed, 0f)
    }
}
