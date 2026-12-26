package io.github.ceigt.geolocation.xposed.hooks

import android.Manifest
import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager

/** Evaluate the existing Android user, permission and AppOps checks per delivery.
 * Only reflection metadata is cached. Authorization is never cached.
 */
internal class SystemLocationAuthorization(private val members: ReflectionCache) {
    fun mayDeliver(context: Context, service: Any, uid: Int, pid: Int, packageName: String,
        gnss: Boolean = false, diagnostic: (String) -> Unit = {}): Boolean {
        val user = UserHandle.getUserHandleForUid(uid)
        val users = context.getSystemService(UserManager::class.java) ?: return false
        if (users.isQuietModeEnabled(user)) return false
        if (methodOf(UserManager::class.java, "isUserUnlocked", UserHandle::class.java).invoke(users, user) != true) return false
        val fine = SystemLocationPrivacy.hasFine(context, uid, pid)
        val coarse = SystemLocationPrivacy.hasCoarse(context, uid, pid)
        if (!fine && !coarse) { diagnostic("location-permission-denied"); return false }
        if (gnss && !fine) return false
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val operation = if (fine) AppOpsManager.OPSTR_FINE_LOCATION else AppOpsManager.OPSTR_COARSE_LOCATION
        val mode = appOps.noteOpNoThrow(operation, uid, packageName, null, "GeoLocation callback authorization")
        val foreground = ForegroundLocationAccess.systemCapability(context, uid)
            ?: (context.getSystemService(ActivityManager::class.java)?.runningAppProcesses
                ?.any { it.uid == uid && it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND } == true)
        if (!foreground && context.checkPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION, pid, uid) != PackageManager.PERMISSION_GRANTED) {
            diagnostic("background-permission-denied; appOp=$mode"); return false
        }
        val savedAllowed = storedAuthorization(context, uid, packageName, appOps, foreground, operation)
        val allowed = savedAllowed && (mode == AppOpsManager.MODE_ALLOWED ||
            (mode == AppOpsManager.MODE_FOREGROUND && foreground) || !realLocationEnabled(context, service, uid))
        if (!allowed) diagnostic("appOp-denied=$mode; foreground=$foreground")
        return allowed
    }

    private fun storedAuthorization(
        context: Context, uid: Int, packageName: String,
        appOps: AppOpsManager,
        foreground: Boolean,
        operation: String
    ): Boolean {
        val user = UserHandle.getUserHandleForUid(uid)
        val users = context.getSystemService(UserManager::class.java) ?: return false
        val restrictions = methodOf(UserManager::class.java, "getUserRestrictions", UserHandle::class.java)
            .invoke(users, user) as Bundle
        if (restrictions.getBoolean("no_share_location") || restrictions.getBoolean("no_config_location")) return false
        val pm = context.packageManager
        val suspended = methodOf(pm.javaClass, "isPackageSuspendedForUser", String::class.java, Int::class.javaPrimitiveType!!)
            .invoke(pm, packageName, uid / 100000) as Boolean
        if (suspended) return false
        val type = AppOpsManager::class.java
        val op = methodOf(type, "strOpToOp", String::class.java).invoke(null, operation) as Int
        val defaultMode = methodOf(type, "opToDefaultMode", Int::class.javaPrimitiveType!!).invoke(null, op) as Int
        val service = (members.field(type, "mService") ?: error("Missing AppOps service")).get(appOps)
        val uidOps = methodOf(service.javaClass, "getUidOps", Int::class.javaPrimitiveType!!, IntArray::class.java)
            .invoke(service, uid, intArrayOf(op))
        val packageOps = methodOf(type, "getOpsForPackage", Int::class.javaPrimitiveType!!, String::class.java, IntArray::class.java)
            .invoke(appOps, uid, packageName, intArrayOf(op))
        fun savedMode(value: Any?): Int? {
            for (pkg in value as? List<*> ?: emptyList<Any>()) {
                if (pkg == null) continue
                val operations = methodOf(pkg.javaClass, "getOps").invoke(pkg) as List<*>
                for (operation in operations.filterNotNull()) {
                    if (methodOf(operation.javaClass, "getOp").invoke(operation) == op)
                        return methodOf(operation.javaClass, "getMode").invoke(operation) as Int
                }
            }
            return null
        }
        return SyntheticLocationAccess.allowed(savedMode(uidOps), savedMode(packageOps), defaultMode, foreground)
    }

    fun realLocationEnabled(context: Context, service: Any, uid: Int): Boolean =
        runCatching {
            methodOf(service.javaClass, "isLocationEnabledForUser", Int::class.javaPrimitiveType!!)
                .invoke(service, uid / 100000) as Boolean
        }.getOrElse {
            val userContext = methodOf(Context::class.java, "createContextAsUser", UserHandle::class.java, Int::class.javaPrimitiveType!!)
                .invoke(context, UserHandle.getUserHandleForUid(uid), 0) as Context
            userContext.getSystemService(LocationManager::class.java).isLocationEnabled
        }

    private fun methodOf(type: Class<*>, name: String, vararg parameters: Class<*>) =
        members.method(type, name, *parameters) ?: error("Missing callback method: $name")
}
