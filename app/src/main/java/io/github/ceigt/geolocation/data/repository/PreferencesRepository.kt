package io.github.ceigt.geolocation.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.model.LastClickedLocation
import io.github.ceigt.geolocation.manager.App
import io.github.ceigt.geolocation.manager.mock.MockLocationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import io.github.ceigt.geolocation.manager.control.ControlReceiver

/**
 * Manager state is durable locally. Hook settings are mirrored through PreferenceSync;
 * offline edits remain pending until LSPosed reconnects. Map credentials stay local.
 *
 * Doubles are encoded as raw long bits because [SharedPreferences] has no putDouble,
 * keeping read/write symmetry with the hook-side PreferencesUtil.
 */
class PreferencesRepository(context: Context) {
    private companion object {
        val appCoordinateMutex = Mutex()
    }
    private val tag = "PreferencesRepository"

    private val appContext = context.applicationContext

    private val localPrefs: SharedPreferences =
        appContext.getSharedPreferences(SHARED_PREFS_FILE, Context.MODE_PRIVATE)

    private val local = LocalPreferences(localPrefs)
    internal val favorites = FavoritesRepository(local)
    internal val maps = MapPreferences(local)

    // region Write helpers

    private suspend fun editHookSetting(action: SharedPreferences.Editor.() -> Unit) = LocalPreferences.writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val shared = runCatching { App.service?.getRemotePreferences(REMOTE_PREFS_GROUP) }.getOrNull()
            PreferenceSync.edit(localPrefs, shared, action)
            App.requestSync()
        }
    }

    private inline fun editLocal(action: SharedPreferences.Editor.() -> Unit) {
        localPrefs.edit(action = action)
    }

    private fun readLocalDouble(key: String, default: Double): Double {
        val bits = localPrefs.getLong(key, java.lang.Double.doubleToRawLongBits(default))
        return java.lang.Double.longBitsToDouble(bits)
    }

    // endregion

    // region Disclaimer (local)
    fun hasAcceptedDisclaimer(): Boolean =
        localPrefs.getBoolean(KEY_DISCLAIMER_ACCEPTED, false)

    fun saveDisclaimerAccepted() {
        editLocal { putBoolean(KEY_DISCLAIMER_ACCEPTED, true) }
    }
    // endregion

    // region Is Playing (hook-shared)
    // A mode switch edits several keys in one commit. Read them from one snapshot.
    internal fun playbackSettings(): Flow<PlaybackSettings> = local.observe(
        KEY_IS_PLAYING, KEY_ENABLE_MOCK_PROVIDER, KEY_ENABLE_SYSTEM_HOOKS, PreferenceSync.PENDING
    ) { PlaybackSettings.from(it.all) }

    suspend fun saveIsPlaying(isPlaying: Boolean) {
        if (isPlaying) check(!SystemHookSupport.blocked(android.os.Build.VERSION.SDK_INT, getEnableSystemHooks()))
        if (isPlaying) require(getLastClickedLocation()?.let {
            it.latitude.isFinite() && it.longitude.isFinite() &&
                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
        } == true) { "Select a valid location before starting simulation" }
        editHookSetting { putBoolean(KEY_IS_PLAYING, isPlaying) }
        MockLocationService.sync(appContext, isPlaying && getEnableMockProvider())
    }
    fun getIsPlaying(): Boolean = localPrefs.getBoolean(KEY_IS_PLAYING, false)
    // endregion

    // region Last Clicked Location (hook-shared)
    fun getLastClickedLocationFlow(): Flow<LastClickedLocation?> =
        local.observe(KEY_LAST_CLICKED_LOCATION) {
            parseLastClickedLocation(it.getString(KEY_LAST_CLICKED_LOCATION, null))
        }

    suspend fun saveLastClickedLocation(latitude: Double, longitude: Double) {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val json = JsonCodec.encodeLocation(LastClickedLocation(latitude, longitude))
        editHookSetting { putString(KEY_LAST_CLICKED_LOCATION, json) }
        if (getIsPlaying() && getEnableMockProvider()) {
            MockLocationService.sync(appContext, true)
        }
    }

    fun getLastClickedLocation(): LastClickedLocation? =
        parseLastClickedLocation(
            localPrefs.getString(KEY_LAST_CLICKED_LOCATION, null)
        )

    suspend fun clearLastClickedLocation() {
        editHookSetting { clearPointAndStop() }
        MockLocationService.sync(appContext, false)
        Log.d(tag, "Cleared 'LastClickedLocation' and set 'IsPlaying' to false")
    }

    private fun parseLastClickedLocation(json: String?): LastClickedLocation? {
        if (json == null) return null
        return try {
            JsonCodec.decodeLocation(json)
        } catch (e: Exception) {
            Log.e(tag, "Error parsing LastClickedLocation: ${e.message}")
            null
        }
    }
    // endregion

    // region Use Accuracy / Accuracy (hook-shared)
    fun getUseAccuracyFlow(): Flow<Boolean> = local.observe(KEY_USE_ACCURACY) { it.getBoolean(KEY_USE_ACCURACY, DEFAULT_USE_ACCURACY) }
    suspend fun saveUseAccuracy(useAccuracy: Boolean) {
        editHookSetting { putBoolean(KEY_USE_ACCURACY, useAccuracy) }
    }
    fun getUseAccuracy(): Boolean = localPrefs.getBoolean(KEY_USE_ACCURACY, DEFAULT_USE_ACCURACY)

    fun getAccuracyFlow(): Flow<Double> = local.observe(KEY_ACCURACY) { readLocalDouble(KEY_ACCURACY, DEFAULT_ACCURACY) }
    suspend fun saveAccuracy(accuracy: Double) {
        val bits = java.lang.Double.doubleToRawLongBits(accuracy)
        editHookSetting { putLong(KEY_ACCURACY, bits) }
    }
    fun getAccuracy(): Double = readLocalDouble(KEY_ACCURACY, DEFAULT_ACCURACY)
    // endregion

    // region Use Altitude / Altitude (hook-shared)
    fun getUseAltitudeFlow(): Flow<Boolean> = local.observe(KEY_USE_ALTITUDE) { it.getBoolean(KEY_USE_ALTITUDE, DEFAULT_USE_ALTITUDE) }
    suspend fun saveUseAltitude(useAltitude: Boolean) = editHookSetting { putBoolean(KEY_USE_ALTITUDE, useAltitude) }
    fun getUseAltitude(): Boolean = localPrefs.getBoolean(KEY_USE_ALTITUDE, DEFAULT_USE_ALTITUDE)

    fun getAltitudeFlow(): Flow<Double> = local.observe(KEY_ALTITUDE) { readLocalDouble(KEY_ALTITUDE, DEFAULT_ALTITUDE) }
    suspend fun saveAltitude(altitude: Double) = editHookSetting { putLong(KEY_ALTITUDE, java.lang.Double.doubleToRawLongBits(altitude)) }
    fun getAltitude(): Double = readLocalDouble(KEY_ALTITUDE, DEFAULT_ALTITUDE)
    // endregion

    // region Use Randomize / Randomize Radius (hook-shared)
    fun getUseRandomizeFlow(): Flow<Boolean> = local.observe(KEY_USE_RANDOMIZE) { it.getBoolean(KEY_USE_RANDOMIZE, DEFAULT_USE_RANDOMIZE) }
    suspend fun saveUseRandomize(randomize: Boolean) = editHookSetting { putBoolean(KEY_USE_RANDOMIZE, randomize) }
    fun getUseRandomize(): Boolean = localPrefs.getBoolean(KEY_USE_RANDOMIZE, DEFAULT_USE_RANDOMIZE)

    fun getRandomizeRadiusFlow(): Flow<Double> = local.observe(KEY_RANDOMIZE_RADIUS) { readLocalDouble(KEY_RANDOMIZE_RADIUS, DEFAULT_RANDOMIZE_RADIUS) }
    suspend fun saveRandomizeRadius(radius: Double) = editHookSetting { putLong(KEY_RANDOMIZE_RADIUS, java.lang.Double.doubleToRawLongBits(radius)) }
    fun getRandomizeRadius(): Double = readLocalDouble(KEY_RANDOMIZE_RADIUS, DEFAULT_RANDOMIZE_RADIUS)
    // endregion

    // region Vertical Accuracy (hook-shared)
    fun getUseVerticalAccuracyFlow(): Flow<Boolean> = local.observe(KEY_USE_VERTICAL_ACCURACY) { it.getBoolean(KEY_USE_VERTICAL_ACCURACY, DEFAULT_USE_VERTICAL_ACCURACY) }
    suspend fun saveUseVerticalAccuracy(useVerticalAccuracy: Boolean) = editHookSetting { putBoolean(KEY_USE_VERTICAL_ACCURACY, useVerticalAccuracy) }
    fun getUseVerticalAccuracy(): Boolean = localPrefs.getBoolean(KEY_USE_VERTICAL_ACCURACY, DEFAULT_USE_VERTICAL_ACCURACY)

    fun getVerticalAccuracyFlow(): Flow<Float> = local.observe(KEY_VERTICAL_ACCURACY) { it.getFloat(KEY_VERTICAL_ACCURACY, DEFAULT_VERTICAL_ACCURACY) }
    suspend fun saveVerticalAccuracy(verticalAccuracy: Float) = editHookSetting { putFloat(KEY_VERTICAL_ACCURACY, verticalAccuracy) }
    fun getVerticalAccuracy(): Float = localPrefs.getFloat(KEY_VERTICAL_ACCURACY, DEFAULT_VERTICAL_ACCURACY)
    // endregion

    // region Mean Sea Level (hook-shared)
    fun getUseMeanSeaLevelFlow(): Flow<Boolean> = local.observe(KEY_USE_MEAN_SEA_LEVEL) { it.getBoolean(KEY_USE_MEAN_SEA_LEVEL, DEFAULT_USE_MEAN_SEA_LEVEL) }
    suspend fun saveUseMeanSeaLevel(useMeanSeaLevel: Boolean) = editHookSetting { putBoolean(KEY_USE_MEAN_SEA_LEVEL, useMeanSeaLevel) }
    fun getUseMeanSeaLevel(): Boolean = localPrefs.getBoolean(KEY_USE_MEAN_SEA_LEVEL, DEFAULT_USE_MEAN_SEA_LEVEL)

    fun getMeanSeaLevelFlow(): Flow<Double> = local.observe(KEY_MEAN_SEA_LEVEL) { readLocalDouble(KEY_MEAN_SEA_LEVEL, DEFAULT_MEAN_SEA_LEVEL) }
    suspend fun saveMeanSeaLevel(meanSeaLevel: Double) = editHookSetting { putLong(KEY_MEAN_SEA_LEVEL, java.lang.Double.doubleToRawLongBits(meanSeaLevel)) }
    fun getMeanSeaLevel(): Double = readLocalDouble(KEY_MEAN_SEA_LEVEL, DEFAULT_MEAN_SEA_LEVEL)

    fun getUseMeanSeaLevelAccuracyFlow(): Flow<Boolean> = local.observe(KEY_USE_MEAN_SEA_LEVEL_ACCURACY) { it.getBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY) }
    suspend fun saveUseMeanSeaLevelAccuracy(useMeanSeaLevelAccuracy: Boolean) = editHookSetting { putBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, useMeanSeaLevelAccuracy) }
    fun getUseMeanSeaLevelAccuracy(): Boolean = localPrefs.getBoolean(KEY_USE_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_USE_MEAN_SEA_LEVEL_ACCURACY)

    fun getMeanSeaLevelAccuracyFlow(): Flow<Float> = local.observe(KEY_MEAN_SEA_LEVEL_ACCURACY) { it.getFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_MEAN_SEA_LEVEL_ACCURACY) }
    suspend fun saveMeanSeaLevelAccuracy(meanSeaLevelAccuracy: Float) = editHookSetting { putFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, meanSeaLevelAccuracy) }
    fun getMeanSeaLevelAccuracy(): Float = localPrefs.getFloat(KEY_MEAN_SEA_LEVEL_ACCURACY, DEFAULT_MEAN_SEA_LEVEL_ACCURACY)
    // endregion

    // region Speed (hook-shared)
    fun getUseSpeedFlow(): Flow<Boolean> = local.observe(KEY_USE_SPEED) { it.getBoolean(KEY_USE_SPEED, DEFAULT_USE_SPEED) }
    suspend fun saveUseSpeed(useSpeed: Boolean) = editHookSetting { putBoolean(KEY_USE_SPEED, useSpeed) }
    fun getUseSpeed(): Boolean = localPrefs.getBoolean(KEY_USE_SPEED, DEFAULT_USE_SPEED)

    fun getSpeedFlow(): Flow<Float> = local.observe(KEY_SPEED) { it.getFloat(KEY_SPEED, DEFAULT_SPEED) }
    suspend fun saveSpeed(speed: Float) = editHookSetting { putFloat(KEY_SPEED, speed) }
    fun getSpeed(): Float = localPrefs.getFloat(KEY_SPEED, DEFAULT_SPEED)

    fun getUseSpeedAccuracyFlow(): Flow<Boolean> = local.observe(KEY_USE_SPEED_ACCURACY) { it.getBoolean(KEY_USE_SPEED_ACCURACY, DEFAULT_USE_SPEED_ACCURACY) }
    suspend fun saveUseSpeedAccuracy(useSpeedAccuracy: Boolean) = editHookSetting { putBoolean(KEY_USE_SPEED_ACCURACY, useSpeedAccuracy) }
    fun getUseSpeedAccuracy(): Boolean = localPrefs.getBoolean(KEY_USE_SPEED_ACCURACY, DEFAULT_USE_SPEED_ACCURACY)

    fun getSpeedAccuracyFlow(): Flow<Float> = local.observe(KEY_SPEED_ACCURACY) { it.getFloat(KEY_SPEED_ACCURACY, DEFAULT_SPEED_ACCURACY) }
    suspend fun saveSpeedAccuracy(speedAccuracy: Float) = editHookSetting { putFloat(KEY_SPEED_ACCURACY, speedAccuracy) }
    fun getSpeedAccuracy(): Float = localPrefs.getFloat(KEY_SPEED_ACCURACY, DEFAULT_SPEED_ACCURACY)
    // endregion

    // region Enable System-Level Hooks (hook-shared)
    fun getEnableSystemHooksFlow(): Flow<Boolean> = local.observe(KEY_ENABLE_SYSTEM_HOOKS) { it.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, DEFAULT_ENABLE_SYSTEM_HOOKS) }
    suspend fun saveEnableSystemHooks(enabled: Boolean) = editHookSetting { putBoolean(KEY_ENABLE_SYSTEM_HOOKS, enabled) }
    fun getEnableSystemHooks(): Boolean = localPrefs.getBoolean(KEY_ENABLE_SYSTEM_HOOKS, DEFAULT_ENABLE_SYSTEM_HOOKS)
    // endregion

    // region Mock Provider compatibility mode (local)
    fun getEnableMockProviderFlow(): Flow<Boolean> = local.observe(KEY_ENABLE_MOCK_PROVIDER) {
        it.getBoolean(KEY_ENABLE_MOCK_PROVIDER, DEFAULT_ENABLE_MOCK_PROVIDER)
    }

    /** Commit both mode flags together before reconciling the local provider service. */
    suspend fun saveLocationMode(mockProvider: Boolean, systemHooks: Boolean) {
        require(!(mockProvider && systemHooks))
        require(!SystemHookSupport.blocked(android.os.Build.VERSION.SDK_INT, systemHooks))
        editHookSetting {
            if (SystemHookSupport.blocked(android.os.Build.VERSION.SDK_INT, getEnableSystemHooks())) {
                putBoolean(KEY_IS_PLAYING, false)
            }
            putBoolean(KEY_ENABLE_MOCK_PROVIDER, mockProvider)
            putBoolean(KEY_ENABLE_SYSTEM_HOOKS, systemHooks)
        }
        MockLocationService.sync(appContext, mockProvider && getIsPlaying())
    }

    suspend fun saveEnableMockProvider(enabled: Boolean) {
        // Mirror the selected mode so already-injected Xposed hooks can immediately become
        // inert while Mock Provider is the active location source.
        editHookSetting { putBoolean(KEY_ENABLE_MOCK_PROVIDER, enabled) }
        val shouldRun = enabled && localPrefs.getBoolean(KEY_IS_PLAYING, false)
        MockLocationService.sync(appContext, shouldRun)
    }

    fun getEnableMockProvider(): Boolean =
        localPrefs.getBoolean(KEY_ENABLE_MOCK_PROVIDER, DEFAULT_ENABLE_MOCK_PROVIDER)
    // endregion

    // region Hide Fake Location Toast (hook-shared)
    fun getHideFakeLocationToastFlow(): Flow<Boolean> = local.observe(KEY_HIDE_FAKE_LOCATION_TOAST) { it.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST) }
    suspend fun saveHideFakeLocationToast(hideFakeLocationToast: Boolean) = editHookSetting { putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, hideFakeLocationToast) }
    fun getHideFakeLocationToast(): Boolean = localPrefs.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST)
    // endregion

    // region Target Apps (hook-shared)
    fun getTargetAppsFlow(): Flow<Set<String>> =
        local.observe(KEY_TARGET_APPS) { parseTargetApps(it.getString(KEY_TARGET_APPS, null)) }

    suspend fun saveTargetApps(packageNames: Set<String>) {
        val normalized = packageNames
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val json = JsonCodec.encodeStrings(normalized)
        editHookSetting { putString(KEY_TARGET_APPS, json) }
    }

    private fun parseTargetApps(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return try {
            JsonCodec.decodeStringSet(json)
        } catch (e: Exception) {
            Log.e(tag, "Error parsing target apps: ${e.message}")
            emptySet()
        }
    }
    // endregion

    // region Per-app coordinate systems (hook-shared)
    fun getAppCoordinateSystemsFlow(): Flow<Map<String, CoordinateSystem>> =
        local.observe(KEY_APP_COORDINATE_SYSTEMS) {
            parseAppCoordinateSystems(it.getString(KEY_APP_COORDINATE_SYSTEMS, null))
        }

    suspend fun saveAppCoordinateSystem(packageName: String, coordinateSystem: CoordinateSystem) {
        appCoordinateMutex.withLock {
            val updated = getAppCoordinateSystems().toMutableMap()
            if (coordinateSystem == CoordinateSystem.WGS84) {
                updated.remove(packageName)
            } else {
                updated[packageName] = coordinateSystem
            }
            editHookSetting {
                putString(
                    KEY_APP_COORDINATE_SYSTEMS,
                    JsonCodec.encodeStringMap(updated.mapValues { it.value.name })
                )
            }
        }
    }

    fun getAppCoordinateSystems(): Map<String, CoordinateSystem> =
        parseAppCoordinateSystems(localPrefs.getString(KEY_APP_COORDINATE_SYSTEMS, null))

    private fun parseAppCoordinateSystems(json: String?): Map<String, CoordinateSystem> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching {
            JsonCodec.decodeStringMap(json).mapValues { CoordinateSystem.fromStored(it.value) }
        }.onFailure {
            Log.e(tag, "Error parsing app coordinate systems: ${it.message}")
        }.getOrDefault(emptyMap())
    }
    // endregion

    // region Target app list display (local)
    fun getShowSystemAppsFlow(): Flow<Boolean> =
        local.observe(KEY_SHOW_SYSTEM_APPS) { it.getBoolean(KEY_SHOW_SYSTEM_APPS, false) }

    fun saveShowSystemApps(show: Boolean) {
        editLocal { putBoolean(KEY_SHOW_SYSTEM_APPS, show) }
    }
    // endregion

    // region Broadcast Control (local)
    fun getEnableBroadcastControlFlow(): Flow<Boolean> = local.observe(KEY_ENABLE_BROADCAST_CONTROL) { it.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, DEFAULT_ENABLE_BROADCAST_CONTROL) }
    suspend fun saveEnableBroadcastControl(enable: Boolean) = LocalPreferences.writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val previous = localPrefs.all
            val key = KEY_ENABLE_BROADCAST_CONTROL
            commitOrRestore(localPrefs, localPrefs.edit().putBoolean(key, enable), previous, setOf(key))
            try {
                ControlReceiver.setEnabled(appContext, enable)
            } catch (failure: Exception) {
                localPrefs.edit().putBoolean(key, previous[key] as? Boolean ?: false).commit()
                throw failure
            }
        }
    }

    suspend fun reconcileControlReceiver() = LocalPreferences.writeMutex.withLock {
        ControlReceiver.setEnabled(appContext, localPrefs.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, false))
    }
    // endregion

    // region Language (local; shared with LocaleController)
    fun getLanguageTagFlow(): Flow<String> = local.observe(KEY_LANGUAGE_TAG) { it.getString(KEY_LANGUAGE_TAG, DEFAULT_LANGUAGE_TAG) ?: DEFAULT_LANGUAGE_TAG }
    suspend fun saveLanguageTag(languageTag: String) = local.commit(KEY_LANGUAGE_TAG) { putString(KEY_LANGUAGE_TAG, languageTag) }
    // endregion
}

internal fun SharedPreferences.Editor.clearPointAndStop() {
    remove(KEY_LAST_CLICKED_LOCATION)
    putBoolean(KEY_IS_PLAYING, false)
}
