package io.github.ceigt.geolocation.manager.control

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.ceigt.geolocation.data.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ControlReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ControlReceiver"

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
        val preferences = context.getSharedPreferences(io.github.ceigt.geolocation.data.SHARED_PREFS_FILE, Context.MODE_PRIVATE)
        if (!preferences.getBoolean(io.github.ceigt.geolocation.data.KEY_ENABLE_BROADCAST_CONTROL, false)) return
        val action = intent.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val repository = PreferencesRepository(appContext)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_START -> handleStart(intent, repository)
                    ACTION_STOP -> repository.saveIsPlaying(false)
                    ACTION_SET_LOCATION -> handleSetLocation(intent, repository)
                    else -> Log.w(TAG, "Unknown action: $action")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling $action: ${e.message}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleStart(intent: Intent, repository: PreferencesRepository) {
        if (intent.hasExtra(EXTRA_LATITUDE) && intent.hasExtra(EXTRA_LONGITUDE)) {
            val coords = parseCoordinates(intent)
            if (coords == null) return
            repository.saveLastClickedLocation(coords.first, coords.second)
        }
        repository.saveIsPlaying(true)
    }

    private suspend fun handleSetLocation(intent: Intent, repository: PreferencesRepository) {
        val coords = parseCoordinates(intent) ?: return
        repository.saveLastClickedLocation(coords.first, coords.second)

        if (intent.hasExtra(EXTRA_ACCURACY)) {
            val accuracy = intent.getFloatExtra(EXTRA_ACCURACY, Float.NaN)
            if (accuracy.isFinite() && accuracy >= 0f && accuracy <= ACCURACY_MAX_METERS) {
                repository.saveUseAccuracy(true)
                repository.saveAccuracy(accuracy.toDouble())
            } else {
                Log.w(TAG, "Ignoring out-of-range accuracy: $accuracy")
            }
        }

        if (intent.getBooleanExtra(EXTRA_START, false)) {
            repository.saveIsPlaying(true)
        }
    }

    private fun parseCoordinates(intent: Intent): Pair<Double, Double>? {
        val lat = intent.getDoubleExtra(EXTRA_LATITUDE, Double.NaN)
        val lon = intent.getDoubleExtra(EXTRA_LONGITUDE, Double.NaN)
        if (!lat.isFinite() || !lon.isFinite()) {
            Log.w(TAG, "Rejecting non-finite latitude/longitude")
            return null
        }
        if (lat < LAT_MIN || lat > LAT_MAX || lon < LON_MIN || lon > LON_MAX) {
            Log.w(TAG, "Rejecting out-of-range coordinates lat=$lat lon=$lon")
            return null
        }
        return lat to lon
    }
}
