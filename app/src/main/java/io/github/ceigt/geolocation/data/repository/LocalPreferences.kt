package io.github.ceigt.geolocation.data.repository

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Serialize checked writes across all manager instances, including mirrored edits. */
internal class LocalPreferences(val prefs: SharedPreferences) {
    companion object {
        val writeMutex = Mutex()
    }

    // Preference listeners run on the main thread. Only enqueue an invalidation there.
    fun <T> observe(vararg keys: String, read: (SharedPreferences) -> T): Flow<T> =
        callbackFlow<Unit> {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key in keys) trySend(Unit)
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            trySend(Unit)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.conflate().map { read(prefs) }.flowOn(Dispatchers.IO)

    suspend fun commit(key: String, action: SharedPreferences.Editor.() -> Unit) =
        commit(setOf(key), action)

    suspend fun commit(keys: Set<String>, action: SharedPreferences.Editor.() -> Unit) =
        writeMutex.withLock {
            withContext(Dispatchers.IO) {
                val previous = prefs.all
                val editor = prefs.edit().apply(action)
                commitOrRestore(prefs, editor, previous, keys)
            }
        }
}
