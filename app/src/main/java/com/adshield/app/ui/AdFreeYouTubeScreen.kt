package com.adshield.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.adshield.app.filter.DomainFilterEngine
import com.adshield.app.filter.FilterRuleProvider

/**
 * Built-in ad-free YouTube tab (Mode B).
 *
 * The WebView lives in [YouTubeWebController], remembered above the tab
 * switcher, so switching tabs never reloads the page. Ad/tracker requests are
 * answered with an empty `204` by [com.adshield.app.youtube.YouTubeUrlFilter]
 * inside [android.webkit.WebViewClient.shouldInterceptRequest], while CSS and a
 * MutationObserver are injected after every page load.
 */
@Composable
fun AdFreeYouTubeScreen(
    controller: YouTubeWebController,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    // Rebuilt when the tab composes; immutable and safe to read from the
    // WebView's background request threads.
    val domainEngine = remember {
        runCatching { DomainFilterEngine(FilterRuleProvider(context).build()) }.getOrNull()
    }
    controller.domainEngine = domainEngine

    // Browser back is only intercepted while the WebView can go back; the
    // fullscreen handler lives above the Scaffold and takes priority.
    BackHandler(enabled = controller.canGoBack) { controller.goBack() }

    Column(modifier = modifier.fillMaxSize()) {
        BrowserToolbar(
            canGoBack = controller.canGoBack,
            loading = controller.loading,
            onBack = controller::goBack,
            onReload = controller::reload,
            onHome = controller::goHome,
            onClearData = controller::clearData,
        )

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { webViewContext -> controller.obtain(webViewContext) },
            )
        }
    }
}

@Composable
private fun BrowserToolbar(
    canGoBack: Boolean,
    loading: Boolean,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onClearData: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onReload, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Reload",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onHome, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Home,
                        contentDescription = "Home",
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "m.youtube.com",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onClearData, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Clear WebView data",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (loading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                )
            }
        }
    }
}
