package com.adshield.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.adshield.app.filter.DomainFilterEngine
import com.adshield.app.filter.FilterRuleProvider
import com.adshield.app.youtube.YouTubeUrlFilter
import com.adshield.app.youtube.YouTubeWebScripts
import java.io.ByteArrayInputStream

/**
 * Built-in ad-free YouTube tab (Mode B).
 *
 * A hardened WebView loads `https://m.youtube.com`. Ad/tracker requests are
 * answered with an empty `204` by [YouTubeUrlFilter] inside
 * [WebViewClient.shouldInterceptRequest], while CSS and a MutationObserver are
 * injected after every page load to hide promoted surfaces and skip web ads.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AdFreeYouTubeScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val holder = remember { WebViewHolder() }

    // Rebuilt when the tab is composed; immutable and safe to read from the
    // WebView's background request threads.
    val domainEngine = remember {
        runCatching { DomainFilterEngine(FilterRuleProvider(context).build()) }.getOrNull()
    }

    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var fullscreenContainer by remember { mutableStateOf<FrameLayout?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val exitFullscreen: () -> Unit = {
        val callback = fullscreenCallback
        fullscreenContainer?.removeAllViews()
        fullscreenContainer = null
        fullscreenCallback = null
        callback?.onCustomViewHidden()
    }

    BackHandler(enabled = fullscreenContainer != null) { exitFullscreen() }

    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
            holder.webView?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            holder.webView = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        BrowserToolbar(
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            onBack = { holder.webView?.goBack() },
            onForward = { holder.webView?.goForward() },
            onReload = { holder.webView?.reload() },
            onHome = { holder.webView?.loadUrl(YOUTUBE_HOME_URL) },
            onClearData = {
                clearWebViewData(holder.webView)
                holder.webView?.loadUrl(YOUTUBE_HOME_URL)
            },
        )

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { webViewContext ->
                    WebView(webViewContext).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        configure()
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest,
                            ): WebResourceResponse? =
                                if (YouTubeUrlFilter.shouldBlock(request.url.toString(), domainEngine)) {
                                    emptyNoContentResponse()
                                } else {
                                    null
                                }

                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                val host = request.url.host?.lowercase() ?: return false
                                if (host == "youtube.com" || host.endsWith(".youtube.com") ||
                                    host == "youtu.be" || host.endsWith(".youtu.be")
                                ) {
                                    return false
                                }
                                return runCatching {
                                    view.context.startActivity(
                                        Intent(Intent.ACTION_VIEW, request.url)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                    true
                                }.getOrDefault(false)
                            }

                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                            }

                            override fun onPageFinished(view: WebView, url: String) {
                                canGoBack = view.canGoBack()
                                canGoForward = view.canGoForward()
                                view.evaluateJavascript(YouTubeWebScripts.CSS_INJECTION_JS, null)
                                view.evaluateJavascript(YouTubeWebScripts.OBSERVER_JS, null)
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onShowCustomView(
                                view: View,
                                callback: CustomViewCallback,
                            ) {
                                if (fullscreenContainer != null) {
                                    callback.onCustomViewHidden()
                                    return
                                }
                                fullscreenContainer = FrameLayout(webViewContext).apply {
                                    addView(
                                        view,
                                        FrameLayout.LayoutParams(
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                            FrameLayout.LayoutParams.MATCH_PARENT,
                                        ),
                                    )
                                }
                                fullscreenCallback = callback
                            }

                            override fun onHideCustomView() {
                                exitFullscreen()
                            }
                        }

                        holder.webView = this
                        loadUrl(YOUTUBE_HOME_URL)
                    }
                },
            )

            fullscreenContainer?.let { container ->
                Surface(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { container },
                    )
                }
            }
        }
    }
}

@Composable
private fun BrowserToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onClearData: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, enabled = canGoBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            IconButton(onClick = onForward, enabled = canGoForward) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward")
            }
            IconButton(onClick = onReload) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reload")
            }
            IconButton(onClick = onHome) {
                Icon(Icons.Filled.Home, contentDescription = "Home")
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "m.youtube.com",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onClearData) {
                Icon(Icons.Filled.Delete, contentDescription = "Clear WebView data")
            }
        }
    }
}

/** Holds the live WebView without making it a Compose state (avoids loops). */
private class WebViewHolder {
    var webView: WebView? = null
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

private fun clearWebViewData(webView: WebView?) {
    webView?.apply {
        stopLoading()
        clearHistory()
        clearCache(true)
        clearFormData()
        loadUrl("about:blank")
    }
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}

private const val YOUTUBE_HOME_URL = "https://m.youtube.com"
