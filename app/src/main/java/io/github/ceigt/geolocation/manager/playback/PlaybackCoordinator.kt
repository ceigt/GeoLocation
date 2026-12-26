package io.github.ceigt.geolocation.manager.playback

import io.github.ceigt.geolocation.data.SystemHookSupport
import io.github.ceigt.geolocation.data.model.LastClickedLocation
import io.github.ceigt.geolocation.data.repository.PlaybackSettings
import io.github.ceigt.geolocation.data.repository.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Serialize playback commands for the map, settings, favorites and authorized broadcasts.
 * A failed commit never reaches the service. Once accepted, finish reconciliation
 * even if the caller leaves its screen.
 */
internal class PlaybackCoordinator(
    private val preferences: PreferencesRepository,
    private val sdk: Int,
    private val syncProvider: (Boolean) -> Unit
) {
    private val lock = Mutex()

    private suspend fun <T> serialized(command: suspend () -> T): T = lock.withLock {
        withContext(Dispatchers.IO + NonCancellable) { command() }
    }

    private suspend fun reconcile(refreshOnly: Boolean = false): PlaybackSettings {
        val saved = preferences.currentPlayback()
        val enabled = saved.requested && saved.mock
        if (enabled || !refreshOnly) {
            try {
                syncProvider(enabled)
            } catch (error: Exception) {
                // A failed handover must never resume an earlier source on its own.
                if (saved.requested) preferences.setRequested(false)
                throw error
            }
        }
        return saved
    }

    // A fresh foreground session can outlive a stopped or force-closed provider.
    // Give START_STICKY a chance to restore first. Never auto-start a lost session.
    suspend fun clearInterruptedProvider(state: () -> RuntimeState): Boolean = serialized {
        val saved = preferences.currentPlayback()
        if (!saved.mock || !saved.requested || state() !in setOf(RuntimeState.STOPPED, RuntimeState.ERROR)) {
            return@serialized false
        }
        preferences.setRequested(false)
        true
    }

    suspend fun toggle(): PlaybackSettings = serialized {
        changeRequested(!preferences.currentPlayback().requested)
    }

    suspend fun setPlaying(enabled: Boolean) = serialized { changeRequested(enabled) }

    private suspend fun changeRequested(enabled: Boolean): PlaybackSettings {
        if (enabled) {
            check(!SystemHookSupport.blocked(sdk, preferences.currentPlayback().system))
            val point = preferences.getLastClickedLocation()
            require(point != null && point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0) {
                "Select a valid location before starting simulation"
            }
        }
        preferences.setRequested(enabled)
        return reconcile()
    }

    suspend fun selectMode(mode: LocationMode) = serialized {
        val system = mode == LocationMode.SYSTEM_HOOK
        require(!SystemHookSupport.blocked(sdk, system))
        val previous = preferences.currentPlayback()
        val stop = SystemHookSupport.blocked(sdk, previous.system) ||
            (previous.requested && previous.mock != (mode == LocationMode.MOCK_PROVIDER) && previous.pending)
        preferences.setMode(mode == LocationMode.MOCK_PROVIDER, system, stop)
        val saved = preferences.currentPlayback()
        if (saved.requested && saved.mock && !previous.mock && saved.pending) {
            // Do not start a second source while the first still has unsynced settings.
            preferences.setRequested(false)
        }
        reconcile()
        Unit
    }

    suspend fun applyControlPoint(point: LastClickedLocation, accuracy: Float?, start: Boolean) = serialized {
        if (start) check(!SystemHookSupport.blocked(sdk, preferences.currentPlayback().system))
        preferences.saveControlPoint(point, accuracy, start)
        reconcile(refreshOnly = !start)
    }

    suspend fun selectPoint(latitude: Double, longitude: Double) = serialized {
        preferences.saveLastClickedLocation(latitude, longitude)
        reconcile(refreshOnly = true)
        Unit
    }

    suspend fun clearPoint() = serialized {
        preferences.clearLastClickedLocation()
        syncProvider(false)
    }
}
