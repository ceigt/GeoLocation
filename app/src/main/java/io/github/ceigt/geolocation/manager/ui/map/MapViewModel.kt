package io.github.ceigt.geolocation.manager.ui.map

import android.app.Application
import io.github.ceigt.geolocation.manager.playback.RuntimeState
import io.github.ceigt.geolocation.manager.playback.LocationMode
import io.github.ceigt.geolocation.data.MapProvider
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.geo.GeoPoint
import io.github.ceigt.geolocation.data.model.FavoriteLocation
import io.github.ceigt.geolocation.manager.App
import io.github.ceigt.geolocation.manager.mock.MockLocationService
import io.github.ceigt.geolocation.manager.playback.PlaybackPhase
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Sealed classes to represent different dialog states
 */
sealed class DialogState {
    object Hidden : DialogState()
    object Visible : DialogState()
}

/**
 * Sealed class to represent different loading states
 */
sealed class LoadingState {
    object Loading : LoadingState()
    object Loaded : LoadingState()
}

data class PlaceSearchResult(
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * ViewModel for the Map screen that manages map-related state and operations.
 */
class MapViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as App
    private val preferencesRepository = app.preferences
    private val searches = RequestSlot<String>()
    private var placeSearchTimeoutJob: Job? = null
    private val addresses = RequestSlot<GeoPoint>()
    private var reverseGeocodeJob: Job? = null
    private var mapActive = false
    private var mapQuotaDialogShownThisSession = false
    private val pendingToggle = java.util.concurrent.atomic.AtomicBoolean()
    private val _saveError = MutableStateFlow(false)
    val saveError = _saveError.asStateFlow()
    fun clearSaveError() { _saveError.value = false }
    private val writer = io.github.ceigt.geolocation.manager.SettingsWriter { error ->
        android.util.Log.e("MapViewModel", "Map save failed: ${error.javaClass.simpleName}")
        _saveError.value = true
    }

    /**
     * Represents field input state with value and validation error message
     */
    data class InputFieldState(val value: String = "", @StringRes val errorMessageRes: Int? = null)

    /**
     * Represents the UI state for the favorites input dialog
     */
    data class FavoritesInputState(
        val name: InputFieldState = InputFieldState(),
        val latitude: InputFieldState = InputFieldState(),
        val longitude: InputFieldState = InputFieldState()
    )

    /**
     * Represents the complete UI state for the Map screen
     */
    data class MapUiState(
        val isPlaying: Boolean = false,
        val isStarting: Boolean = false,
        val savingFavorite: Boolean = false,
        val favoriteSaveFailed: Boolean = false,
        val systemBlocked: Boolean = false,
        val moduleUnavailable: Boolean = false,
        val mockFailed: Boolean = false,
        val hookStatus: String? = null,
        val lastClickedLocation: GeoPoint? = null,
        val userLocation: GeoPoint? = null,
        val loadingState: LoadingState = LoadingState.Loading,
        val mapZoom: Double? = null,
        val addToFavoritesState: FavoritesInputState = FavoritesInputState(),
        val addToFavoritesDialogState: DialogState = DialogState.Hidden,
        val placeSearchQuery: String = "",
        val isPlaceSearchLoading: Boolean = false,
        val placeSearchResults: List<PlaceSearchResult> = emptyList(),
        @StringRes val placeSearchErrorMessageRes: Int? = null,
        val selectedLocationAddress: String? = null,
        // Stored independently from the formatted address because providers can return a
        // separator-free full address that cannot be safely shortened by string parsing.
        val selectedLocationPoiTitle: String? = null,
        val isSelectedLocationAddressLoading: Boolean = false,
        @StringRes val selectedLocationAddressMessageRes: Int? = null,
        val showMapQuotaDialog: Boolean = false,
    ) {
        val isFabClickable: Boolean
            get() = isPlaying || isStarting || (lastClickedLocation != null && !systemBlocked)
    }

    // Private mutable state
    private val _uiState = MutableStateFlow(MapUiState())

    // Public immutable state
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    // Events
    private val _goToPointEvent = MutableSharedFlow<GeoPoint>()
    val goToPointEvent: SharedFlow<GeoPoint> = _goToPointEvent.asSharedFlow()

    private val _centerMapEvent = MutableSharedFlow<Unit>()
    val centerMapEvent: SharedFlow<Unit> = _centerMapEvent.asSharedFlow()

    private val placeSearchRequests = Channel<MapRequest<String>>(Channel.CONFLATED)
    internal val placeSearchEvent = placeSearchRequests.receiveAsFlow()

    private val reverseGeocodeRequests = Channel<MapRequest<GeoPoint>>(Channel.CONFLATED)
    internal val reverseGeocodeEvent = reverseGeocodeRequests.receiveAsFlow()

    private val _playbackNotice = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val playbackNotice = _playbackNotice.asSharedFlow()

    init {
        viewModelScope.launch {
            combine(app.playbackState, MockLocationService.state) { status, state ->
                status.mode == LocationMode.MOCK_PROVIDER &&
                    status.phase == PlaybackPhase.WAITING &&
                    (state == RuntimeState.STOPPED || state == RuntimeState.ERROR)
            }.distinctUntilChanged().collectLatest { interrupted ->
                if (!interrupted) return@collectLatest
                delay(3_000L)
                writer.enqueue {
                    if (app.playback.clearInterruptedProvider { MockLocationService.state.value }) {
                        _playbackNotice.tryEmit(R.string.mock_interrupted)
                    }
                }
            }
        }
        viewModelScope.launch {
            app.playbackState.collect { status ->
                val message = status.message?.let { getApplication<Application>().getString(it) }
                _uiState.update {
                    it.copy(
                        hookStatus = message,
                        moduleUnavailable = status.moduleUnavailable,
                        systemBlocked = status.blocked,
                        isPlaying = status.phase == PlaybackPhase.RUNNING,
                        isStarting = status.phase == PlaybackPhase.WAITING,
                        mockFailed = status.mockFailed
                    )
                }
            }
        }

        viewModelScope.launch {
            // Load initial lastClickedLocation
            preferencesRepository.getLastClickedLocationFlow().collectLatest { location ->
                resolvedAt = null
                addresses.clear()
                val geoPoint = location?.let { GeoPoint(it.latitude, it.longitude) }
                _uiState.update {
                    it.copy(
                        lastClickedLocation = geoPoint,
                        selectedLocationAddress = null,
                        selectedLocationPoiTitle = null,
                        isSelectedLocationAddressLoading = false,
                        selectedLocationAddressMessageRes = null
                    )
                }
                if (geoPoint != null && mapActive) {
                    resolveSelectedLocationAddress(geoPoint)
                }
            }
        }
    }

    fun togglePlaying() {
        if (!pendingToggle.compareAndSet(false, true)) return
        val accepted = writer.enqueue {
            try {
                val saved = app.playback.toggle()
                val start = saved.requested
                if (!start || !saved.mock) {
                    _playbackNotice.tryEmit(
                        when {
                            start -> R.string.simulation_request_submitted
                            saved.stopPending && !saved.mock -> R.string.stop_pending_sync
                            saved.mock -> R.string.mock_stop_requested
                            else -> R.string.stop_settings_synced
                        }
                    )
                }
            } finally {
                pendingToggle.set(false)
            }
        }
        if (!accepted) pendingToggle.set(false)
    }

    fun updateUserLocation(location: GeoPoint) {
        _uiState.update { it.copy(userLocation = location) }
    }

    private var lastProvider: MapProvider? = null
    private var resolvedAt: Long? = null

    fun onMapEntered(provider: MapProvider) {
        if (lastProvider != provider) {
            resolvedAt = null
            clearPlaceSearch()
            lastProvider = provider
        }
        mapActive = true
        val state = _uiState.value
        if (state.selectedLocationAddress == null || !addressFresh(resolvedAt, android.os.SystemClock.elapsedRealtime())) {
            state.lastClickedLocation?.let(::resolveSelectedLocationAddress)
        }
    }

    fun onMapExited() {
        mapActive = false
        searches.clear()
        placeSearchTimeoutJob?.cancel()
        placeSearchTimeoutJob = null
        addresses.clear()
        reverseGeocodeJob?.cancel()
        reverseGeocodeJob = null
        while (placeSearchRequests.tryReceive().isSuccess) Unit
        while (reverseGeocodeRequests.tryReceive().isSuccess) Unit
        _uiState.update {
            it.copy(
                isPlaceSearchLoading = false,
                isSelectedLocationAddressLoading = false
            )
        }
    }

    fun updateClickedLocation(geoPoint: GeoPoint?) {
        // The preference flow publishes the selected point only after the save succeeds.
        if (geoPoint == null) writer.enqueue { app.playback.clearPoint() }
        else writer.enqueuePoint { app.playback.selectPoint(geoPoint.latitude, geoPoint.longitude) }
    }

    fun addFavoriteLocation(favoriteLocation: FavoriteLocation) {
        val draft = _uiState.value.addToFavoritesState
        if (_uiState.value.savingFavorite) return
        _uiState.update { it.copy(savingFavorite = true, favoriteSaveFailed = false) }
        val accepted = writer.enqueue {
            try {
                preferencesRepository.favorites.addFavorite(favoriteLocation)
                _uiState.update {
                    if (it.addToFavoritesState !== draft) it.copy(savingFavorite = false)
                    else it.copy(savingFavorite = false, addToFavoritesDialogState = DialogState.Hidden,
                        addToFavoritesState = FavoritesInputState())
                }
            } catch (failure: Exception) {
                _uiState.update { it.copy(savingFavorite = false, favoriteSaveFailed = it.addToFavoritesState === draft) }
                throw failure
            }
        }
        if (!accepted) _uiState.update { it.copy(savingFavorite = false, favoriteSaveFailed = true) }
    }

    // Update specific fields in the FavoritesInputState
    fun updateAddToFavoritesField(fieldName: String, newValue: String) {
        val currentState = _uiState.value.addToFavoritesState
        val errorMessageRes = when (fieldName) {
            "name" -> if (newValue.isBlank()) R.string.validation_name_required else null
            "latitude" -> validateInput(newValue, -90.0..90.0, R.string.validation_latitude_range)
            "longitude" -> validateInput(newValue, -180.0..180.0, R.string.validation_longitude_range)
            else -> null
        }

        val updatedState = when (fieldName) {
            "name" -> currentState.copy(name = currentState.name.copy(value = newValue, errorMessageRes = errorMessageRes))
            "latitude" -> currentState.copy(latitude = currentState.latitude.copy(value = newValue, errorMessageRes = errorMessageRes))
            "longitude" -> currentState.copy(longitude = currentState.longitude.copy(value = newValue, errorMessageRes = errorMessageRes))
            else -> currentState
        }

        _uiState.update { it.copy(addToFavoritesState = updatedState) }
    }

    // Go to point logic
    fun goToPoint(latitude: Double, longitude: Double) {
        viewModelScope.launch {
            _goToPointEvent.emit(GeoPoint(latitude, longitude))
        }
    }

    fun updatePlaceSearchQuery(query: String) {
        searches.clear()
        placeSearchTimeoutJob?.cancel()
        _uiState.update {
            it.copy(
                placeSearchQuery = query,
                isPlaceSearchLoading = false,
                placeSearchResults = emptyList(),
                placeSearchErrorMessageRes = null
            )
        }
    }

    fun clearPlaceSearch() {
        searches.clear()
        placeSearchTimeoutJob?.cancel()
        _uiState.update {
            it.copy(
                placeSearchQuery = "",
                placeSearchResults = emptyList(),
                placeSearchErrorMessageRes = null,
                isPlaceSearchLoading = false
            )
        }
    }

    fun searchPlace() {
        val requestedQuery = _uiState.value.placeSearchQuery.trim()
        if (requestedQuery.isBlank()) {
            _uiState.update {
                it.copy(
                    placeSearchResults = emptyList(),
                    placeSearchErrorMessageRes = R.string.map_search_empty
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isPlaceSearchLoading = true,
                placeSearchResults = emptyList(),
                placeSearchErrorMessageRes = null
            )
        }

        val request = searches.start(requestedQuery)
        if (placeSearchRequests.trySend(request).isFailure) {
            _uiState.update {
                it.copy(
                    isPlaceSearchLoading = false,
                    placeSearchResults = emptyList(),
                    placeSearchErrorMessageRes = R.string.map_search_error
                )
            }
        } else {
            placeSearchTimeoutJob?.cancel()
            placeSearchTimeoutJob = viewModelScope.launch {
                delay(MAP_REQUEST_TIMEOUT_MS)
                if (mapActive && searches.matches(request.id, requestedQuery)) {
                    onPlaceSearchFailed(request.id, requestedQuery)
                }
            }
        }
    }

    fun onPlaceSearchCompleted(id: Int, query: String, results: List<PlaceSearchResult>) {
        if (!mapActive || !searches.finish(id, query)) return
        if (_uiState.value.placeSearchQuery.trim() != query) return
        placeSearchTimeoutJob?.cancel()

        val places = results
            .distinctBy { "${it.latitude}:${it.longitude}" }
            .take(PLACE_SEARCH_RESULT_LIMIT)
        _uiState.update {
            it.copy(
                isPlaceSearchLoading = false,
                placeSearchResults = places,
                placeSearchErrorMessageRes = if (places.isEmpty()) {
                    R.string.map_search_no_results
                } else {
                    null
                }
            )
        }
    }

    fun onPlaceSearchFailed(id: Int, query: String) {
        if (!mapActive || !searches.finish(id, query)) return
        placeSearchTimeoutJob?.cancel()
        _uiState.update {
            it.copy(
                isPlaceSearchLoading = false,
                placeSearchResults = emptyList(),
                placeSearchErrorMessageRes = R.string.map_search_error
            )
        }
    }

    fun selectPlaceSearchResult(result: PlaceSearchResult) {
        _uiState.update {
            it.copy(
                placeSearchQuery = result.name,
                placeSearchResults = emptyList(),
                placeSearchErrorMessageRes = null,
                isPlaceSearchLoading = false
            )
        }
        goToPoint(result.latitude, result.longitude)
    }

    // Center map
    fun triggerCenterMapEvent() {
        viewModelScope.launch {
            _centerMapEvent.emit(Unit)
        }
    }

    fun setLoadingStarted() {
        _uiState.update { it.copy(loadingState = LoadingState.Loading) }
    }

    // Set loading finished
    fun setLoadingFinished() {
        _uiState.update { it.copy(loadingState = LoadingState.Loaded) }
    }

    fun showMapQuotaDialog() {
        if (mapQuotaDialogShownThisSession) return
        mapQuotaDialogShownThisSession = true
        _uiState.update { it.copy(showMapQuotaDialog = true) }
    }

    fun dismissMapQuotaDialog() {
        _uiState.update { it.copy(showMapQuotaDialog = false) }
    }

    fun showAddToFavoritesDialog() {
        _uiState.update { state ->
            // Prefer the independently returned POI title over the full address. It is the
            // concise human-readable name already displayed as the selected location title.
            val poiName = state.selectedLocationPoiTitle.orEmpty()
            state.copy(
                addToFavoritesDialogState = DialogState.Visible,
                favoriteSaveFailed = false,
                addToFavoritesState = state.addToFavoritesState.copy(
                    name = InputFieldState(value = poiName)
                )
            )
        }
    }

    fun hideAddToFavoritesDialog() {
        _uiState.update { it.copy(addToFavoritesDialogState = DialogState.Hidden) }
        clearAddToFavoritesInputs()
    }

    // Helper for input validation
    private fun validateInput(
        input: String, range: ClosedRange<Double>, @StringRes errorMessageRes: Int
    ): Int? {
        val value = input.toDoubleOrNull()
        return if (value == null || value !in range) errorMessageRes else null
    }

    // Prefill AddToFavorites latitude/longitude with marker values (if available)
    fun prefillCoordinatesFromMarker(latitude: Double?, longitude: Double?) {
        if (latitude != null && longitude != null) {
            val latField = InputFieldState(value = latitude.toString())
            val lngField = InputFieldState(value = longitude.toString())

            _uiState.update { currentState ->
                val favState = currentState.addToFavoritesState
                currentState.copy(
                    addToFavoritesState = favState.copy(
                        latitude = latField,
                        longitude = lngField
                    )
                )
            }
        }
    }

    // Validate and add favorite location
    fun validateAndAddFavorite(onSuccess: (name: String, latitude: Double, longitude: Double) -> Unit) {
        val currentState = _uiState.value.addToFavoritesState

        val latitudeError = validateInput(currentState.latitude.value, -90.0..90.0, R.string.validation_latitude_range)
        val longitudeError = validateInput(currentState.longitude.value, -180.0..180.0, R.string.validation_longitude_range)
        val nameError = if (currentState.name.value.isBlank()) R.string.validation_name_required else null

        val updatedState = currentState.copy(
            name = currentState.name.copy(errorMessageRes = nameError),
            latitude = currentState.latitude.copy(errorMessageRes = latitudeError),
            longitude = currentState.longitude.copy(errorMessageRes = longitudeError)
        )

        _uiState.update { it.copy(addToFavoritesState = updatedState) }

        if (nameError == null && latitudeError == null && longitudeError == null) {
            onSuccess(currentState.name.value, currentState.latitude.value.toDouble(), currentState.longitude.value.toDouble())
        }
    }

    // Clear AddToFavorites inputs
    fun clearAddToFavoritesInputs() {
        _uiState.update { it.copy(addToFavoritesState = FavoritesInputState()) }
    }

    // Update map zoom level
    fun updateMapZoom(zoom: Double) {
        _uiState.update { it.copy(mapZoom = zoom) }
    }

    private fun resolveSelectedLocationAddress(geoPoint: GeoPoint) {
        resolvedAt = null
        val request = addresses.start(geoPoint)
        reverseGeocodeJob?.cancel()
        _uiState.update {
            it.copy(
                isSelectedLocationAddressLoading = true,
                selectedLocationAddress = null,
                selectedLocationPoiTitle = null,
                selectedLocationAddressMessageRes = null
            )
        }

        reverseGeocodeJob = viewModelScope.launch {
            // A quick series of map taps should resolve only the final coordinate, avoiding
            // redundant network requests and stale callbacks.
            delay(REVERSE_GEOCODE_DEBOUNCE_MS)
            if (!mapActive || !addresses.matches(request.id, geoPoint)) return@launch

            if (reverseGeocodeRequests.trySend(request).isFailure) {
                _uiState.update {
                    it.copy(
                        isSelectedLocationAddressLoading = false,
                        selectedLocationAddressMessageRes = R.string.map_status_address_unavailable
                    )
                }
            } else {
                delay(MAP_REQUEST_TIMEOUT_MS)
                if (mapActive && addresses.matches(request.id, geoPoint) &&
                    _uiState.value.isSelectedLocationAddressLoading) {
                    onReverseGeocodeFailed(request.id, geoPoint)
                }
            }
        }
    }

    fun onReverseGeocodeCompleted(
        id: Int,
        location: GeoPoint,
        address: String?,
        poiTitle: String?
    ) {
        if (!mapActive || !addresses.finish(id, location)) return
        if (_uiState.value.lastClickedLocation != location) return
        reverseGeocodeJob?.cancel()

        resolvedAt = android.os.SystemClock.elapsedRealtime()
        val displayAddress = address?.trim()?.takeIf(String::isNotEmpty)
        _uiState.update {
            it.copy(
                isSelectedLocationAddressLoading = false,
                selectedLocationAddress = displayAddress,
                selectedLocationPoiTitle = poiTitle?.trim()?.takeIf(String::isNotEmpty),
                selectedLocationAddressMessageRes = if (displayAddress == null) {
                    R.string.map_status_address_unavailable
                } else {
                    null
                }
            )
        }
    }

    fun onReverseGeocodeFailed(id: Int, location: GeoPoint) {
        if (!mapActive || !addresses.finish(id, location)) return
        if (_uiState.value.lastClickedLocation != location) return
        reverseGeocodeJob?.cancel()
        _uiState.update {
            it.copy(
                isSelectedLocationAddressLoading = false,
                selectedLocationAddress = null,
                selectedLocationPoiTitle = null,
                selectedLocationAddressMessageRes = R.string.map_status_address_unavailable
            )
        }
    }

    override fun onCleared() {
        writer.close()
        onMapExited()
        placeSearchRequests.close()
        reverseGeocodeRequests.close()
        super.onCleared()
    }

    private companion object {
        const val PLACE_SEARCH_RESULT_LIMIT = 5
        const val REVERSE_GEOCODE_DEBOUNCE_MS = 400L
        const val MAP_REQUEST_TIMEOUT_MS = 15_000L
    }
}
