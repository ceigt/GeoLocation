package io.github.ceigt.geolocation.manager.playback

enum class LocationMode {
    APPLICATION_HOOK,
    SYSTEM_HOOK,
    MOCK_PROVIDER
}

internal fun resolveLocationMode(
    mockProviderEnabled: Boolean,
    systemHooksEnabled: Boolean
): LocationMode = when {
    mockProviderEnabled -> LocationMode.MOCK_PROVIDER
    systemHooksEnabled -> LocationMode.SYSTEM_HOOK
    else -> LocationMode.APPLICATION_HOOK
}
