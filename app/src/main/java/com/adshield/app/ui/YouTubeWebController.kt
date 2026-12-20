package com.adshield.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.adshield.app.filter.DomainFilterEngine
import com.adshield.app.youtube.YouTubeUrlFilter
import com.adshield.app.youtube.YouTubeWebScripts
import java.io.ByteArrayInputStream

/**
 * Owns the single WebView used by the built-in YouTube tab.
 *
 * The controller is remembered above the tab switcher, so navigating to
 * Dashboard and back never reloads `m.youtube.com`. It also owns the
 * fullscreen custom view handed over by [WebChromeClient], which the app
 * renders as an overlay above the whole Scaffold.
 */
@SuppressLint("SetJavaScriptEnabled")
class YouTubeWebController {

    private var view: WebView? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null

    var canGoBack by mutableStateOf(false)
        private set

    var loading by mutableStateOf(false)
        private set

    /** Fullscreen player container, or null when not in fullscreen. */
    var fullscreenView by mutableStateOf<View?>(null)
        private set

    /** Updated when the YouTube tab composes; read on WebView request threads. */
    @Volatile
    var domainEngine: DomainFilterEngine? = null

    val webView: WebView? get() = view

    /** Creates the WebView once and reuses it for the rest of the process. */
    fun obtain(context: Context): WebView {
        view?.let { return it }

        val created = WebView(context)
        created.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        created.configure()
        CookieManager.getInstance().setAcceptThirdPartyCookies(created, true)

        created.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                webView: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? =
                if (YouTubeUrlFilter.shouldBlock(request.url.toString(), domainEngine)) {
                    emptyNoContentResponse()
                } else {
                    null
                }

            override fun shouldOverrideUrlLoading(
                webView: WebView,
                request: WebResourceRequest,
            ): Boolean {
                val host = request.url.host?.lowercase() ?: return false
                if (host == "youtube.com" || host.endsWith(".youtube.com") ||
                    host == "youtu.be" || host.endsWith(".youtu.be")
                ) {
                    return false
                }
                return runCatching {
                    webView.context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    true
                }.getOrDefault(false)
            }

            override fun onPageStarted(webView: WebView, url: String, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(webView, url, favicon)
                canGoBack = webView.canGoBack()
                loading = true
            }

            override fun onPageFinished(webView: WebView, url: String) {
                canGoBack = webView.canGoBack()
                loading = false
                webView.evaluateJavascript(YouTubeWebScripts.CSS_INJECTION_JS, null)
                webView.evaluateJavascript(YouTubeWebScripts.OBSERVER_JS, null)
            }

            override fun onReceivedError(
                webView: WebView,
                request: WebResourceRequest,
                error: android.webkit.WebResourceError,
            ) {
                super.onReceivedError(webView, request, error)
                if (request.isForMainFrame) loading = false
            }
        }

        created.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(customView: View, callback: CustomViewCallback) {
                if (fullscreenView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                val container = FrameLayout(created.context).apply {
                    setBackgroundColor(Color.BLACK)
                    addView(
                        customView,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
                fullscreenCallback = callback
                fullscreenView = container
            }

            override fun onHideCustomView() {
                exitFullscreen()
            }

            override fun onProgressChanged(webView: WebView, newProgress: Int) {
                loading = newProgress < 100
            }
        }

        view = created
        created.loadUrl(HOME_URL)
        return created
    }

    fun goBack() {
        view?.goBack()
    }

    fun reload() {
        view?.reload()
    }

    fun goHome() {
        view?.loadUrl(HOME_URL)
    }

    fun clearData() {
        view?.apply {
            stopLoading()
            clearHistory()
            clearCache(true)
            clearFormData()
            loadUrl("about:blank")
        }
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        canGoBack = false
        goHome()
    }

    /** Hides the fullscreen player and hands control back to YouTube. */
    fun exitFullscreen() {
        val container = fullscreenView as? FrameLayout
        // Clear state first: the callback may synchronously call onHideCustomView.
        fullscreenView = null
        container?.removeAllViews()
        val callback = fullscreenCallback
        fullscreenCallback = null
        callback?.onCustomViewHidden()
    }

    /** Releases the WebView; only called when the hosting activity is destroyed. */
    fun destroy() {
        exitFullscreen()
        view?.apply {
            stopLoading()
            loadUrl("about:blank")
            removeAllViews()
            destroy()
        }
        view = null
    }

    private fun WebView.configure() {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = userAgentString.replace("; wv", "")
        }
    }

    private fun emptyNoContentResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "utf-8",
        204,
        "No Content",
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(ByteArray(0)),
    )

    companion object {
        const val HOME_URL = "https://m.youtube.com"
    }
}
