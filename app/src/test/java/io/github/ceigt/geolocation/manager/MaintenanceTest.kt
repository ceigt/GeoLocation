package io.github.ceigt.geolocation.manager

import io.github.ceigt.geolocation.data.SystemHookSupport
import io.github.ceigt.geolocation.manager.ui.map.GeoPoint
import io.github.ceigt.geolocation.manager.ui.map.MapViewModel
import io.github.ceigt.geolocation.manager.ui.map.components.isUsableDeviceFix
import io.github.ceigt.geolocation.manager.ui.targetapps.TargetAppItem
import org.junit.Assert.*
import org.junit.Test

class MaintenanceTest {
    @Test fun restartExcludesFrameworkAndSystemApps() {
        val app = TargetAppItem("test", "org.example.test", isSelected = true)
        assertTrue(app.canRelaunch)
        assertFalse(app.copy(isSelected = false).canRelaunch)
        assertFalse(app.copy(isSystemApp = true).canRelaunch)
        assertFalse(app.copy(isScopeOnly = true).canRelaunch)
        assertFalse(app.copy(packageName = "com.android.phone").canRelaunch)
        assertFalse(app.copy(packageName = "io.github.ceigt.geolocation").canRelaunch)
    }

    @Test fun upgradeBlocksOnlyUnsupportedSystemMode() {
        assertTrue(SystemHookSupport.blocked(37, true))
        assertFalse(SystemHookSupport.blocked(37, false))
        assertFalse(SystemHookSupport.blocked(36, true))
    }

    @Test fun stopAndCancelStayAvailableWithoutAPoint() {
        val idle = MapViewModel.MapUiState()
        assertFalse(idle.isFabClickable)
        assertTrue(idle.copy(isPlaying = true).isFabClickable)
        assertTrue(idle.copy(isStarting = true, systemBlocked = true).isFabClickable)
        assertFalse(idle.copy(systemBlocked = true, lastClickedLocation = GeoPoint(1.0, 1.0)).isFabClickable)
    }

    @Test fun myLocationRejectsMockStaleOrInvalidTimestamps() {
        val now = 240_000_000_000L
        assertTrue(isUsableDeviceFix(false, now - 120_000_000_000L, now))
        assertFalse(isUsableDeviceFix(false, now - 120_000_000_001L, now))
        assertFalse(isUsableDeviceFix(true, now, now))
        assertFalse(isUsableDeviceFix(false, now + 1, now))
        assertFalse(isUsableDeviceFix(false, 0, now))
    }
}
