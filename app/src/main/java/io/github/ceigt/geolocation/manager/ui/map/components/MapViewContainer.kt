package io.github.ceigt.geolocation.manager.ui.map.components

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.DEFAULT_MAP_ZOOM
import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.WORLD_MAP_ZOOM
import io.github.ceigt.geolocation.data.geo.GeoPoint
import io.github.ceigt.geolocation.manager.ui.map.MapViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

@Composable
fun MapViewContainer(
    mapViewModel: MapViewModel,
    mapProvider: MapProvider,
    baiduMapAk: String,
    amapWebKey: String,
    amapSecurityCode: String,
    googleMapsApiKey: String,
    refreshVersion: Long = 0L,
    onMapInteraction: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMapForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    // Keep a ready map across short interruptions only. A stopped activity may
    // suspend Compose frames, so the deadline must not depend on recomposition.
    var retained by remember(lifecycleOwner) { mutableStateOf(isMapForeground) }
    var generation by remember(lifecycleOwner) { mutableStateOf(0) }
    val session = remember(lifecycleOwner) { MapSession() }
    DisposableEffect(lifecycleOwner, mapViewModel) {
        val handler = Handler(Looper.getMainLooper())
        val expire = Runnable {
            if (!isMapForeground) {
                retained = false
                generation++
                session.release()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    handler.removeCallbacks(expire)
                    retained = true
                    isMapForeground = true
                }
                Lifecycle.Event.ON_STOP -> {
                    isMapForeground = false
                    session.controller?.stopInteractions()
                    handler.postDelayed(expire, MAP_RETENTION_MS)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            handler.removeCallbacks(expire)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (retained) {
        key(session, generation, refreshVersion) {
            ActiveWebMapContainer(
                mapViewModel,
                WebMapConfig(mapProvider, baiduMapAk, amapWebKey, amapSecurityCode, googleMapsApiKey),
                onMapInteraction, session, isMapForeground
            )
        }
    } else {
        // Removing the WebView stops JavaScript and releases its renderer while the app is hidden.
        Box(modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ActiveWebMapContainer(
    mapViewModel: MapViewModel,
    requestedConfig: WebMapConfig,
    onMapInteraction: () -> Unit,
    session: MapSession,
    foreground: Boolean
) {
    val config = requestedConfig.normalized()
    var generation by remember(config) { mutableStateOf(0) }
    var recoveryAttempted by remember(config) { mutableStateOf(false) }
    var recoveryFailed by remember(config) { mutableStateOf(false) }

    // A crash during retention should not launch a replacement renderer in the background.
    if (!foreground && session.controller?.disposed != false) return
    if (recoveryFailed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.map_renderer_stopped), textAlign = TextAlign.Center)
                TextButton(onClick = {
                    recoveryAttempted = false
                    recoveryFailed = false
                    generation++
                }) { Text(stringResource(R.string.map_retry)) }
            }
        }
    } else {
        // AndroidView's factory runs only on insertion. A new key replaces the actual View,
        // not just the controller, when credentials/provider change or a renderer dies.
        key(config, generation) {
            WebMapInstance(mapViewModel, config, onMapInteraction, session, foreground, onRetry = { generation++ }) {
                if (recoveryAttempted) {
                    recoveryFailed = true
                } else {
                    recoveryAttempted = true
                    generation++
                }
            }
        }
    }
}

@Composable
private fun WebMapInstance(
    mapViewModel: MapViewModel,
    config: WebMapConfig,
    onMapInteraction: () -> Unit,
    session: MapSession,
    foreground: Boolean,
    onRetry: () -> Unit,
    onRendererGone: () -> Unit
) {
    val context = LocalContext.current
    val uiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val currentIsPlaying by rememberUpdatedState(uiState.isPlaying || uiState.isStarting)
    val currentOnMapInteraction by rememberUpdatedState(onMapInteraction)
    val callbacks = remember(context, config) { WebMapCallbacks() }
    val controller = remember(context, config) {
        createWebMapController(context, callbacks, config)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var loadFailed by remember(controller) { mutableStateOf(false) }
    var loadCompleted by remember(controller) { mutableStateOf(false) }

    // The activity can remain visible without a working SDK. Only a ready renderer
    // may consume search commands, including after short background interruptions.
    DisposableEffect(controller, lifecycleOwner, mapViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (loadCompleted && !loadFailed) mapViewModel.onMapEntered(config.provider)
                Lifecycle.Event.ON_STOP -> mapViewModel.onMapExited()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewModel.onMapExited()
        }
    }

    LaunchedEffect(controller, foreground) {
        if (!foreground || loadCompleted) return@LaunchedEffect
        delay(MAP_LOAD_TIMEOUT_MS)
        if (!loadCompleted) callbacks.onError()
    }

    SideEffect {
        callbacks.onReady = {
            loadFailed = false
            loadCompleted = true
            controller.markReady()
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                mapViewModel.onMapEntered(config.provider)
            }
        }
        callbacks.onError = {
            loadCompleted = true
            loadFailed = true
            mapViewModel.onMapExited()
        }
        callbacks.onQuotaExceeded = mapViewModel::showMapQuotaDialog
        callbacks.onRendererGone = onRendererGone
        callbacks.onInteraction = { currentOnMapInteraction() }
        callbacks.onMapClicked = { latitude, longitude ->
            currentOnMapInteraction()
            if (!currentIsPlaying) {
                val wgs84 = config.provider.toWgs84(GeoPoint(latitude, longitude))
                if (wgs84.inBounds()) mapViewModel.updateClickedLocation(wgs84)
            }
        }
        callbacks.onZoomChanged = mapViewModel::updateMapZoom
        callbacks.onSearchResults = { id, query, payload, success ->
            if (success) {
                mapViewModel.onPlaceSearchCompleted(id, query, parseSearchResults(payload, config.provider))
            } else {
                mapViewModel.onPlaceSearchFailed(id, query)
            }
        }
        callbacks.onReverseGeocode = { id, latitude, longitude, payload, success ->
            val location = GeoPoint(latitude, longitude)
            if (success) {
                val result = parseReverseGeocodeResult(payload)
                mapViewModel.onReverseGeocodeCompleted(id, location, result.address, result.poiTitle, result.city)
            } else {
                mapViewModel.onReverseGeocodeFailed(id, location)
            }
        }
    }

    ManageWebViewLifecycle(controller, session)
    if (foreground) HandleMapCommands(context, controller, mapViewModel, config.provider)

    LaunchedEffect(controller, uiState.lastClickedLocation) {
        val selected = uiState.lastClickedLocation
        if (selected == null) {
            controller.clearSelectedLocation()
        } else {
            val display = config.provider.fromWgs84(selected)
            controller.setSelectedLocation(display)
            controller.center(
                display,
                uiState.mapZoom ?: DEFAULT_MAP_ZOOM
            )
        }
    }

    LaunchedEffect(controller) {
        if (uiState.lastClickedLocation == null) {
            val location = getLastKnownDeviceLocation(context)
            if (location != null) {
                mapViewModel.updateUserLocation(location.point)
                controller.showUserLocation(
                    config.provider.fromWgs84(location.point),
                    location.accuracy
                )
                controller.center(
                    config.provider.fromWgs84(location.point),
                    DEFAULT_MAP_ZOOM
                )
            } else {
                controller.center(GeoPoint(0.0, 0.0), WORLD_MAP_ZOOM)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { controller.webView },
            modifier = Modifier.fillMaxSize().pointerInteropFilter { event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) currentOnMapInteraction()
                false
            }
        )
        if (loadFailed) {
            Surface(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(stringResource(R.string.map_load_error), textAlign = TextAlign.Center)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.map_retry)) }
                }
            }
        } else if (!loadCompleted) {
            LoadingSpinner()
        }
    }
}

