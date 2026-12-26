package io.github.ceigt.geolocation.manager.control

import android.content.SharedPreferences
import io.github.ceigt.geolocation.data.KEY_ENABLE_BROADCAST_CONTROL
import io.github.ceigt.geolocation.data.DEFAULT_ENABLE_BROADCAST_CONTROL
import io.github.ceigt.geolocation.data.repository.LocalPreferences
import io.github.ceigt.geolocation.data.repository.commitOrRestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Reconcile the persisted opt-in and the Android component under the same write lock. */
internal class BroadcastControl(
    private val localPrefs: SharedPreferences,
    private val setEnabled: (Boolean) -> Unit
) {
    private val local = LocalPreferences(localPrefs)
    fun getEnableBroadcastControlFlow(): Flow<Boolean> = local.observe(KEY_ENABLE_BROADCAST_CONTROL) { it.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, DEFAULT_ENABLE_BROADCAST_CONTROL) }
    suspend fun saveEnableBroadcastControl(enable: Boolean) = LocalPreferences.writeMutex.withLock {
        withContext(Dispatchers.IO) {
            val previous = localPrefs.all
            val key = KEY_ENABLE_BROADCAST_CONTROL
            commitOrRestore(localPrefs, localPrefs.edit().putBoolean(key, enable), previous, setOf(key))
            try {
                setEnabled(enable)
            } catch (failure: Exception) {
                val restore = localPrefs.edit()
                if (key in previous) restore.putBoolean(key, previous[key] as? Boolean ?: false)
                else restore.remove(key)
                if (!restore.commit()) failure.addSuppressed(IllegalStateException("Could not restore control opt-in"))
                throw failure
            }
        }
    }

    suspend fun reconcileControlReceiver() = LocalPreferences.writeMutex.withLock {
        setEnabled(localPrefs.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, false))
    }
}
