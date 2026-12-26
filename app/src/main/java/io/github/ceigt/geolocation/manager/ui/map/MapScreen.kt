package io.github.ceigt.geolocation.manager.ui.map

import io.github.ceigt.geolocation.manager.ui.openExternalLink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.ceigt.geolocation.manager.ui.map.components.MapViewContainer
import io.github.ceigt.geolocation.manager.ui.favorites.FavoritesViewModel
import io.github.ceigt.geolocation.manager.ui.settings.SettingsBottomSheet
import io.github.ceigt.geolocation.manager.ui.settings.SettingsViewModel
import io.github.ceigt.geolocation.manager.ui.targetapps.TargetAppsBottomSheet

private const val PROJECT_URL = "https://github.com/ceigt/GeoLocation"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    mapViewModel: MapViewModel
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val uiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val favoritesViewModel: FavoritesViewModel = viewModel()
    val favorites by favoritesViewModel.favorites.collectAsStateWithLifecycle()
    val settingsViewModel: SettingsViewModel = viewModel()
    val mapSettings by settingsViewModel.mapSettings.collectAsStateWithLifecycle()
    val mapRefresh by settingsViewModel.mapRefresh.collectAsStateWithLifecycle()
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
    LaunchedEffect(mapViewModel, snackbarHostState) {
        mapViewModel.playbackNotice.collect { message ->
            snackbarHostState.showSnackbar(context.getString(message))
        }
    }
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
                mapSettings?.let { config ->
                    if (config.provider in config.unreadable) {
                        Text(stringResource(R.string.map_credential_error),
                            modifier = Modifier.align(Alignment.Center).padding(32.dp))
                    } else MapViewContainer(
                        mapViewModel = mapViewModel,
                        mapProvider = config.provider,
                        baiduMapAk = config.baidu,
                        amapWebKey = config.amap.webKey,
                        amapSecurityCode = config.amap.securityCode,
                        googleMapsApiKey = config.google,
                        refreshVersion = mapRefresh,
                        onMapInteraction = {
                            dismissSearch()
                            showOptionsMenu = false
                            showFavoritesPanel = false
                        }
                    )
                }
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
                    searchEnabled = uiState.searchEnabled,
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
                    uiState.moduleUnavailable &&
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
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = 72.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Reserve room for the actions. On short screens only the text scrolls.
                    Column(
                        modifier = Modifier.weight(1f, fill = false)
                            .verticalScroll(rememberScrollState(), reverseScrolling = true),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.placeSearchResults.isEmpty() && uiState.placeSearchErrorMessageRes == null) {
                            MapLocationInfo(
                                lastClickedLocation = uiState.lastClickedLocation,
                                selectedLocationAddress = uiState.selectedLocationAddress,
                                selectedLocationPoiTitle = uiState.selectedLocationPoiTitle,
                                isAddressLoading = uiState.isSelectedLocationAddressLoading,
                                addressMessageRes = uiState.selectedLocationAddressMessageRes,
                                isPlaying = isPlaying,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                        if (!hasMapModal) {
                            uiState.hookStatus?.let { status ->
                                Text(status, modifier = Modifier.padding(horizontal = 16.dp)
                                    .background(Color.White.copy(alpha = 0.95f), RoundedCornerShape(8.dp))
                                    .padding(6.dp), fontSize = 12.sp, color = Color(0xFF334155))
                            }
                        }
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(horizontal = 16.dp),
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
                    if (!hasMapModal) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            MapTargetAppsButton(
                                onClick = { showTargetAppsSheet = true },
                                modifier = Modifier.weight(1f)
                            )
                            MapPlayButton(
                                isPlaying = isPlaying,
                                isStarting = uiState.isStarting,
                                enabled = isFabClickable,
                                onClick = {
                                    dismissSearch()
                                    mapViewModel.togglePlaying()
                                }
                            )
                            MapMyLocationButton(
                                onClick = {
                                    dismissSearch()
                                    mapViewModel.triggerCenterMapEvent()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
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
