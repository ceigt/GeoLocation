package io.github.ceigt.geolocation.data.repository

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import io.github.ceigt.geolocation.data.*
import io.github.ceigt.geolocation.data.model.LastClickedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow

/**
 * Manager state is durable locally. Hook settings are mirrored through PreferenceSync;
 * offline edits remain pending until LSPosed reconnects. Map credentials stay local.
 *
 * Doubles are encoded as raw long bits because [SharedPreferences] has no putDouble,
 * keeping read/write symmetry with the hook-side PreferencesUtil.
 */
class PreferencesRepository internal constructor(
    private val localPrefs: SharedPreferences,
    private val remote: () -> SharedPreferences? = { null },
    private val requestSync: () -> Unit = {}
) {
    private val tag = "PreferencesRepository"

    private val local = LocalPreferences(localPrefs)
    internal val favorites = FavoritesRepository(local)
    internal val maps = MapPreferences(local)
    internal val targets = TargetPreferences(local, ::editHookSetting)

    // region Write helpers

    private suspend fun editHookSetting(action: SharedPreferences.Editor.() -> Unit) = LocalPreferences.writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val shared = runCatching { remote() }.getOrNull()
            PreferenceSync.edit(localPrefs, shared, action)
            requestSync()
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

    internal fun currentPlayback() = PlaybackSettings.from(localPrefs.all)

    internal suspend fun setRequested(requested: Boolean) =
        editHookSetting { putBoolean(KEY_IS_PLAYING, requested) }

    // endregion

    // region Last Clicked Location (hook-shared)
    fun getLastClickedLocationFlow(): Flow<LastClickedLocation?> =
        local.observe(KEY_LAST_CLICKED_LOCATION) {
            parseLastClickedLocation(it.getString(KEY_LAST_CLICKED_LOCATION, null))
        }

    internal suspend fun saveLastClickedLocation(latitude: Double, longitude: Double) {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val json = JsonCodec.encodeLocation(LastClickedLocation(latitude, longitude))
        editHookSetting { putString(KEY_LAST_CLICKED_LOCATION, json) }
    }

    fun getLastClickedLocation(): LastClickedLocation? =
        parseLastClickedLocation(
            localPrefs.getString(KEY_LAST_CLICKED_LOCATION, null)
        )

    internal suspend fun clearLastClickedLocation() {
        editHookSetting { clearPointAndStop() }
    }

    private fun parseLastClickedLocation(json: String?): LastClickedLocation? {
        if (json == null) return null
        return try {
            JsonCodec.decodeLocation(json)
        } catch (e: Exception) {
            Log.e(tag, "Invalid saved point: " + e.javaClass.simpleName)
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

    /** Both mode flags and any required stop must be in the same commit. */
    internal suspend fun setMode(mock: Boolean, system: Boolean, stop: Boolean) {
        require(!(mock && system))
        editHookSetting {
            if (stop) putBoolean(KEY_IS_PLAYING, false)
            putBoolean(KEY_ENABLE_MOCK_PROVIDER, mock)
            putBoolean(KEY_ENABLE_SYSTEM_HOOKS, system)
        }
    }

    // region Hide Fake Location Toast (hook-shared)
    fun getHideFakeLocationToastFlow(): Flow<Boolean> = local.observe(KEY_HIDE_FAKE_LOCATION_TOAST) { it.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST) }
    suspend fun saveHideFakeLocationToast(hideFakeLocationToast: Boolean) = editHookSetting { putBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, hideFakeLocationToast) }
    fun getHideFakeLocationToast(): Boolean = localPrefs.getBoolean(KEY_HIDE_FAKE_LOCATION_TOAST, DEFAULT_HIDE_FAKE_LOCATION_TOAST)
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
