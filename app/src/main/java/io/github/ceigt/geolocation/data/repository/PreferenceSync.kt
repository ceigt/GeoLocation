package io.github.ceigt.geolocation.data.repository

import android.content.SharedPreferences
import io.github.ceigt.geolocation.data.*

/** Local settings are durable. Only explicitly mirrored keys may cross the process boundary. */
internal object PreferenceSync {
    internal const val PENDING = "pending_hook_settings"
    // Local only. An offline Mock session has no Hook to stop and never sets this flag.
    internal const val HOOK_STOP_PENDING = "unconfirmed_hook_stop"
    // An offline start cancelled before the first remote write never reached a Hook.
    private const val UNSENT_START = "unsent_playback_start"
    private val playbackKeys = setOf(KEY_ENABLE_MOCK_PROVIDER, KEY_ENABLE_SYSTEM_HOOKS, KEY_IS_PLAYING)
    private val keys = setOf(
        KEY_IS_PLAYING, KEY_LAST_CLICKED_LOCATION, KEY_ENABLE_MOCK_PROVIDER,
        KEY_ENABLE_SYSTEM_HOOKS, KEY_TARGET_APPS, KEY_APP_COORDINATE_SYSTEMS,
        KEY_USE_ACCURACY, KEY_ACCURACY, KEY_USE_ALTITUDE, KEY_ALTITUDE,
        KEY_USE_RANDOMIZE, KEY_RANDOMIZE_RADIUS, KEY_USE_VERTICAL_ACCURACY, KEY_VERTICAL_ACCURACY,
        KEY_USE_MEAN_SEA_LEVEL, KEY_MEAN_SEA_LEVEL, KEY_USE_MEAN_SEA_LEVEL_ACCURACY,
        KEY_MEAN_SEA_LEVEL_ACCURACY, KEY_USE_SPEED, KEY_SPEED, KEY_USE_SPEED_ACCURACY,
        KEY_SPEED_ACCURACY, KEY_HIDE_FAKE_LOCATION_TOAST
    )

    @Synchronized
    fun edit(local: SharedPreferences, remote: SharedPreferences?, action: SharedPreferences.Editor.() -> Unit) {
        val previous = local.all
        val editor = local.edit()
        val changed = mutableSetOf<String>()
        var requested: Boolean? = null
        val recording = object : SharedPreferences.Editor by editor {
            override fun putBoolean(key: String, value: Boolean) = apply {
                if (key == KEY_IS_PLAYING) requested = value
                changed += key
                editor.putBoolean(key, value)
            }
            override fun putString(key: String, value: String?) = apply { changed += key; editor.putString(key, value) }
            override fun putLong(key: String, value: Long) = apply { changed += key; editor.putLong(key, value) }
            override fun putFloat(key: String, value: Float) = apply { changed += key; editor.putFloat(key, value) }
            override fun putInt(key: String, value: Int) = apply { changed += key; editor.putInt(key, value) }
            override fun putStringSet(key: String, value: MutableSet<String>?) = apply { changed += key; editor.putStringSet(key, value) }
            override fun remove(key: String) = apply { changed += key; editor.remove(key) }
            override fun clear(): SharedPreferences.Editor = error("Shared settings must be removed explicitly")
        }
        recording.action()
        require(changed.all { it in keys }) { "Only hook settings may be mirrored" }
        val stoppingHook = requested == false && previous[KEY_IS_PLAYING] == true &&
            previous[KEY_ENABLE_MOCK_PROVIDER] != true
        check(requested != true || previous[HOOK_STOP_PENDING] != true) { "Hook stop has not synced" }
        if (stoppingHook && previous[UNSENT_START] != true) editor.putBoolean(HOOK_STOP_PENDING, true)
        if (requested == false) editor.remove(UNSENT_START)
        if (remote == null && requested == true && previous[KEY_IS_PLAYING] != true) {
            editor.putBoolean(UNSENT_START, true)
        }
        val pending = local.getStringSet(PENDING, emptySet()).orEmpty() + changed
        commitOrRestore(local, editor.putStringSet(PENDING, pending), previous, changed + PENDING + HOOK_STOP_PENDING + UNSENT_START)
        if (remote != null) runCatching { flush(local, remote) }
    }

