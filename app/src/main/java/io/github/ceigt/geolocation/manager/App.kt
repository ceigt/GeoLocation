package io.github.ceigt.geolocation.manager

import android.app.Application
import android.os.Build
import android.util.Log
import io.github.ceigt.geolocation.data.REMOTE_PREFS_GROUP
import io.github.ceigt.geolocation.data.SHARED_PREFS_FILE
import io.github.ceigt.geolocation.data.applicationHookTargets
import io.github.ceigt.geolocation.data.repository.CredentialStore
import io.github.ceigt.geolocation.data.repository.PreferenceSync
import io.github.ceigt.geolocation.data.repository.PreferencesRepository
import io.github.ceigt.geolocation.manager.control.BroadcastControl
import io.github.ceigt.geolocation.manager.control.ControlReceiver
import io.github.ceigt.geolocation.manager.mock.MockLocationService
import io.github.ceigt.geolocation.manager.playback.PlaybackCoordinator
import io.github.ceigt.geolocation.manager.playback.status
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import io.github.ceigt.geolocation.data.repository.LocalPreferences

class App : Application(), XposedServiceHelper.OnServiceListener {
    private var syncJob: Job? = null
    private var boundService: XposedService? = null
    private val serviceGeneration = java.util.concurrent.atomic.AtomicLong()
    companion object {
        private val syncRequests = Channel<Unit>(Channel.CONFLATED)
        private val _syncError = MutableStateFlow(false)
        val syncError = _syncError.asStateFlow()
        fun requestSync() { syncRequests.trySend(Unit) }
        private const val TAG = "GeoLocationApp"
        private val _serviceState = MutableStateFlow<XposedService?>(null)
        private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val serviceState: StateFlow<XposedService?> = _serviceState.asStateFlow()
        val service: XposedService? get() = _serviceState.value   // keep existing callers working
    }

    private val local by lazy { getSharedPreferences(SHARED_PREFS_FILE, MODE_PRIVATE) }
    internal val preferences by lazy {
        PreferencesRepository(local, { service?.getRemotePreferences(REMOTE_PREFS_GROUP) }, { requestSync() })
    }
    internal val broadcastControl by lazy { BroadcastControl(local) { ControlReceiver.setEnabled(this, it) } }
    internal val playback by lazy {
        PlaybackCoordinator(preferences, Build.VERSION.SDK_INT) { MockLocationService.sync(this, it) }
    }
    internal val playbackState by lazy {
        val sdk = Build.VERSION.SDK_INT
        val initial = preferences.currentPlayback().status(
            sdk, service != null, syncError.value, MockLocationService.state.value
        )
        combine(preferences.playbackSettings(), serviceState, syncError, MockLocationService.state) {
                settings, bound, failed, provider ->
            settings.status(sdk, bound != null, failed, provider)
        }.stateIn(applicationScope, SharingStarted.Eagerly, initial)
    }

    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)   // exactly once
        applicationScope.launch {
            try {
                broadcastControl.reconcileControlReceiver()
            } catch (error: Exception) {
                Log.w(TAG, "Control receiver state unavailable", error)
            }
            LocalPreferences.writeMutex.withLock { CredentialStore.migratePlaintext(local) }
        }
    }

    @Synchronized
    override fun onServiceBind(service: XposedService) {
        boundService = service
        val generation = serviceGeneration.incrementAndGet()
        syncJob?.cancel()
        syncJob = applicationScope.launch {
            var imported = false
            var scopeSynced = false
            var retryDelay = 1000L
            while (isActive && generation == serviceGeneration.get()) {
                try {
                    val remote = service.getRemotePreferences(REMOTE_PREFS_GROUP)
                    if (!imported) {
                        PreferenceSync.bind(local, remote)
                        imported = true
                    } else PreferenceSync.flush(local, remote)
                    synchronized(this@App) {
                        if (generation != serviceGeneration.get()) return@launch
                        _serviceState.value = service
                        _syncError.value = false
                    }
                    if (!scopeSynced) {
                        syncScopeToRemotePreferences(service)
                        scopeSynced = true
                    }
                    retryDelay = 1000L
                    if (imported && local.getStringSet(PreferenceSync.PENDING, emptySet()).orEmpty().isEmpty()) {
                        syncRequests.receive()
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    synchronized(this@App) {
                        if (generation != serviceGeneration.get()) return@launch
                        if (!_syncError.value) Log.w(TAG, "Settings sync failed; retrying", error)
                        _syncError.value = true
                    }
                    delay(retryDelay)
                    retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
                }
            }
        }
    }

    @Synchronized
    override fun onServiceDied(service: XposedService) {
        if (boundService !== service) return
        boundService = null
        serviceGeneration.incrementAndGet()
        syncJob?.cancel()
        _serviceState.value = null
        _syncError.value = false
    }

    private suspend fun syncScopeToRemotePreferences(service: XposedService) {
        val targetPackages = applicationHookTargets(service.scope).toSet()
        if (App.service === service) preferences.targets.saveTargetApps(targetPackages)
    }
}
