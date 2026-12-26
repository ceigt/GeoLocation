package io.github.ceigt.geolocation.data.repository

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import io.github.ceigt.geolocation.data.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class TargetPreferences(
    private val local: LocalPreferences,
    private val editHookSetting: suspend (SharedPreferences.Editor.() -> Unit) -> Unit
) {
    private val appCoordinateMutex = Mutex()

    suspend fun saveTargetApps(packageNames: Set<String>) {
        val normalized = packageNames
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val json = JsonCodec.encodeStrings(normalized)
        editHookSetting { putString(KEY_TARGET_APPS, json) }
    }

    // region Per-app coordinate systems (hook-shared)
    fun getAppCoordinateSystemsFlow(): Flow<Map<String, CoordinateSystem>> =
        local.observe(KEY_APP_COORDINATE_SYSTEMS) {
            parseAppCoordinateSystems(it.getString(KEY_APP_COORDINATE_SYSTEMS, null))
        }

    suspend fun saveAppCoordinateSystem(packageName: String, coordinateSystem: CoordinateSystem) {
        appCoordinateMutex.withLock {
            // An unreadable map must never become the starting point for an overwrite.
            val raw = local.prefs.getString(KEY_APP_COORDINATE_SYSTEMS, null)
            val updated = if (raw == null) mutableMapOf<String, String>() else
                JsonCodec.decodeStringMapForEdit(raw).toMutableMap()
            if (coordinateSystem == CoordinateSystem.WGS84) {
                updated.remove(packageName)
            } else {
                updated[packageName] = coordinateSystem.name
            }
            editHookSetting {
                putString(
                    KEY_APP_COORDINATE_SYSTEMS,
                    JsonCodec.encodeStringMap(updated)
                )
            }
        }
    }

    fun getAppCoordinateSystems(): Map<String, CoordinateSystem> =
        parseAppCoordinateSystems(local.prefs.getString(KEY_APP_COORDINATE_SYSTEMS, null))

    private fun parseAppCoordinateSystems(json: String?): Map<String, CoordinateSystem> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            JsonCodec.decodeStringMap(json).mapValues { CoordinateSystem.fromStored(it.value) }
        }.onFailure {
            Log.e("TargetPreferences", "Invalid coordinate preferences")
        }.getOrDefault(emptyMap())
    }
    // endregion

    // region Target app list display (local)
    fun getShowSystemAppsFlow(): Flow<Boolean> =
        local.observe(KEY_SHOW_SYSTEM_APPS) { it.getBoolean(KEY_SHOW_SYSTEM_APPS, false) }

    fun saveShowSystemApps(show: Boolean) {
        local.prefs.edit { putBoolean(KEY_SHOW_SYSTEM_APPS, show) }
    }
    // endregion
}
