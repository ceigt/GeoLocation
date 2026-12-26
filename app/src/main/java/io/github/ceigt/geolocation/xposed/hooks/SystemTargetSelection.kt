package io.github.ceigt.geolocation.xposed.hooks

internal fun selectSystemTargetPackage(
    packages: Set<String>,
    configuredTargets: Set<String>
): String? {
    fun isThirdParty(packageName: String): Boolean =
        packageName != "android" &&
            packageName != "system" &&
            packageName != "com.android.phone" &&
            packageName != io.github.ceigt.geolocation.data.MANAGER_APP_PACKAGE_NAME &&
            !packageName.startsWith("android.") &&
            !packageName.startsWith("com.android.")

    // Explicit third-party entries win so their coordinate selection is honored. System-only
    // scope entries are bookkeeping and must never mask the actual receiving application.
    val explicit = packages.filter { it in configuredTargets && isThirdParty(it) }
    if (explicit.size == 1) return explicit.single()
    if (explicit.size > 1) return null
    return packages.filter(::isThirdParty).singleOrNull()
}

internal fun selectVerifiedSystemTargetPackage(
    uidPackages: Set<String>, requestedPackage: String?, configuredTargets: Set<String>
): String? = if (requestedPackage != null && requestedPackage in uidPackages) {
    selectSystemTargetPackage(setOf(requestedPackage), configuredTargets)
} else selectSystemTargetPackage(uidPackages, configuredTargets)
