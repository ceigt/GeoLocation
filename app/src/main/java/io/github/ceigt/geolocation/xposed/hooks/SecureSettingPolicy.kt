package io.github.ceigt.geolocation.xposed.hooks

internal fun syntheticSecureLocationSetting(method: String?, setting: String?): String? {
    if (!method.equals("GET_secure", ignoreCase = true)) return null
    return when (setting) {
        "location_mode" -> "3"
        "location_providers_allowed" -> "gps,network"
        else -> null
    }
}
