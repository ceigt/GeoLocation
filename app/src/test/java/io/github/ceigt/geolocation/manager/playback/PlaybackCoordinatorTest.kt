package io.github.ceigt.geolocation.manager.playback

import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.repository.PreferencesRepository
import io.github.ceigt.geolocation.manager.control.BroadcastControl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PlaybackCoordinatorTest {
    private val local = MemoryPreferences()
    private val remote = MemoryPreferences()
    private val repo = PreferencesRepository(local, { remote })
    private val effects = mutableListOf<Boolean>()
    private val playback = PlaybackCoordinator(repo, 36) { enabled ->
        // Read back at the service boundary, not after the test has finished.
        assertEquals(enabled, repo.currentPlayback().let { it.mock && it.requested })
        effects.add(enabled)
    }

    @Test fun switchesWhilePlayingReconcileWithCommittedMode() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        playback.selectMode(LocationMode.MOCK_PROVIDER)
        playback.selectMode(LocationMode.APPLICATION_HOOK)
        assertEquals(listOf(true, false), effects)
        assertFalse(repo.currentPlayback().pending)
        assertFalse(remote.getBoolean(KEY_ENABLE_MOCK_PROVIDER, true))
    }

    @Test fun failedCommitDoesNotStartService() {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        local.rejectWrites = true
        local.updateMemoryOnFailure = true
        assertThrows(IllegalStateException::class.java) {
            runBlocking { playback.selectMode(LocationMode.MOCK_PROVIDER) }
        }
        assertTrue(effects.isEmpty())
        assertFalse(repo.currentPlayback().mock)
        assertTrue(remote.all.isEmpty())
    }

    @Test fun unsupportedModeOnUpgradeStopsBeforeSwitching() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).putBoolean(KEY_ENABLE_SYSTEM_HOOKS, true).commit()
        PlaybackCoordinator(repo, 37) { effects.add(it) }.selectMode(LocationMode.MOCK_PROVIDER)
        assertFalse(repo.currentPlayback().requested)
        assertEquals(listOf(false), effects)
    }

    @Test fun startWithoutPointHasNoSideEffects() {
        assertThrows(IllegalArgumentException::class.java) { runBlocking { playback.toggle() } }
        assertTrue(effects.isEmpty())
        assertTrue(local.all.isEmpty())
    }

    @Test fun clearingPointCommitsStopAndRemovalTogether() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).putBoolean(KEY_ENABLE_MOCK_PROVIDER, true)
            .putString(KEY_LAST_CLICKED_LOCATION, "old").commit()
        playback.clearPoint()
        assertFalse(local.contains(KEY_LAST_CLICKED_LOCATION))
        assertFalse(repo.currentPlayback().requested)
        assertEquals(listOf(false), effects)
    }

    @Test fun failedReceiverEnableRestoresPreviousOptIn() {
        val control = BroadcastControl(local) { error("Component unavailable") }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { control.saveEnableBroadcastControl(true) }
        }
        assertFalse(local.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, false))
    }

    @Test fun pendingStopSurvivesRemoteOutage() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        val offline = PreferencesRepository(local, { error("Disconnected") })
        PlaybackCoordinator(offline, 36) { effects.add(it) }.setPlaying(false)
        assertTrue(offline.currentPlayback().pending)
        assertFalse(offline.currentPlayback().requested)
        assertEquals(listOf(false), effects)
    }

    @Test fun failedHandoverLeavesModeSelectedAndPlaybackStopped() {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        val failed = PlaybackCoordinator(repo, 36) { error("service rejected") }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { failed.selectMode(LocationMode.MOCK_PROVIDER) }
        }
        assertTrue(repo.currentPlayback().mock)
        assertFalse(repo.currentPlayback().requested)
        assertFalse(remote.getBoolean(KEY_IS_PLAYING, true))
    }

    @Test fun interruptedProviderClearsOnlyAStaleRequest() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).putBoolean(KEY_ENABLE_MOCK_PROVIDER, true).commit()
        assertFalse(playback.clearInterruptedProvider { RuntimeState.STARTING })
        assertFalse(playback.clearInterruptedProvider { RuntimeState.RUNNING })
        assertTrue(playback.clearInterruptedProvider { RuntimeState.STOPPED })
        assertFalse(playback.clearInterruptedProvider { RuntimeState.STOPPED })
        assertFalse(repo.currentPlayback().requested)
        assertTrue(effects.isEmpty())
    }

    @Test fun interruptedProviderCannotCancelAHookSession() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        assertFalse(playback.clearInterruptedProvider { RuntimeState.STOPPED })
        assertTrue(repo.currentPlayback().requested)
    }

    @Test fun failedRemoteHandoverDoesNotRunTwoSources() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        remote.rejectWrites = true
        playback.selectMode(LocationMode.MOCK_PROVIDER)
        assertEquals(listOf(false), effects)
        assertTrue(repo.currentPlayback().stopPending)
        assertFalse(repo.currentPlayback().requested)
    }

    @Test fun invalidControlAccuracyCommitsNothing() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { playback.applyControlPoint(io.github.ceigt.geolocation.data.model.LastClickedLocation(1.0, 2.0), Float.NaN, true) }
        }
        assertTrue(local.all.isEmpty())
        assertTrue(effects.isEmpty())
    }

    @Test fun unconfirmedHookStopBlocksMapAndBroadcastStartsUntilAcknowledged() = runBlocking {
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        remote.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        remote.rejectWrites = true
        playback.selectMode(LocationMode.MOCK_PROVIDER)
        val state = repo.currentPlayback()
        assertTrue(state.mock && state.hookStopPending && !state.requested)
        val ui = state.status(36, false, false, RuntimeState.STOPPED)
        assertTrue(ui.blocked)
        assertEquals(io.github.ceigt.geolocation.R.string.hook_stop_unconfirmed, ui.message)
        assertTrue(runCatching { playback.setPlaying(true) }.exceptionOrNull() is IllegalStateException)
        val point = io.github.ceigt.geolocation.data.model.LastClickedLocation(1.0, 2.0)
        assertTrue(runCatching { playback.applyControlPoint(point, null, true) }.exceptionOrNull() is IllegalStateException)
        remote.rejectWrites = false
        io.github.ceigt.geolocation.data.repository.PreferenceSync.bind(local, remote)
        assertFalse(repo.currentPlayback().hookStopPending)
        assertFalse(repo.currentPlayback().requested)
        assertFalse(remote.getBoolean(KEY_IS_PLAYING, true))
        assertEquals(listOf(false), effects)
    }

    @Test fun standaloneMockDoesNotWaitForHookSync() = runBlocking {
        val offline = PreferencesRepository(local, { null })
        val coordinator = PlaybackCoordinator(offline, 36) { effects.add(it) }
        coordinator.selectMode(LocationMode.MOCK_PROVIDER)
        coordinator.setPlaying(false)
        val status = offline.currentPlayback().status(36, false, false, RuntimeState.STOPPED)
        assertFalse(status.blocked)
        assertNull(status.message)
    }
}
