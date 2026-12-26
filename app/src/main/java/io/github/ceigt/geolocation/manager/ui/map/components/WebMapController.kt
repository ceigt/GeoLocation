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
import java.util.ArrayDeque

@SuppressLint("SetJavaScriptEnabled")
internal fun createWebMapController(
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

private val MapProvider.assetPath: String
    get() = when (this) {
        MapProvider.BAIDU -> "map/baidu_map.html"
        MapProvider.AMAP -> "map/amap_map.html"
        MapProvider.GOOGLE -> "map/google_map.html"
    }

private const val APP_ORIGIN = "https://appassets.androidplatform.net/"
private const val BAIDU_AK_PLACEHOLDER = "__BAIDU_WEB_AK__"
private const val AMAP_KEY_PLACEHOLDER = "__AMAP_WEB_KEY__"
private const val AMAP_SECURITY_PLACEHOLDER = "__AMAP_SECURITY_CODE_JSON__"
private const val GOOGLE_KEY_PLACEHOLDER = "__GOOGLE_MAPS_API_KEY__"

internal const val JS_BRIDGE_NAME = "AndroidMap"
