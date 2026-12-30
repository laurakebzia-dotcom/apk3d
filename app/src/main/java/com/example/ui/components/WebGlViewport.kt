package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.EngineTelemetry
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import kotlin.coroutines.resume

class WebGlViewportController {
    private var webView: WebView? = null
    private var pageLoaded = false
    private var pendingSceneJson: String? = null
    private var pendingPlaying: Boolean? = null
    private var pendingLetterbox: Boolean? = null
    private var pendingResLabel: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun attach(view: WebView) {
        webView = view
    }

    fun detach(view: WebView) {
        if (webView === view) {
            webView = null
            pageLoaded = false
        }
    }

    fun markPageLoaded() {
        pageLoaded = true
        pendingSceneJson?.let { loadScene(it) }
        pendingPlaying?.let { setPlaying(it) }
        pendingLetterbox?.let { setLetterbox(it) }
        pendingResLabel?.let { setResolutionLabel(it) }
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            webView?.evaluateJavascript(script, null)
        }
    }

    fun loadScene(jsonStr: String) {
        pendingSceneJson = jsonStr
        if (!pageLoaded) return
        val escaped = JSONObject.quote(jsonStr)
        evalJs("window.Cine3D && window.Cine3D.loadScene($escaped);")
    }

    fun setPlaying(playing: Boolean) {
        pendingPlaying = playing
        if (!pageLoaded) return
        evalJs("window.Cine3D && window.Cine3D.setPlaying($playing);")
    }

    fun seekTo(seconds: Double) {
        if (!pageLoaded) return
        evalJs("window.Cine3D && window.Cine3D.seekTo($seconds);")
    }

    fun setCameraMode(mode: String) {
        if (!pageLoaded) return
        val escaped = JSONObject.quote(mode)
        evalJs("window.Cine3D && window.Cine3D.setCameraMode($escaped);")
    }

    fun setResolutionLabel(label: String) {
        pendingResLabel = label
        if (!pageLoaded) return
        val escaped = JSONObject.quote(label)
        evalJs("window.Cine3D && window.Cine3D.setResolutionLabel($escaped);")
    }

    fun setLetterbox(enabled: Boolean) {
        pendingLetterbox = enabled
        if (!pageLoaded) return
        evalJs("window.Cine3D && window.Cine3D.setLetterbox($enabled);")
    }

    fun resetOrbit() {
        if (!pageLoaded) return
        evalJs("window.Cine3D && window.Cine3D.resetOrbit();")
    }

    suspend fun captureFrame(timeSec: Double, width: Int, height: Int, quality: Double = 0.85): String? {
        val view = webView ?: return null
        if (!pageLoaded) return null
        return suspendCancellableCoroutine { cont ->
            mainHandler.post {
                if (!cont.isActive) return@post
                try {
                    val script = "window.Cine3D ? window.Cine3D.captureFrameAt($timeSec, $width, $height, $quality) : '';"
                    view.evaluateJavascript(script) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}

private class CineJsBridge(
    private val onTelemetry: (EngineTelemetry) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onTelemetry(jsonStr: String) {
        try {
            val o = JSONObject(jsonStr)
            val telemetry = EngineTelemetry(
                fps = o.optInt("fps", 60),
                timeSec = o.optDouble("timeSec", 0.0),
                durationSec = o.optDouble("durationSec", 30.0),
                frameIndex = o.optInt("frameIndex", 0),
                totalFrames = o.optInt("totalFrames", 1800),
                drawCalls = o.optInt("drawCalls", 0),
                webglVersion = o.optString("webglVersion", "WebGL2"),
                resolutionLabel = o.optString("resolutionLabel", "4K UHD")
            )
            mainHandler.post { onTelemetry(telemetry) }
        } catch (_: Exception) {
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebGlViewport(
    controller: WebGlViewportController,
    sceneJson: String,
    isPlaying: Boolean,
    letterbox: Boolean,
    resolutionLabel: String,
    onTelemetry: (EngineTelemetry) -> Unit,
    modifier: Modifier = Modifier
) {
    val bridge = remember { CineJsBridge(onTelemetry) }

    LaunchedEffect(sceneJson) {
        controller.loadScene(sceneJson)
    }
    LaunchedEffect(isPlaying) {
        controller.setPlaying(isPlaying)
    }
    LaunchedEffect(letterbox) {
        controller.setLetterbox(letterbox)
    }
    LaunchedEffect(resolutionLabel) {
        controller.setResolutionLabel(resolutionLabel)
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setLayerType(WebView.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(0xFF07090E.toInt())
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    allowFileAccess = true
                    mediaPlaybackRequiresUserGesture = false
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        controller.markPageLoaded()
                    }
                }
                addJavascriptInterface(bridge, "AndroidBridge")
                controller.attach(this)
                loadUrl("file:///android_asset/cine3d_engine.html")
            }
        },
        update = { view ->
            controller.attach(view)
        }
    )

    DisposableEffect(controller) {
        onDispose {
            // Keep clean detach handled when composable leaves composition
        }
    }
}
