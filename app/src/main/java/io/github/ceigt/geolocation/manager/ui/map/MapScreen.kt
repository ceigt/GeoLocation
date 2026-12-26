package io.github.ceigt.geolocation.manager.ui.map

import io.github.ceigt.geolocation.manager.ui.openExternalLink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.model.FavoriteLocation
import io.github.ceigt.geolocation.manager.App
import io.github.ceigt.geolocation.manager.ui.map.components.MapViewContainer
import io.github.ceigt.geolocation.manager.ui.favorites.FavoritesViewModel
import io.github.ceigt.geolocation.manager.ui.settings.LocationMode
import io.github.ceigt.geolocation.manager.ui.settings.SettingsBottomSheet
import io.github.ceigt.geolocation.manager.ui.settings.SettingsViewModel
import io.github.ceigt.geolocation.manager.ui.targetapps.TargetAppsBottomSheet
import kotlinx.coroutines.launch

private const val PROJECT_URL = "https://github.com/ceigt/GeoLocation"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    mapViewModel: MapViewModel
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val xposedService by App.serviceState.collectAsStateWithLifecycle()
    val favoritesViewModel: FavoritesViewModel = viewModel()
    val favorites by favoritesViewModel.favorites.collectAsStateWithLifecycle()
    val settingsViewModel: SettingsViewModel = viewModel()
    val locationMode by settingsViewModel.locationMode.collectAsStateWithLifecycle()
    val baiduMapAk by settingsViewModel.baiduMapAk.collectAsStateWithLifecycle()
    val mapProvider by settingsViewModel.mapProvider.collectAsStateWithLifecycle()
    val amapCredentials by settingsViewModel.amapCredentials.collectAsStateWithLifecycle()
    val googleMapsApiKey by settingsViewModel.googleMapsApiKey.collectAsStateWithLifecycle()
    val isPlaying = uiState.isPlaying
    val isFabClickable = uiState.isFabClickable
    val showAddToFavoritesDialog = uiState.addToFavoritesDialogState == DialogState.Visible
    var showOptionsMenu by remember { mutableStateOf(false) }
    var showFavoritesPanel by remember { mutableStateOf(false) }
    var favoritePendingDeletion by remember { mutableStateOf<FavoriteLocation?>(null) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showSponsorSheet by remember { mutableStateOf(false) }
    var showTargetAppsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    val hasMapModal =
        showAddToFavoritesDialog || showAboutDialog || showSponsorSheet || showTargetAppsSheet ||
            showSettingsSheet || uiState.showMapQuotaDialog || favoritePendingDeletion != null
    val fakeLocationSet = stringResource(R.string.toast_fake_location_set)
    val fakeLocationUnset = stringResource(R.string.toast_unset_fake_location)
    LaunchedEffect(mapViewModel) {
        mapViewModel.saveError.collect { failed ->
            if (failed) {
                snackbarHostState.showSnackbar(context.getString(R.string.setting_save_failed))
                mapViewModel.clearSaveError()
            }
        }
    }
    LaunchedEffect(favoritesViewModel) {
        favoritesViewModel.saveError.collect { failed ->
            if (failed) {
                snackbarHostState.showSnackbar(context.getString(R.string.setting_save_failed))
                favoritesViewModel.clearSaveError()
            }
        }
    }
    LaunchedEffect(uiState.mockFailed) {
        if (uiState.mockFailed) snackbarHostState.showSnackbar(context.getString(R.string.mock_provider_start_failed))
    }
    val dismissSearch = {
        focusManager.clearFocus(force = true)
        mapViewModel.clearPlaceSearch()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(0xFFF4FAF8),
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                MapViewContainer(
                    mapViewModel = mapViewModel,
                    mapProvider = mapProvider,
                    baiduMapAk = baiduMapAk,
                    amapWebKey = amapCredentials.webKey,
                    amapSecurityCode = amapCredentials.securityCode,
                    googleMapsApiKey = googleMapsApiKey,
                    onMapInteraction = {
                        dismissSearch()
                        showOptionsMenu = false
                        showFavoritesPanel = false
                    }
                )
                // Visual-only readability layer. It intentionally has no pointer input, so map
                // pan and zoom gestures continue through this overlay to the WebView map.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(360.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x30F7FDFD),
                                    Color(0xD8F7FDFD),
                                    Color(0xFFF7FDFD)
                                )
                            )
                        )
                )
                MapTopControls(
                    query = uiState.placeSearchQuery,
                    isLoading = uiState.isPlaceSearchLoading,
                    results = uiState.placeSearchResults,
                    errorMessageRes = uiState.placeSearchErrorMessageRes,
                    onQueryChange = mapViewModel::updatePlaceSearchQuery,
                    onSearch = mapViewModel::searchPlace,
                    onClear = mapViewModel::clearPlaceSearch,
                    onResultClick = mapViewModel::selectPlaceSearchResult,
                    showOptionsMenu = showOptionsMenu,
                    onShowOptionsMenuChange = { showOptionsMenu = it },
                    onCenterMap = mapViewModel::triggerCenterMapEvent,
                    onAddFavorite = mapViewModel::showAddToFavoritesDialog,
                    favorites = favorites,
                    showFavoritesPanel = showFavoritesPanel,
                    onShowFavoritesPanelChange = { showFavoritesPanel = it },
                    onSelectFavorite = { favorite ->
                        favoritesViewModel.selectFavorite(favorite)
                        showFavoritesPanel = false
                    },
                    onRemoveFavorite = { favorite -> favoritePendingDeletion = favorite },
                    onOpenTargetApps = { showTargetAppsSheet = true },
                    onOpenSettings = { showSettingsSheet = true },
                    onClearLocation = { mapViewModel.updateClickedLocation(null) },
                    clearLocationEnabled = uiState.lastClickedLocation != null,
                    onShowSponsor = { showSponsorSheet = true },
                    onOpenProject = { context.openExternalLink(PROJECT_URL) },
                    onShowAbout = { showAboutDialog = true },
                    onDismissSearch = dismissSearch,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = 18.dp, top = 0.dp, end = 18.dp)
                )
                if (
                    xposedService == null &&
                    locationMode != LocationMode.MOCK_PROVIDER &&
                    !showOptionsMenu &&
                    !showFavoritesPanel &&
                    uiState.placeSearchResults.isEmpty() &&
                    uiState.placeSearchErrorMessageRes == null
                ) {
                    ModuleInactiveBanner(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(start = 18.dp, top = 72.dp, end = 18.dp)
                    )
                }
                if (uiState.placeSearchResults.isEmpty() && uiState.placeSearchErrorMessageRes == null) {
                    MapLocationInfo(
                        lastClickedLocation = uiState.lastClickedLocation,
                        selectedLocationAddress = uiState.selectedLocationAddress,
                        selectedLocationPoiTitle = uiState.selectedLocationPoiTitle,
                        isAddressLoading = uiState.isSelectedLocationAddressLoading,
                        addressMessageRes = uiState.selectedLocationAddressMessageRes,
                        isPlaying = isPlaying,
                        modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = 164.dp)
                    )
                }
                if (!hasMapModal) {
                uiState.hookStatus?.let { status ->
                    Text(status, modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 154.dp)
                        .background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(8.dp))
                        .padding(6.dp), fontSize = 12.sp, color = Color(0xFF334155))
                }
                MapPlayButton(
                    isPlaying = isPlaying,
                    isStarting = uiState.isStarting,
                    enabled = isFabClickable,
                    onClick = {
                        dismissSearch()
                        val wasPlaying = uiState.isPlaying || uiState.isStarting
                        mapViewModel.togglePlaying()
                        if (locationMode != LocationMode.MOCK_PROVIDER || wasPlaying) scope.launch {
                            snackbarHostState.showSnackbar(
                                if (!wasPlaying) context.getString(R.string.simulation_request_submitted) else fakeLocationUnset
                            )
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 30.dp)
                )
                MapTargetAppsButton(
                    onClick = { showTargetAppsSheet = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 42.dp, bottom = 47.dp)
                )
                MapMyLocationButton(
                    onClick = {
                        dismissSearch()
                        mapViewModel.triggerCenterMapEvent()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 42.dp, bottom = 47.dp)
                )
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 159.dp),
                    snackbar = { data ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xEE173E4D),
                            contentColor = Color.White,
                            shadowElevation = 8.dp
                        ) {
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                            )
                        }
                    }
                )
            }
        }

        if (showAddToFavoritesDialog) {
            val lastClickedLocation = uiState.lastClickedLocation

            LaunchedEffect(lastClickedLocation) {
                mapViewModel.prefillCoordinatesFromMarker(
                    lastClickedLocation?.latitude,
                    lastClickedLocation?.longitude
                )
            }

            AddToFavoritesBottomSheet(
                mapViewModel = mapViewModel,
                onDismissRequest = { mapViewModel.hideAddToFavoritesDialog() },
                onAddFavorite = { name, address, latitude, longitude ->
                    val favorite = FavoriteLocation(name, latitude, longitude, address)
                    mapViewModel.addFavoriteLocation(favorite)
                }
            )
        }

    if (showAboutDialog) {
        GeoLocationAboutSheet(
            onDismissRequest = { showAboutDialog = false },
            onShowSponsor = {
                showAboutDialog = false
                showSponsorSheet = true
            }
        )
    }
    if (showSponsorSheet) {
        GeoLocationSponsorSheet(onDismissRequest = { showSponsorSheet = false })
    }
    if (showTargetAppsSheet) {
        TargetAppsBottomSheet(onDismissRequest = { showTargetAppsSheet = false })
    }
    if (showSettingsSheet) {
        SettingsBottomSheet(onDismissRequest = { showSettingsSheet = false })
    }
    if (uiState.showMapQuotaDialog) {
        BaiduMapQuotaDialog(
            onDismiss = mapViewModel::dismissMapQuotaDialog,
            onOpenMapService = {
                mapViewModel.dismissMapQuotaDialog()
                showSettingsSheet = true
            }
        )
    }
    favoritePendingDeletion?.let { favorite ->
        AlertDialog(
            onDismissRequest = { favoritePendingDeletion = null },
            title = { Text(stringResource(R.string.favorites_delete_title)) },
            text = { Text(stringResource(R.string.favorites_delete_message, favorite.name)) },
            confirmButton = {
                TextButton(onClick = {
                    favoritesViewModel.removeFavorite(favorite)
                    favoritePendingDeletion = null
                }) {
                    Text(stringResource(R.string.action_delete), color = Color(0xFFC13B42))
                }
            },
            dismissButton = {
                TextButton(onClick = { favoritePendingDeletion = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
