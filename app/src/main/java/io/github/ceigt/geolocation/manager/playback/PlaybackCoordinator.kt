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
        val enabled = saved.requested && saved.mock && !saved.hookStopPending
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
            checkStartAllowed()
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
        val mock = mode == LocationMode.MOCK_PROVIDER
        val handover = previous.requested && !previous.mock && mock
        val stop = previous.hookStopPending || SystemHookSupport.blocked(sdk, previous.system) ||
            (previous.requested && previous.mock != mock && previous.pending)
        // Persist a stopped state before starting a different provider. A process
        // death or failed remote commit must leave the new source stopped.
        preferences.setMode(mock, system, stop || handover)
        if (handover && !stop && !preferences.currentPlayback().hookStopPending) {
            preferences.setRequested(true)
        }
        reconcile()
        Unit
    }

    private fun checkStartAllowed() {
        val state = preferences.currentPlayback()
        check(!state.hookStopPending && !SystemHookSupport.blocked(sdk, state.system))
    }

    suspend fun applyControlPoint(point: LastClickedLocation, accuracy: Float?, start: Boolean) = serialized {
        if (start) checkStartAllowed()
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
