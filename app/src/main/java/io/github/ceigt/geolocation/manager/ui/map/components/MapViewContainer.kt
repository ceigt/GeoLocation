package io.github.ceigt.geolocation.manager.ui.map.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ceigt.geolocation.BuildConfig
import io.github.ceigt.geolocation.R
import io.github.ceigt.geolocation.data.DEFAULT_MAP_ZOOM
import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.WORLD_MAP_ZOOM
import io.github.ceigt.geolocation.manager.ui.map.CoordinateTransform
import io.github.ceigt.geolocation.manager.ui.map.GeoPoint
import io.github.ceigt.geolocation.manager.ui.map.LoadingState
import io.github.ceigt.geolocation.manager.ui.map.MapViewModel
import io.github.ceigt.geolocation.manager.ui.map.PlaceSearchResult
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque

@Composable
fun MapViewContainer(
    mapViewModel: MapViewModel,
    mapProvider: MapProvider,
    baiduMapAk: String,
    amapWebKey: String,
    amapSecurityCode: String,
    googleMapsApiKey: String,
    onMapInteraction: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMapForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner, mapViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    isMapForeground = true
                    mapViewModel.onMapEntered()
                }
                Lifecycle.Event.ON_STOP -> {
                    isMapForeground = false
                    mapViewModel.onMapExited()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (isMapForeground) mapViewModel.onMapEntered()

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewModel.onMapExited()
        }
    }

    if (isMapForeground) {
        ActiveWebMapContainer(
            mapViewModel,
            WebMapConfig(mapProvider, baiduMapAk, amapWebKey, amapSecurityCode, googleMapsApiKey),
            onMapInteraction
        )
    } else {
        // Removing the WebView stops JavaScript and releases its renderer while the app is hidden.
        Box(modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun ActiveWebMapContainer(
    mapViewModel: MapViewModel,
    requestedConfig: WebMapConfig,
    onMapInteraction: () -> Unit
) {
    val config = requestedConfig.normalized()
    var generation by remember(config) { mutableStateOf(0) }
    var recoveryAttempted by remember(config) { mutableStateOf(false) }
    var recoveryFailed by remember(config) { mutableStateOf(false) }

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
            WebMapInstance(mapViewModel, config, onMapInteraction) {
                mapViewModel.setLoadingFinished()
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
    onRendererGone: () -> Unit
) {
    val context = LocalContext.current
    val uiState by mapViewModel.uiState.collectAsStateWithLifecycle()
    val currentIsPlaying by rememberUpdatedState(uiState.isPlaying)
    val currentOnMapInteraction by rememberUpdatedState(onMapInteraction)
    val callbacks = remember { WebMapCallbacks() }
    val controller = remember(context, config) {
        createWebMapController(context, callbacks, config)
    }
    val loadErrorMessage = stringResource(R.string.map_load_error)
    var errorShown by remember(config) { mutableStateOf(false) }
    var loadCompleted by remember(config) { mutableStateOf(false) }

    LaunchedEffect(config) {
        mapViewModel.setLoadingStarted()
        delay(MAP_LOAD_TIMEOUT_MS)
        if (!loadCompleted) callbacks.onError()
    }

    callbacks.onReady = {
        loadCompleted = true
        controller.markReady()
        mapViewModel.setLoadingFinished()
    }
    callbacks.onError = {
        loadCompleted = true
        mapViewModel.setLoadingFinished()
        if (!errorShown) {
            errorShown = true
            Toast.makeText(context, loadErrorMessage, Toast.LENGTH_LONG).show()
        }
    }
    callbacks.onQuotaExceeded = mapViewModel::showMapQuotaDialog
    callbacks.onRendererGone = onRendererGone
    callbacks.onInteraction = { currentOnMapInteraction() }
    callbacks.onMapClicked = { latitude, longitude ->
        currentOnMapInteraction()
        if (!currentIsPlaying) {
            val wgs84 = config.provider.toWgs84(GeoPoint(latitude, longitude))
            mapViewModel.updateClickedLocation(wgs84)
        }
    }
    callbacks.onZoomChanged = mapViewModel::updateMapZoom
    callbacks.onSearchResults = { query, payload, success ->
        if (success) {
            mapViewModel.onPlaceSearchCompleted(query, parseSearchResults(payload, config.provider))
        } else {
            mapViewModel.onPlaceSearchFailed(query)
        }
    }
    callbacks.onReverseGeocode = { latitude, longitude, payload, success ->
        val location = GeoPoint(latitude, longitude)
        if (success) {
            val result = parseReverseGeocodeResult(payload)
            mapViewModel.onReverseGeocodeCompleted(location, result.address, result.poiTitle)
        } else {
            mapViewModel.onReverseGeocodeFailed(location)
        }
    }

    ManageWebViewLifecycle(controller)
    HandleMapCommands(context, controller, mapViewModel, config.provider)

    LaunchedEffect(controller, uiState.lastClickedLocation) {
        val selected = uiState.lastClickedLocation
        if (selected == null) {
            controller.clearSelectedLocation()
        } else {
            controller.setSelectedLocation(config.provider.fromWgs84(selected))
            controller.center(
                config.provider.fromWgs84(selected),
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
        if (uiState.loadingState == LoadingState.Loading) {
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
        mapViewModel.placeSearchEvent.collect(controller::search)
    }

    LaunchedEffect(controller) {
        mapViewModel.reverseGeocodeEvent.collect { point ->
            controller.reverseGeocode(point, provider.fromWgs84(point))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createWebMapController(
    context: Context,
    callbacks: WebMapCallbacks,
    config: WebMapConfig
): WebMapController {
    val webView = WebView(context).apply {
        setBackgroundColor(Color.rgb(244, 250, 248))
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_DEFAULT
            builtInZoomControls = false
            displayZoomControls = false
            safeBrowsingEnabled = true
            userAgentString = "$userAgentString GeoLocation/${BuildConfig.VERSION_NAME}"
        }
        addJavascriptInterface(WebMapBridge(callbacks), JS_BRIDGE_NAME)
        webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage?): Boolean {
                // Never log the raw console text: SDK errors may include the API key or URL.
                val text = message?.message().orEmpty()
                val code = Regex("Google Maps JavaScript API (?:error|warning): ([A-Za-z]{1,64})")
                    .find(text)?.groupValues?.get(1)
                if (code != null) {
                    android.util.Log.w("GeoLocationMap", "Google Maps: $code")
                }
                return true
            }
        }
    }

    val controller = WebMapController(webView, callbacks)
    webView.webViewClient = MapWebViewClient(controller, callbacks)

    val html = context.assets.open(config.provider.assetPath).bufferedReader().use { it.readText() }
        .replace(BAIDU_AK_PLACEHOLDER, Uri.encode(config.baiduMapAk))
        .replace(AMAP_KEY_PLACEHOLDER, Uri.encode(config.amapWebKey))
        .replace(AMAP_SECURITY_PLACEHOLDER, JSONObject.quote(config.amapSecurityCode))
        .replace(GOOGLE_KEY_PLACEHOLDER, Uri.encode(config.googleMapsApiKey))
    webView.loadDataWithBaseURL(APP_ORIGIN, html, "text/html", "UTF-8", null)
    return controller
}

internal class MapWebViewClient(
    private val controller: WebMapController,
    private val callbacks: WebMapCallbacks
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean =
        request?.isForMainFrame == true && request.url?.toString() != "about:blank"

    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
        if (callbacks.active && request?.isForMainFrame == true) callbacks.onError()
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        if (callbacks.active) {
            val recover = callbacks.onRendererGone
            // A dead renderer's WebView must be removed and destroyed synchronously. It cannot
            // be reloaded, even when Android killed it for memory rather than a crash.
            controller.destroy(rendererGone = true)
            recover()
        }
        return true
    }
}

@Composable
private fun ManageWebViewLifecycle(controller: WebMapController) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(controller, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.resume()
                Lifecycle.Event.ON_PAUSE -> controller.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            controller.resume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.destroy()
        }
    }
}

internal class WebMapController(val webView: WebView, private val callbacks: WebMapCallbacks) {
    private var ready = false
    private var destroyed = false
    private val pendingScripts = ArrayDeque<String>()

    fun markReady() {
        if (destroyed) return
        webView.post {
            if (destroyed || ready) return@post
            ready = true
            while (pendingScripts.isNotEmpty()) {
                webView.evaluateJavascript(pendingScripts.removeFirst(), null)
            }
        }
    }

    fun center(point: GeoPoint, zoom: Double) {
        execute("TraceMap.center(${point.latitude},${point.longitude},$zoom)")
    }

    fun setSelectedLocation(point: GeoPoint) {
        execute("TraceMap.setSelectedLocation(${point.latitude},${point.longitude})")
    }

    fun clearSelectedLocation() {
        execute("TraceMap.clearSelectedLocation()")
    }

    fun showUserLocation(point: GeoPoint, accuracy: Float) {
        execute("TraceMap.showUserLocation(${point.latitude},${point.longitude},$accuracy)")
    }

    fun search(query: String) {
        execute("TraceMap.search(${JSONObject.quote(query)})")
    }

    fun reverseGeocode(wgs84: GeoPoint, bd09: GeoPoint) {
        execute(
            "TraceMap.reverseGeocode(${wgs84.latitude},${wgs84.longitude}," +
                "${bd09.latitude},${bd09.longitude})"
        )
    }

    fun resume() {
        if (!destroyed) webView.onResume()
    }

    fun pause() {
        if (!destroyed) webView.onPause()
    }

    fun destroy(rendererGone: Boolean = false) {
        if (destroyed) return
        destroyed = true
        callbacks.active = false
        ready = false
        pendingScripts.clear()
        (webView.parent as? ViewGroup)?.removeView(webView)
        if (!rendererGone) {
            webView.stopLoading()
            webView.onPause()
            webView.removeJavascriptInterface(JS_BRIDGE_NAME)
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
        }
        webView.destroy()
    }

    private fun execute(script: String) {
        if (destroyed) return
        webView.post {
            if (destroyed) return@post
            val guarded = "window.TraceMap && $script;"
            if (ready) webView.evaluateJavascript(guarded, null) else pendingScripts.addLast(guarded)
        }
    }
}

internal class WebMapCallbacks {
    var active = true
    var onReady: () -> Unit = {}
    var onError: () -> Unit = {}
    var onRendererGone: () -> Unit = {}
    var onQuotaExceeded: () -> Unit = {}
    var onInteraction: () -> Unit = {}
    var onMapClicked: (Double, Double) -> Unit = { _, _ -> }
    var onZoomChanged: (Double) -> Unit = {}
    var onSearchResults: (String, String, Boolean) -> Unit = { _, _, _ -> }
    var onReverseGeocode: (Double, Double, String, Boolean) -> Unit = { _, _, _, _ -> }
}

private class WebMapBridge(private val callbacks: WebMapCallbacks) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private fun post(action: () -> Unit) = mainHandler.post {
        // JavaScript callbacks already queued by a previous page must not change the new map.
        if (callbacks.active) action()
    }

    @JavascriptInterface
    fun onMapReady() = post { callbacks.onReady() }

    @JavascriptInterface
    fun onMapError() = post { callbacks.onError() }

    @JavascriptInterface
    fun onMapDiagnostic(code: String) {
        val safeCode = code.takeIf { it.matches(Regex("[A-Za-z]{1,64}")) } ?: "Unknown"
        android.util.Log.w("GeoLocationMap", "Google Maps: $safeCode")
    }

    @JavascriptInterface
    fun onMapServiceQuotaExceeded() = post { callbacks.onQuotaExceeded() }

    @JavascriptInterface
    fun onMapInteraction() = post { callbacks.onInteraction() }

    @JavascriptInterface
    fun onMapClicked(latitude: Double, longitude: Double) = post {
        if (latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0) {
            callbacks.onMapClicked(latitude, longitude)
        }
    }

    @JavascriptInterface
    fun onZoomChanged(zoom: Double) = post {
        if (zoom.isFinite() && zoom in 0.0..30.0) callbacks.onZoomChanged(zoom)
    }

    @JavascriptInterface
    fun onSearchResults(query: String, payload: String, success: Boolean) {
        if (query.length > 1_000 || payload.length > MAX_BRIDGE_PAYLOAD_CHARS) {
            post { callbacks.onSearchResults(query.take(1_000), "[]", false) }
            return
        }
        post { callbacks.onSearchResults(query, payload, success) }
    }

    @JavascriptInterface
    fun onReverseGeocodeResult(
        latitude: Double,
        longitude: Double,
        payload: String,
        success: Boolean
    ) {
        val valid = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            payload.length <= MAX_BRIDGE_PAYLOAD_CHARS
        post {
            callbacks.onReverseGeocode(latitude, longitude, if (valid) payload else "{}", success && valid)
        }
    }
}

private fun parseSearchResults(
    payload: String,
    provider: MapProvider
): List<PlaceSearchResult> = runCatching {
    val json = JSONArray(payload)
    buildList {
        repeat(json.length()) { index ->
            val item = json.optJSONObject(index) ?: return@repeat
            val displayPoint = GeoPoint(
                latitude = item.optDouble("latitude", Double.NaN),
                longitude = item.optDouble("longitude", Double.NaN)
            )
            if (!displayPoint.latitude.isFinite() || !displayPoint.longitude.isFinite()) return@repeat
            val wgs84 = provider.toWgs84(displayPoint)
            add(
                PlaceSearchResult(
                    name = item.optString("name").ifBlank { "${wgs84.latitude}, ${wgs84.longitude}" },
                    address = item.optString("address").ifBlank {
                        "${wgs84.latitude}, ${wgs84.longitude}"
                    },
                    latitude = wgs84.latitude,
                    longitude = wgs84.longitude
                )
            )
        }
    }
}.getOrDefault(emptyList())

private fun parseReverseGeocodeResult(payload: String): ReverseGeocodeDisplay = runCatching {
    val json = JSONObject(payload)
    ReverseGeocodeDisplay(
        address = json.optString("address").trim().takeIf(String::isNotEmpty),
        poiTitle = json.optString("poiTitle").trim().takeIf(String::isNotEmpty)
    )
}.getOrDefault(ReverseGeocodeDisplay(null, null))

internal fun isUsableDeviceFix(mock: Boolean, timestamp: Long, now: Long): Boolean =
    !mock && timestamp > 0L && now >= timestamp && now - timestamp <= 120_000_000_000L

private fun getLastKnownDeviceLocation(context: Context): DeviceLocation? {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!granted) return null

    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    val providers = runCatching { locationManager.getProviders(true) }.getOrDefault(emptyList())
    val bestLocation = providers
        .mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }
        .filter { fix ->
            @Suppress("DEPRECATION")
            val mock = if (android.os.Build.VERSION.SDK_INT >= 31) fix.isMock else fix.isFromMockProvider
            isUsableDeviceFix(mock, fix.elapsedRealtimeNanos, android.os.SystemClock.elapsedRealtimeNanos()) &&
                fix.latitude in -90.0..90.0 && fix.longitude in -180.0..180.0
        }
        .maxByOrNull { it.elapsedRealtimeNanos }
        ?: return null

    return DeviceLocation(
        point = GeoPoint(bestLocation.latitude, bestLocation.longitude),
        accuracy = bestLocation.accuracy.takeIf { it > 0f } ?: 5f
    )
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

private data class DeviceLocation(
    val point: GeoPoint,
    val accuracy: Float
)

private data class ReverseGeocodeDisplay(
    val address: String?,
    val poiTitle: String?
)

private data class WebMapConfig(
    val provider: MapProvider,
    val baiduMapAk: String,
    val amapWebKey: String,
    val amapSecurityCode: String,
    val googleMapsApiKey: String
) {
    fun normalized(): WebMapConfig = copy(
        baiduMapAk = baiduMapAk.trim(),
        amapWebKey = amapWebKey.trim(),
        amapSecurityCode = amapSecurityCode.trim(),
        googleMapsApiKey = googleMapsApiKey.trim()
    )
}

private val MapProvider.assetPath: String
    get() = when (this) {
        MapProvider.BAIDU -> "map/baidu_map.html"
        MapProvider.AMAP -> "map/amap_map.html"
        MapProvider.GOOGLE -> "map/google_map.html"
    }

private fun MapProvider.fromWgs84(point: GeoPoint): GeoPoint = when (this) {
    MapProvider.BAIDU -> CoordinateTransform.wgs84ToBd09(point)
    MapProvider.AMAP -> CoordinateTransform.wgs84ToGcj02(point.latitude, point.longitude)
    MapProvider.GOOGLE -> point
}

private fun MapProvider.toWgs84(point: GeoPoint): GeoPoint = when (this) {
    MapProvider.BAIDU -> CoordinateTransform.bd09ToWgs84(point)
    MapProvider.AMAP -> CoordinateTransform.gcj02ToWgs84(point)
    MapProvider.GOOGLE -> point
}

private const val APP_ORIGIN = "https://appassets.androidplatform.net/"
private const val BAIDU_AK_PLACEHOLDER = "__BAIDU_WEB_AK__"
private const val AMAP_KEY_PLACEHOLDER = "__AMAP_WEB_KEY__"
private const val AMAP_SECURITY_PLACEHOLDER = "__AMAP_SECURITY_CODE_JSON__"
private const val GOOGLE_KEY_PLACEHOLDER = "__GOOGLE_MAPS_API_KEY__"
private const val JS_BRIDGE_NAME = "AndroidMap"
private const val MAP_LOAD_TIMEOUT_MS = 15_000L
private const val MAX_BRIDGE_PAYLOAD_CHARS = 256_000
