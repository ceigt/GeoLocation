package io.github.ceigt.geolocation.xposed.hooks

/** Read framework argument metadata separately from recipient selection. */
internal class FrameworkPackageReader(private val members: ReflectionCache) {
    private companion object {
        const val MAX_PACKAGE_SCAN_DEPTH = 5
        private val PACKAGE_FIELDS = listOf(
            "mPackageName",
            "packageName",
            "callingPackage",
            "mCallingPackage",
            "mCallerPackageName",
            "callerPackageName",
            "mOpPackageName",
            "opPackageName"
        )
        private val PACKAGE_METHODS = listOf(
            "getPackageName",
            "getCallingPackage",
            "getCallerPackageName",
            "getOpPackageName"
        )
        private val NESTED_FIELDS = listOf(
            "mIdentity",
            "mCallerIdentity",
            "callerIdentity",
            "identity",
            "mCallingIdentity",
            "callingIdentity",
            "mAttributionSource",
            "attributionSource",
            "mNext",
            "next",
            "mWorkSource",
            "workSource",
            "mRequest",
            "request",
            "mLocationRequest",
            "locationRequest",
            "mListener",
            "listener",
            "mKey",
            "key",
            "mOwner",
            "owner",
            "mRegistration",
            "registration"
        )
        private val NESTED_METHODS = listOf(
            "getAttributionSource",
            "getIdentity",
            "getNext",
            "getWorkSource",
            "getLocationRequest",
            "getListener",
            "getKey",
            "getOwner"
        )
    }

    fun collectPackageNames(value: Any?): Set<String> {
        return collectPackageNames(value, mutableSetOf(), 0)
    }

    private fun collectPackageNames(value: Any?, visited: MutableSet<Int>, depth: Int): Set<String> {
        if (value == null || depth > MAX_PACKAGE_SCAN_DEPTH) return emptySet()
        if (value is String) return setOfNotNull(value.takeIf(::looksLikePackageName))

        val identity = System.identityHashCode(value)
        if (!visited.add(identity)) return emptySet()

        val packageNames = linkedSetOf<String>()

        if (value is Iterable<*>) {
            value.forEach { packageNames += collectPackageNames(it, visited, depth + 1) }
            return packageNames
        }

        if (value is Map<*, *>) {
            value.forEach { (key, mapValue) ->
                packageNames += collectPackageNames(key, visited, depth + 1)
                packageNames += collectPackageNames(mapValue, visited, depth + 1)
            }
            return packageNames
        }

        packageNames += collectWorkSourcePackageNames(value)

        PACKAGE_FIELDS.forEach { fieldName ->
            val packageName = members.field(value.javaClass, fieldName)?.get(value) as? String
            packageName?.takeIf(::looksLikePackageName)?.let(packageNames::add)
        }

        PACKAGE_METHODS.forEach { methodName ->
            val packageName = runCatching {
                members.method(value.javaClass, methodName)?.invoke(value) as? String
            }.getOrNull()
            packageName?.takeIf(::looksLikePackageName)?.let(packageNames::add)
        }

        NESTED_FIELDS.forEach { fieldName ->
            packageNames += collectPackageNames(members.field(value.javaClass, fieldName)?.get(value), visited, depth + 1)
        }

        NESTED_METHODS.forEach { methodName ->
            val nestedValue = runCatching {
                members.method(value.javaClass, methodName)?.invoke(value)
            }.getOrNull()
            packageNames += collectPackageNames(nestedValue, visited, depth + 1)
        }

        return packageNames
    }

    private fun collectWorkSourcePackageNames(value: Any): Set<String> {
        if (value.javaClass.name != "android.os.WorkSource") return emptySet()

        val packageNames = linkedSetOf<String>()
        val size = runCatching {
            members.method(value.javaClass, "size")?.invoke(value) as? Int
        }.getOrNull() ?: return emptySet()

        repeat(size) { index ->
            val name = runCatching {
                members.method(value.javaClass, "getName", Integer.TYPE)?.invoke(value, index) as? String
            }.getOrNull()
            name?.takeIf(::looksLikePackageName)?.let(packageNames::add)
        }

        return packageNames
    }

    private fun looksLikePackageName(value: String?): Boolean {
        return value != null && "." in value && !value.startsWith("android.location.")
    }
}
