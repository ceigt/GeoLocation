package io.github.ceigt.geolocation.manager.ui.map

import androidx.annotation.StringRes
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.SystemHookSupport
import io.github.ceigt.geolocation.data.repository.PlaybackSettings
import io.github.ceigt.geolocation.manager.mock.MockLocationService.Companion.RuntimeState

internal enum class PlaybackPhase { IDLE, WAITING, RUNNING }

internal data class PlaybackStatus(
    val phase: PlaybackPhase,
    val blocked: Boolean,
    val mockFailed: Boolean,
    @StringRes val message: Int?
)

// A successful settings sync does not prove delivery in another process.
internal fun PlaybackSettings.status(
    sdk: Int,
    connected: Boolean,
    syncFailed: Boolean,
    provider: RuntimeState
): PlaybackStatus {
    val blocked = SystemHookSupport.blocked(sdk, system)
    val ready = if (mock) provider == RuntimeState.RUNNING else connected && !pending && !syncFailed
    val phase = when {
        !requested -> PlaybackPhase.IDLE
        blocked || !ready -> PlaybackPhase.WAITING
        else -> PlaybackPhase.RUNNING
    }
    val message = when {
        blocked -> R.string.system_hooks_unsupported_version
        mock -> null
        syncFailed -> R.string.hook_status_sync_failed
        !connected && (requested || pending) -> R.string.hook_status_waiting
        pending -> R.string.hook_status_syncing
        requested -> R.string.hook_status_unverified
        else -> null
    }
    return PlaybackStatus(phase, blocked, mock && provider == RuntimeState.ERROR, message)
}
