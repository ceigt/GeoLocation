package io.github.ceigt.geolocation.data.repository

import io.github.ceigt.geolocation.data.*

internal data class PlaybackSettings(
    val requested: Boolean,
    val mock: Boolean,
    val system: Boolean,
    val pending: Boolean,
    val stopPending: Boolean = false,
    val hookStopPending: Boolean = false
) {
    companion object {
        fun from(values: Map<String, *>) = PlaybackSettings(
            requested = values[KEY_IS_PLAYING] == true,
            mock = values[KEY_ENABLE_MOCK_PROVIDER] as? Boolean ?: DEFAULT_ENABLE_MOCK_PROVIDER,
            system = values[KEY_ENABLE_SYSTEM_HOOKS] as? Boolean ?: DEFAULT_ENABLE_SYSTEM_HOOKS,
            pending = (values[PreferenceSync.PENDING] as? Set<*>).orEmpty().isNotEmpty(),
            stopPending = values[KEY_IS_PLAYING] == false &&
                (values[PreferenceSync.PENDING] as? Set<*>).orEmpty().contains(KEY_IS_PLAYING),
            hookStopPending = values[PreferenceSync.HOOK_STOP_PENDING] == true
        )
    }
}
