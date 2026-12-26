package io.github.ceigt.geolocation.data

import io.github.ceigt.geolocation.data.repository.PreferenceSync
import io.github.ceigt.geolocation.data.repository.clearPointAndStop
import io.github.ceigt.geolocation.data.repository.commitOrRestore
import org.junit.Assert.*
import org.junit.Test

class PreferenceSyncTest {
    @Test fun failedModeCommitRestoresBothFlags() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putBoolean(KEY_ENABLE_MOCK_PROVIDER, true)
            .putBoolean(KEY_ENABLE_SYSTEM_HOOKS, false).commit()
        local.rejectWrites = true
        local.updateMemoryOnFailure = true
        try {
            PreferenceSync.edit(local, remote) {
                putBoolean(KEY_ENABLE_MOCK_PROVIDER, false)
                putBoolean(KEY_ENABLE_SYSTEM_HOOKS, true)
            }
            fail("Expected persistence failure")
        } catch (_: IllegalStateException) { }
        assertTrue(local.getBoolean(KEY_ENABLE_MOCK_PROVIDER, false))
        assertFalse(local.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, true))
        assertFalse(remote.contains(KEY_ENABLE_MOCK_PROVIDER))
        assertFalse(remote.contains(KEY_ENABLE_SYSTEM_HOOKS))
    }
    @Test fun failedDiskWriteRestoresMemoryAndDoesNotReachRemote() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putFloat(KEY_SPEED, 1f).commit()
        local.rejectWrites = true
        local.updateMemoryOnFailure = true
        try {
            PreferenceSync.edit(local, remote) { putFloat(KEY_SPEED, 9f) }
            fail("Expected persistence failure")
        } catch (_: IllegalStateException) { }
        assertEquals(1f, local.getFloat(KEY_SPEED, 0f))
        assertFalse(local.contains(PreferenceSync.PENDING))
        assertFalse(remote.contains(KEY_SPEED))
    }
    @Test fun offlineEditsWinWhileExistingRemoteSettingsSurviveUpgrade() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        remote.edit().putBoolean(KEY_IS_PLAYING, true).putLong(KEY_ALTITUDE, 123L).commit()
        local.edit().putBoolean(KEY_ENABLE_MOCK_PROVIDER, true).commit()
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, false) }
        PreferenceSync.bind(local, remote)
        assertFalse(remote.getBoolean(KEY_IS_PLAYING, true))
        assertEquals(123L, local.getLong(KEY_ALTITUDE, 0L))
        assertTrue(remote.getBoolean(KEY_ENABLE_MOCK_PROVIDER, false))
    }

    @Test fun offlineDeletionIsNotResurrectedOnReconnect() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        remote.edit().putString(KEY_LAST_CLICKED_LOCATION, "old").commit()
        PreferenceSync.edit(local, null) { remove(KEY_LAST_CLICKED_LOCATION) }
        PreferenceSync.bind(local, remote)
        assertFalse(local.contains(KEY_LAST_CLICKED_LOCATION))
        assertFalse(remote.contains(KEY_LAST_CLICKED_LOCATION))
    }

    @Test fun failedRemoteWriteRemainsPendingAndDoesNotCopyCredentials() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putString(KEY_AMAP_WEB_KEY, "private-test-key").commit()
        remote.rejectWrites = true
        PreferenceSync.edit(local, remote) { putFloat(KEY_SPEED, 3f) }
        assertEquals(3f, local.getFloat(KEY_SPEED, 0f))
        remote.rejectWrites = false
        PreferenceSync.bind(local, remote)
        assertEquals(3f, remote.getFloat(KEY_SPEED, 0f))
        assertFalse(remote.contains(KEY_AMAP_WEB_KEY))
    }

    @Test fun retryFlushWithoutReconnectCommitsPendingDeletionAndKeepsCredentialsLocal() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        remote.edit().putString(KEY_LAST_CLICKED_LOCATION, "old").commit()
        remote.rejectWrites = true
        PreferenceSync.edit(local, remote) { remove(KEY_LAST_CLICKED_LOCATION) }
        assertTrue(local.getStringSet(PreferenceSync.PENDING, mutableSetOf()).orEmpty().isNotEmpty())
        remote.rejectWrites = false
        PreferenceSync.flush(local, remote)
        assertFalse(remote.contains(KEY_LAST_CLICKED_LOCATION))
        assertFalse(local.contains(PreferenceSync.PENDING))
    }

    @Test fun clearAndStopAreMirroredTogetherAfterReconnect() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        PreferenceSync.edit(local, remote) {
            putString(KEY_LAST_CLICKED_LOCATION, "point")
            putBoolean(KEY_IS_PLAYING, true)
        }
        PreferenceSync.edit(local, null) { clearPointAndStop() }
        PreferenceSync.bind(local, remote)
        for (prefs in listOf(local, remote)) {
            assertFalse(prefs.contains(KEY_LAST_CLICKED_LOCATION))
            assertFalse(prefs.getBoolean(KEY_IS_PLAYING, true))
        }
    }

    @Test fun diskFailurePreservesBothPointAndRunningState() {
        val local = MemoryPreferences()
        local.edit().putString(KEY_LAST_CLICKED_LOCATION, "point").putBoolean(KEY_IS_PLAYING, true).commit()
        local.rejectWrites = true
        local.updateMemoryOnFailure = true
        assertThrows(IllegalStateException::class.java) {
            PreferenceSync.edit(local, null) { clearPointAndStop() }
        }
        assertEquals("point", local.getString(KEY_LAST_CLICKED_LOCATION, null))
        assertTrue(local.getBoolean(KEY_IS_PLAYING, false))
        assertFalse(local.contains(PreferenceSync.PENDING))
    }

    @Test fun failedCredentialWriteRestoresBothValues() {
        val prefs = MemoryPreferences()
        prefs.edit().putString(KEY_AMAP_WEB_KEY, "old").putString(KEY_AMAP_SECURITY_CODE, "oldCode").commit()
        val previous = prefs.all
        prefs.rejectWrites = true
        prefs.updateMemoryOnFailure = true
        assertThrows(IllegalStateException::class.java) {
            commitOrRestore(prefs, prefs.edit().putString(KEY_AMAP_WEB_KEY, "new")
                .putString(KEY_AMAP_SECURITY_CODE, "newCode"), previous,
                setOf(KEY_AMAP_WEB_KEY, KEY_AMAP_SECURITY_CODE))
        }
        assertEquals(previous, prefs.all)
    }

    @Test fun freshRemoteRecoversLocalSettingsWithoutCredentials() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putString(KEY_LAST_CLICKED_LOCATION, "point")
            .putString(KEY_APP_COORDINATE_SYSTEMS, "rules")
            .putString(KEY_GOOGLE_MAPS_API_KEY, "local only").commit()
        PreferenceSync.bind(local, remote)
        for (prefs in listOf(local, remote)) {
            assertEquals("point", prefs.getString(KEY_LAST_CLICKED_LOCATION, null))
            assertEquals("rules", prefs.getString(KEY_APP_COORDINATE_SYSTEMS, null))
            assertFalse(prefs.contains(PreferenceSync.PENDING))
        }
        assertFalse(remote.contains(KEY_GOOGLE_MAPS_API_KEY))
    }

    @Test fun remoteModeIsRestoredWithoutResumingPlayback() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        remote.edit().putBoolean(KEY_ENABLE_MOCK_PROVIDER, true)
            .putBoolean(KEY_IS_PLAYING, true).putString(KEY_LAST_CLICKED_LOCATION, "old").commit()
        PreferenceSync.bind(local, remote)
        for (prefs in listOf(local, remote)) {
            assertTrue(prefs.getBoolean(KEY_ENABLE_MOCK_PROVIDER, false))
            assertFalse(prefs.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, true))
            assertFalse(prefs.getBoolean(KEY_IS_PLAYING, true))
            assertEquals("old", prefs.getString(KEY_LAST_CLICKED_LOCATION, null))
        }
    }

    @Test fun partialMirrorKeepsLocalValuesAndFillsMissingKeysOnly() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putLong(KEY_SPEED, 4L).putBoolean(KEY_ENABLE_SYSTEM_HOOKS, true).commit()
        remote.edit().putLong(KEY_SPEED, 9L).putLong(KEY_ALTITUDE, 7L)
            .putBoolean(KEY_ENABLE_MOCK_PROVIDER, true).commit()
        repeat(2) { PreferenceSync.bind(local, remote) }
        for (prefs in listOf(local, remote)) {
            assertEquals(4L, prefs.getLong(KEY_SPEED, 0L))
            assertEquals(7L, prefs.getLong(KEY_ALTITUDE, 0L))
            assertTrue(prefs.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, false))
            assertFalse(prefs.getBoolean(KEY_ENABLE_MOCK_PROVIDER, true))
        }
    }

    @Test fun failedLocalAcknowledgementCannotClearStopGuard() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        local.edit().putBoolean(KEY_IS_PLAYING, true).commit()
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, false) }
        local.rejectWrites = true
        local.updateMemoryOnFailure = true
        assertThrows(IllegalStateException::class.java) { PreferenceSync.flush(local, remote) }
        assertTrue(local.getBoolean(PreferenceSync.HOOK_STOP_PENDING, false))
        assertTrue(local.contains(PreferenceSync.PENDING))
        assertFalse(remote.contains(PreferenceSync.HOOK_STOP_PENDING))
        local.rejectWrites = false
        PreferenceSync.flush(local, remote)
        assertFalse(local.contains(PreferenceSync.HOOK_STOP_PENDING))
        assertFalse(local.contains(PreferenceSync.PENDING))
    }

    @Test fun cancelledUnsentStartDoesNotRequireAnLsposedConnection() {
        val local = MemoryPreferences()
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, true) }
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, false) }
        assertFalse(local.contains(PreferenceSync.HOOK_STOP_PENDING))
    }

    @Test fun attemptedRemoteStartRequiresStopEvenIfRemoteWriteReportedFailure() {
        val local = MemoryPreferences()
        val remote = MemoryPreferences()
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, true) }
        remote.rejectWrites = true
        remote.updateMemoryOnFailure = true
        assertThrows(IllegalStateException::class.java) { PreferenceSync.flush(local, remote) }
        assertTrue(remote.getBoolean(KEY_IS_PLAYING, false))
        PreferenceSync.edit(local, null) { putBoolean(KEY_IS_PLAYING, false) }
        assertTrue(local.getBoolean(PreferenceSync.HOOK_STOP_PENDING, false))
    }
}
