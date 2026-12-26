package io.github.ceigt.geolocation.manager.control

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.ceigt.geolocation.data.KEY_ENABLE_BROADCAST_CONTROL
import io.github.ceigt.geolocation.data.SHARED_PREFS_FILE
import io.github.ceigt.geolocation.data.model.LastClickedLocation
import io.github.ceigt.geolocation.manager.App
import io.github.ceigt.geolocation.manager.SettingsWriter

class ControlReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ControlReceiver"

        // Android can instantiate a receiver per delivery. Queue before leaving onReceive
        // so independent IO dispatches cannot reorder a START followed by a STOP.
        private val commands by lazy {
            SettingsWriter { error ->
                Log.e(TAG, "Control request failed: ${error.javaClass.simpleName}")
            }
        }

        internal fun setEnabled(context: Context, enabled: Boolean) {
            val component = android.content.ComponentName(context, ControlReceiver::class.java)
            val pm = context.packageManager
            val state = if (enabled) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val current = pm.getComponentEnabledSetting(component)
            if (current == state || (!enabled && current == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)) return
            pm.setComponentEnabledSetting(component, state, android.content.pm.PackageManager.DONT_KILL_APP)
        }

        const val ACTION_START = "io.github.ceigt.geolocation.action.START"
        const val ACTION_STOP = "io.github.ceigt.geolocation.action.STOP"
        const val ACTION_SET_LOCATION = "io.github.ceigt.geolocation.action.SET_LOCATION"

        const val EXTRA_LATITUDE = "latitude"
        const val EXTRA_LONGITUDE = "longitude"
        const val EXTRA_ACCURACY = "accuracy"
        const val EXTRA_START = "start"

        private const val LAT_MIN = -90.0
        private const val LAT_MAX = 90.0
        private const val LON_MIN = -180.0
        private const val LON_MAX = 180.0
        private const val ACCURACY_MAX_METERS = 100_000f
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_START && action != ACTION_STOP && action != ACTION_SET_LOCATION) return
        val app = context.applicationContext as? App ?: return
        val preferences = app.getSharedPreferences(SHARED_PREFS_FILE, Context.MODE_PRIVATE)
        fun enabled(): Boolean = try {
            preferences.getBoolean(KEY_ENABLE_BROADCAST_CONTROL, false)
        } catch (_: ClassCastException) {
            false
        }
        if (!enabled()) return
        val pendingResult = goAsync()

        commands.enqueueControl(::enabled, pendingResult::finish) {
            when (action) {
                ACTION_START -> handleStart(intent, app)
                ACTION_STOP -> app.playback.setPlaying(false)
                ACTION_SET_LOCATION -> handleSetLocation(intent, app)
                else -> Unit
            }
        }
    }

    private suspend fun handleStart(intent: Intent, app: App) {
        if (!intent.hasExtra(EXTRA_LATITUDE) && !intent.hasExtra(EXTRA_LONGITUDE)) {
            app.playback.setPlaying(true)
            return
        }
        val point = parseCoordinates(intent) ?: return
        app.playback.applyControlPoint(point, null, true)
    }

    private suspend fun handleSetLocation(intent: Intent, app: App) {
        val point = parseCoordinates(intent) ?: return
        val accuracy = if (intent.hasExtra(EXTRA_ACCURACY)) {
            intent.getFloatExtra(EXTRA_ACCURACY, Float.NaN).takeIf { it in 0f..ACCURACY_MAX_METERS }
                ?: return
        } else null
        app.playback.applyControlPoint(point, accuracy, intent.getBooleanExtra(EXTRA_START, false))
    }

    private fun parseCoordinates(intent: Intent): LastClickedLocation? {
        val lat = intent.getDoubleExtra(EXTRA_LATITUDE, Double.NaN)
        val lon = intent.getDoubleExtra(EXTRA_LONGITUDE, Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) {
            Log.w(TAG, "Rejecting non-finite latitude/longitude")
            return null
        }
        if (lat < LAT_MIN || lat > LAT_MAX || lon < LON_MIN || lon > LON_MAX) {
            Log.w(TAG, "Rejecting out-of-range coordinates")
            return null
        }
        return LastClickedLocation(lat, lon)
    }
}

/** Recheck opt-in at dequeue time and release every asynchronous broadcast exactly once. */
internal fun SettingsWriter.enqueueControl(
    enabled: () -> Boolean,
    finish: () -> Unit,
    command: suspend () -> Unit
) {
    var accepted = false
    try {
        accepted = enqueue {
            try {
                if (enabled()) command()
            } finally {
                finish()
            }
        }
    } finally {
        if (!accepted) finish()
    }
}
