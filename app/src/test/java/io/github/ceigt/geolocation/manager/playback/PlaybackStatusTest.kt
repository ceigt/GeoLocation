package io.github.ceigt.geolocation.manager.playback

import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.repository.PlaybackSettings
import io.github.ceigt.geolocation.data.repository.PreferenceSync
import org.junit.Assert.*
import org.junit.Test

class PlaybackStatusTest {
    private val requested = PlaybackSettings(true, false, false, false)

    @Test fun cleanInstallStartsIdle() {
        val initial = PlaybackSettings.from(emptyMap<String, Any>())
        assertEquals(requested.copy(requested = false), initial)
        assertEquals(PlaybackPhase.IDLE, initial.status(36, false, false, RuntimeState.STOPPED).phase)
    }

    @Test fun pendingChangesComeFromTheSameSnapshot() {
        val snapshot = PlaybackSettings.from(mapOf(
            KEY_IS_PLAYING to true,
            KEY_ENABLE_SYSTEM_HOOKS to true,
            KEY_ENABLE_MOCK_PROVIDER to false,
            PreferenceSync.PENDING to setOf(KEY_IS_PLAYING)
        ))
        assertEquals(requested.copy(system = true, pending = true), snapshot)
        val state = snapshot.status(36, true, false, RuntimeState.STOPPED)
        assertEquals(PlaybackPhase.WAITING, state.phase)
        assertEquals(R.string.hook_status_syncing, state.message)
    }

    @Test fun disconnectedAndFailedSyncCannotReportRunning() {
        val waiting = requested.status(36, false, false, RuntimeState.STOPPED)
        assertEquals(R.string.hook_status_waiting, waiting.message)
        assertEquals(PlaybackPhase.WAITING, waiting.phase)
        val failed = requested.status(36, true, true, RuntimeState.STOPPED)
        assertEquals(R.string.hook_status_sync_failed, failed.message)
        assertEquals(PlaybackPhase.WAITING, failed.phase)
    }

    @Test fun reconnectDoesNotClaimVerifiedDelivery() {
        val state = requested.status(36, true, false, RuntimeState.STOPPED)
        assertEquals(PlaybackPhase.RUNNING, state.phase)
        assertEquals(R.string.hook_status_unverified, state.message)
    }

    @Test fun unsupportedSystemModeRemainsCancellable() {
        val state = requested.copy(system = true).status(37, true, false, RuntimeState.STOPPED)
        assertTrue(state.blocked)
        assertEquals(PlaybackPhase.WAITING, state.phase)
        assertEquals(R.string.system_hooks_unsupported_version, state.message)
    }

    @Test fun standaloneProviderDoesNotWaitForRemoteSettings() {
        val mock = requested.copy(mock = true, pending = true)
        val state = mock.status(36, false, true, RuntimeState.RUNNING)
        assertEquals(PlaybackPhase.RUNNING, state.phase)
        assertNull(state.message)
        assertEquals(PlaybackPhase.WAITING, mock.status(36, false, false, RuntimeState.STARTING).phase)
    }

    @Test fun providerErrorsOnlyApplyToProviderMode() {
        val stopped = requested.copy(requested = false, mock = true)
        val state = stopped.status(36, false, false, RuntimeState.ERROR)
        assertTrue(state.mockFailed)
        assertEquals(PlaybackPhase.IDLE, state.phase)
        assertFalse(requested.status(36, true, false, RuntimeState.ERROR).mockFailed)
    }

    @Test fun unsyncedStopIsNotReportedAsACompletedStop() {
        val state = PlaybackSettings.from(mapOf(
            KEY_IS_PLAYING to false,
            PreferenceSync.PENDING to setOf(KEY_IS_PLAYING)
        ))
        assertEquals(R.string.stop_pending_sync, state.status(36, false, false, RuntimeState.STOPPED).message)
        assertEquals(R.string.stop_pending_sync, state.status(36, true, true, RuntimeState.STOPPED).message)
        assertFalse(PlaybackSettings.from(mapOf(KEY_IS_PLAYING to false)).stopPending)
    }
}
