package io.github.ceigt.geolocation.manager.ui.map.components

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.geo.GeoPoint
import io.github.ceigt.geolocation.manager.ui.map.PlaceSearchResult
import org.json.JSONArray
import org.json.JSONObject

internal class WebMapCallbacks {
    var active = true
    val interactions = MapInteractionGate()
    var onReady: () -> Unit = {}
    var onError: () -> Unit = {}
    var onRendererGone: () -> Unit = {}
    var onQuotaExceeded: () -> Unit = {}
    var onInteraction: () -> Unit = {}
    var onMapClicked: (Double, Double) -> Unit = { _, _ -> }
    var onZoomChanged: (Double) -> Unit = {}
    var onSearchResults: (Int, String, String, Boolean) -> Unit = { _, _, _, _ -> }
    var onReverseGeocode: (Int, Double, Double, String, Boolean) -> Unit = { _, _, _, _, _ -> }
}

internal class WebMapBridge(private val callbacks: WebMapCallbacks) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private fun post(lifecycle: Boolean = false, action: () -> Unit) {
        val ticket = callbacks.interactions.ticket()
        mainHandler.post {
            if (callbacks.active && (lifecycle || callbacks.interactions.accepts(ticket))) action()
        }
    }

    @JavascriptInterface
    fun onMapReady() = post(lifecycle = true) { callbacks.onReady() }

    @JavascriptInterface
    fun onMapError() = post(lifecycle = true) { callbacks.onError() }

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
    fun onSearchResults(id: Int, query: String, payload: String, success: Boolean) {
        if (query.length > 1_000 || payload.length > MAX_BRIDGE_PAYLOAD_CHARS) {
            post { callbacks.onSearchResults(id, query.take(1_000), "[]", false) }
            return
        }
        post { callbacks.onSearchResults(id, query, payload, success) }
    }

    @JavascriptInterface
    fun onReverseGeocodeResult(
        id: Int,
        latitude: Double,
        longitude: Double,
        payload: String,
        success: Boolean
    ) {
        val valid = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            payload.length <= MAX_BRIDGE_PAYLOAD_CHARS
        post {
            callbacks.onReverseGeocode(id, latitude, longitude, if (valid) payload else "{}", success && valid)
        }
    }
}

internal fun parseSearchResults(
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
            if (!displayPoint.inBounds()) return@repeat
            val wgs84 = provider.toWgs84(displayPoint)
            if (!wgs84.inBounds()) return@repeat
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

internal fun parseReverseGeocodeResult(payload: String): ReverseGeocodeDisplay = runCatching {
    val json = JSONObject(payload)
    ReverseGeocodeDisplay(
        address = json.optString("address").trim().takeIf(String::isNotEmpty),
        poiTitle = json.optString("poiTitle").trim().takeIf(String::isNotEmpty),
        city = json.optString("city")
    )
}.getOrDefault(ReverseGeocodeDisplay(null, null))

internal data class ReverseGeocodeDisplay(
    val address: String?,
    val poiTitle: String?,
    val city: String = ""
)

private const val MAX_BRIDGE_PAYLOAD_CHARS = 256_000