@Composable
private fun HandleMapCommands(
    context: Context,
    controller: WebMapController,
    mapViewModel: MapViewModel,
    provider: MapProvider
) {
    val unavailableMessage = stringResource(R.string.toast_user_location_not_available)

    LaunchedEffect(controller) {
        mapViewModel.centerMapEvent.collect {
            val location = getLastKnownDeviceLocation(context)
            if (location != null) {
                mapViewModel.updateUserLocation(location.point)
                // Center the camera without changing the selected simulation point.
                val displayPoint = provider.fromWgs84(location.point)
                controller.showUserLocation(displayPoint, location.accuracy)
                controller.center(displayPoint, DEFAULT_MAP_ZOOM)
            } else {
                Toast.makeText(context, unavailableMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(controller) {
        mapViewModel.goToPointEvent.collect { point ->
            controller.center(provider.fromWgs84(point), DEFAULT_MAP_ZOOM)
            mapViewModel.updateClickedLocation(point)
        }
    }

    LaunchedEffect(controller) {
        mapViewModel.placeSearchEvent.collect { controller.search(it.value, it.id, mapViewModel.searchCity) }
    }

    LaunchedEffect(controller) {
        mapViewModel.reverseGeocodeEvent.collect { request ->
            controller.reverseGeocode(request.value, provider.fromWgs84(request.value), request.id)
        }
    }
}

@Composable
private fun ManageWebViewLifecycle(controller: WebMapController, session: MapSession) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(controller, lifecycleOwner, session) {
        session.controller = controller
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.resume()
                Lifecycle.Event.ON_PAUSE -> controller.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (!lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) controller.pause()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (session.controller === controller) session.controller = null
            controller.destroy()
        }
    }
}

@Composable
private fun LoadingSpinner() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.map_updating),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}

private class MapSession {
    var controller: WebMapController? = null

    fun release() {
        controller?.destroy()
        controller = null
    }
}

internal const val MAP_RETENTION_MS = 12_000L
private const val MAP_LOAD_TIMEOUT_MS = 15_000L