    @Synchronized
    fun bind(local: SharedPreferences, remote: SharedPreferences) {
        val localValues = local.all
        val remoteValues = remote.all
        val pending = local.getStringSet(PENDING, emptySet()).orEmpty().intersect(keys).toMutableSet()
        val editor = local.edit()
        val imported = mutableSetOf<String>()

        // Absence on a fresh remote is not a deletion. Explicit local deletions
        // remain in pending and are never backfilled from the remote.
        for (key in keys - playbackKeys - pending) {
            when {
                key in localValues -> if (localValues[key] != remoteValues[key]) pending += key
                key in remoteValues -> {
                    put(editor, key, remoteValues[key])
                    imported += key
                }
            }
        }

        // Resolve the two mode flags as a pair. A restored preference store must
        // never resume playback solely because another process retained a request.
        val hasMode = KEY_ENABLE_MOCK_PROVIDER in localValues || KEY_ENABLE_SYSTEM_HOOKS in localValues
        val source = if (hasMode || KEY_IS_PLAYING in localValues) localValues else remoteValues
        val mock = source[KEY_ENABLE_MOCK_PROVIDER] == true
        val system = !mock && source[KEY_ENABLE_SYSTEM_HOOKS] == true
        val waitingForStop = localValues[HOOK_STOP_PENDING] == true
        val requested = !waitingForStop && localValues[KEY_IS_PLAYING] == true
        val remoteHook = remoteValues[KEY_IS_PLAYING] == true && remoteValues[KEY_ENABLE_MOCK_PROVIDER] != true
        val stoppingHook = waitingForStop || (remoteHook && (!requested || mock))
        if (stoppingHook) {
            editor.putBoolean(HOOK_STOP_PENDING, true)
            pending += KEY_IS_PLAYING
        }
        for ((key, value) in mapOf(
            KEY_ENABLE_MOCK_PROVIDER to mock,
            KEY_ENABLE_SYSTEM_HOOKS to system,
            KEY_IS_PLAYING to (requested && !stoppingHook)
        )) {
            if (localValues[key] != value) {
                editor.putBoolean(key, value)
                imported += key
            }
            if (remoteValues[key] != value) pending += key
        }
        if (pending.isEmpty()) editor.remove(PENDING) else editor.putStringSet(PENDING, pending)
        commitOrRestore(local, editor, localValues, imported + PENDING + HOOK_STOP_PENDING)
        flush(local, remote)
    }

    @Synchronized
    fun flush(local: SharedPreferences, remote: SharedPreferences) {
        val pending = local.getStringSet(PENDING, emptySet()).orEmpty().intersect(keys)
        if (pending.isEmpty()) return
        val values = local.all
        if (KEY_IS_PLAYING in pending && values[UNSENT_START] == true) {
            // A failed Binder call can still have changed remote state.
            commitOrRestore(local, local.edit().remove(UNSENT_START), values, setOf(UNSENT_START))
        }
        val editor = remote.edit()
        for (key in pending) put(editor, key, values[key])
        check(editor.commit()) { "Remote settings write failed" }
        // Clear the interlock only after the remote commit AND local acknowledgement succeed.
        val ack = local.edit().remove(PENDING).remove(HOOK_STOP_PENDING)
        commitOrRestore(local, ack, values, setOf(PENDING, HOOK_STOP_PENDING))
    }

    private fun put(editor: SharedPreferences.Editor, key: String, value: Any?) {
        when (value) {
            null -> editor.remove(key)
            is Boolean -> editor.putBoolean(key, value)
            is String -> editor.putString(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Int -> editor.putInt(key, value)
            else -> error("Unsupported shared preference type")
        }
    }
}
