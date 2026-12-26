package io.github.ceigt.geolocation.manager.ui.map.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.ceigt.geolocation.BuildConfig
import io.github.ceigt.geolocation.data.MapProvider
import io.github.ceigt.geolocation.data.geo.GeoPoint
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
internal fun createWebMapController(
    context: Context,
    callbacks: WebMapCallbacks,
    config: WebMapConfig
): WebMapController {
    val html = mapHtml(context, config)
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

internal class WebMapController(val webView: WebView, private val callbacks: WebMapCallbacks) {
    private var ready = false
    private var destroyed = false
    val disposed: Boolean get() = destroyed
    private val pendingScripts = PendingMapCommands()
    private var paused = false

    fun markReady() {
        if (destroyed) return
        webView.post {
            if (destroyed || ready) return@post
            ready = true
            flushPending()
        }
    }

    fun center(point: GeoPoint, zoom: Double) {
        execute(MapCommand.CENTER, "TraceMap.center(${point.latitude},${point.longitude},$zoom)")
    }

    fun setSelectedLocation(point: GeoPoint) {
        execute(MapCommand.SELECTION, "TraceMap.setSelectedLocation(${point.latitude},${point.longitude})")
    }

    fun clearSelectedLocation() {
        execute(MapCommand.SELECTION, "TraceMap.clearSelectedLocation()")
    }

    fun showUserLocation(point: GeoPoint, accuracy: Float) {
        execute(MapCommand.DEVICE, "TraceMap.showUserLocation(${point.latitude},${point.longitude},$accuracy)")
    }

    fun search(query: String, id: Int = 0, city: String = "") {
        execute(MapCommand.SEARCH, "TraceMap.search($id,${JSONObject.quote(query)},${JSONObject.quote(city)})")
    }

    fun reverseGeocode(wgs84: GeoPoint, display: GeoPoint, id: Int) {
        execute(MapCommand.ADDRESS,
            "TraceMap.reverseGeocode($id,${wgs84.latitude},${wgs84.longitude}," +
                "${display.latitude},${display.longitude})"
        )
    }

    private fun flushPending() {
        if (!destroyed && ready && !paused) {
            pendingScripts.drain().forEach { webView.evaluateJavascript(it, null) }
        }
    }

    fun resume() {
        if (destroyed) return
        callbacks.interactions.resume()
        paused = false
        webView.onResume()
        flushPending()
    }

    fun pause() {
        if (destroyed || paused) return
        callbacks.interactions.pause()
        paused = true
        webView.onPause()
    }

    private var requestEpoch = 0L

    fun stopInteractions() {
        pause()
        requestEpoch++
        pendingScripts.cancelRequests()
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

    private fun execute(command: MapCommand, script: String) {
        if (destroyed) return
        val epoch = requestEpoch
        webView.post {
            if (destroyed) return@post
            if (epoch != requestEpoch && (command == MapCommand.SEARCH || command == MapCommand.ADDRESS)) return@post
            val guarded = "window.TraceMap && $script;"
            if (ready && !paused) webView.evaluateJavascript(guarded, null) else pendingScripts.put(command, guarded)
        }
    }
}

/** Expand only the active provider's placeholders. Insert credentials last so
 * arbitrary input can never become a second template substitution. */
internal fun mapHtml(context: Context, config: WebMapConfig): String {
    fun asset(path: String) = context.assets.open(path).bufferedReader().use { it.readText() }
    val template = asset(config.provider.assetPath).replace("__MAP_RUNTIME__", asset("map/map_runtime.js"))
    return when (config.provider) {
        MapProvider.BAIDU -> template.replace(BAIDU_AK_PLACEHOLDER, Uri.encode(config.baiduMapAk))
        MapProvider.GOOGLE -> template.replace(GOOGLE_KEY_PLACEHOLDER, Uri.encode(config.googleMapsApiKey))
        MapProvider.AMAP -> Regex("__AMAP_(?:WEB_KEY|SECURITY_CODE_JSON)__").replace(template) {
            if (it.value == AMAP_KEY_PLACEHOLDER) Uri.encode(config.amapWebKey)
            else JSONObject.quote(config.amapSecurityCode).replace("<", "\\u003c")
        }
    }
}

private val MapProvider.assetPath: String
    get() = when (this) {
        MapProvider.BAIDU -> "map/baidu_map.html"
        MapProvider.AMAP -> "map/amap_map.html"
        MapProvider.GOOGLE -> "map/google_map.html"
    }

private const val APP_ORIGIN = "https://appassets.androidplatform.net/"
private const val BAIDU_AK_PLACEHOLDER = "__BAIDU_WEB_AK__"
private const val AMAP_KEY_PLACEHOLDER = "__AMAP_WEB_KEY__"
private const val GOOGLE_KEY_PLACEHOLDER = "__GOOGLE_MAPS_API_KEY__"

internal const val JS_BRIDGE_NAME = "AndroidMap"
