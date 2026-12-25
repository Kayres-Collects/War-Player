package com.warplayer.app.ui.vault.browser

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.repository.WarPlayerRepository
import com.warplayer.app.ui.components.formatDuration
import com.warplayer.app.ui.components.formatFileSize
import com.warplayer.app.ui.theme.AccentOrange
import com.warplayer.app.ui.theme.AccentVault
import com.warplayer.app.ui.theme.BgDark
import com.warplayer.app.ui.theme.BorderMedium
import com.warplayer.app.ui.theme.BorderSubtle
import com.warplayer.app.ui.theme.DangerRed
import com.warplayer.app.ui.theme.SurfaceCard
import com.warplayer.app.ui.theme.SurfaceDark
import com.warplayer.app.ui.theme.SurfaceElevated
import com.warplayer.app.ui.theme.TextPrimary
import com.warplayer.app.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private const val DEFAULT_HOME_URL = "https://duckduckgo.com"

/**
 * Holds the live Private Browser WebView & session state while the user stays inside the Private Vault.
 * Switching between Private Browser and Private Videos/Audio/Images preserves the exact page, scroll
 * position, history, detected videos, and active downloads; leaving or locking the Private Vault
 * calls [destroyAndWipe] to erase all cookies, storage, cache, and history.
 */
class PrivateBrowserSession {
    val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var webView: WebView? = null
    var urlInput by mutableStateOf(DEFAULT_HOME_URL)
    var currentUrl by mutableStateOf(DEFAULT_HOME_URL)
    var currentTitle by mutableStateOf<String?>(null)
    var pageProgress by mutableIntStateOf(100)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)

    var adBlockEnabled by mutableStateOf(true)
    val adBlockRef = AtomicBoolean(true)
    var blockedAdsCount by mutableIntStateOf(0)

    val latestPageUrlRef = AtomicReference(DEFAULT_HOME_URL)
    val latestPageTitleRef = AtomicReference<String?>(null)
    val latestUserAgentRef = AtomicReference<String?>(null)

    var detectedVideos by mutableStateOf<List<DetectedBrowserVideo>>(emptyList())

    var activeDownloadJob: Job? = null
    var activeDownloadTitle by mutableStateOf<String?>(null)
    var activeDownloadProgress by mutableFloatStateOf(0f)
    var activeDownloadStatus by mutableStateOf("")

    fun addDetectedVideo(candidate: DetectedBrowserVideo) {
        sessionScope.launch {
            if (detectedVideos.any { it.url == candidate.url }) return@launch
            detectedVideos = (listOf(candidate) + detectedVideos).take(25)
            // Probe exact file size (or HLS estimated size/resolution/duration) in the background
            launch {
                val probe = BrowserVideoDownloader.probeVideoMetadata(candidate)
                detectedVideos = detectedVideos.map { item ->
                    if (item.url == candidate.url) {
                        item.copy(
                            sizeBytes = probe.sizeBytes,
                            isSizeEstimated = probe.isEstimated,
                            isProbingSize = false,
                            resolutionLabel = probe.resolutionLabel,
                            durationSec = probe.durationSec
                        )
                    } else {
                        item
                    }
                }
            }
        }
    }

    fun wipePrivateSession(reloadHome: Boolean) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
            webView?.apply {
                clearCache(true)
                clearHistory()
                clearFormData()
                if (reloadHome) {
                    detectedVideos = emptyList()
                    blockedAdsCount = 0
                    urlInput = DEFAULT_HOME_URL
                    currentUrl = DEFAULT_HOME_URL
                    loadUrl(DEFAULT_HOME_URL)
                }
            }
        }
    }

    fun destroyAndWipe() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        activeDownloadTitle = null
        wipePrivateSession(reloadHome = false)
        webView?.let { wv ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.destroy()
        }
        webView = null
        sessionScope.cancel()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateBrowserScreen(
    session: PrivateBrowserSession,
    repository: WarPlayerRepository,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val vaultVideoFolders by repository.observeAllVaultFolders(MediaType.VIDEO).collectAsState(initial = emptyList())

    var showDetectedSheet by remember { mutableStateOf(false) }
    var videoToDownload by remember { mutableStateOf<DetectedBrowserVideo?>(null) }

    fun normalizeAndLoad(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
        }
        session.urlInput = target
        session.currentUrl = target
        focusManager.clearFocus()
        session.webView?.loadUrl(target)
    }

    // Intercept Back button to navigate WebView history first
    BackHandler(enabled = session.canGoBack) {
        session.webView?.goBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // Sleek single-row Address Bar + 1-tap Ad Blocker toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Private",
                    tint = AccentVault,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                BasicTextField(
                    value = session.urlInput,
                    onValueChange = { session.urlInput = it },
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(AccentVault),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { normalizeAndLoad(session.urlInput) }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = if (session.pageProgress < 100) Icons.Default.Close else Icons.Default.Refresh,
                    contentDescription = if (session.pageProgress < 100) "Stop" else "Reload",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable {
                            if (session.pageProgress < 100) session.webView?.stopLoading()
                            else session.webView?.reload()
                        }
                )
            }

            // 1-Tap Toggleable Ad & Popup Blocker Pill
            val shieldShape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .clip(shieldShape)
                    .background(if (session.adBlockEnabled) AccentVault.copy(alpha = 0.22f) else SurfaceElevated)
                    .border(
                        1.dp,
                        if (session.adBlockEnabled) AccentVault.copy(alpha = 0.55f) else BorderSubtle,
                        shieldShape
                    )
                    .clickable {
                        val next = !session.adBlockEnabled
                        session.adBlockEnabled = next
                        session.adBlockRef.set(next)
                        onShowMessage(
                            if (next) "Ad & popup blocker ON"
                            else "Ad & popup blocker OFF — tap reload if blocked"
                        )
                    }
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (session.adBlockEnabled) Icons.Default.Security else Icons.Default.Block,
                    contentDescription = "Toggle Ad Blocker",
                    tint = if (session.adBlockEnabled) AccentVault else TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (session.adBlockEnabled) {
                        if (session.blockedAdsCount > 0) "Ads (${session.blockedAdsCount})" else "Ads"
                    } else {
                        "Off"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (session.adBlockEnabled) TextPrimary else TextSecondary
                )
            }
        }

        if (session.pageProgress < 100) {
            LinearProgressIndicator(
                progress = { session.pageProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = AccentVault,
                trackColor = Color.Transparent
            )
        } else {
            HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
        }

        // Full-height persistent hardware-accelerated WebView + Active Download Progress Card
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    val existing = session.webView
                    if (existing != null) {
                        (existing.parent as? ViewGroup)?.removeView(existing)
                        existing
                    } else {
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                            isVerticalScrollBarEnabled = true
                            overScrollMode = android.view.View.OVER_SCROLL_IF_CONTENT_SCROLLS

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportMultipleWindows(true)
                                javaScriptCanOpenWindowsAutomatically = false
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                // Fast in-session caching (wiped completely on Clear Session & Vault Exit)
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = userAgentString.replace("; wv)", ")").replace("Version/4.0 ", "")
                            }
                            session.latestUserAgentRef.set(settings.userAgentString)

                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)

                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onVideoUrlFound(foundUrl: String?) {
                                        if (foundUrl.isNullOrBlank()) return
                                        val cookie = runCatching { CookieManager.getInstance().getCookie(foundUrl) }.getOrNull()
                                        val detected = BrowserVideoDownloader.classifyVideoUrl(
                                            url = foundUrl,
                                            pageTitle = session.latestPageTitleRef.get(),
                                            referer = session.latestPageUrlRef.get(),
                                            userAgent = session.latestUserAgentRef.get(),
                                            cookie = cookie
                                        )
                                        if (detected != null) session.addDetectedVideo(detected)
                                    }
                                },
                                "WarVideoSniffer"
                            )

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    super.onPageStarted(view, url, favicon)
                                    if (url != null) {
                                        session.urlInput = url
                                        session.currentUrl = url
                                        session.latestPageUrlRef.set(url)
                                        session.detectedVideos = emptyList()
                                        session.blockedAdsCount = 0
                                    }
                                    session.canGoBack = view?.canGoBack() == true
                                    session.canGoForward = view?.canGoForward() == true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    session.canGoBack = view?.canGoBack() == true
                                    session.canGoForward = view?.canGoForward() == true
                                    session.currentTitle = view?.title
                                    session.latestPageTitleRef.set(view?.title)
                                    view?.evaluateJavascript(
                                        """
                                        (function() {
                                          try {
                                            var vids = document.querySelectorAll('video, video source');
                                            for (var i = 0; i < vids.length; i++) {
                                              var s = vids[i].currentSrc || vids[i].src || vids[i].getAttribute('src');
                                              if (s && s.indexOf('http') === 0) {
                                                WarVideoSniffer.onVideoUrlFound(s);
                                              }
                                            }
                                          } catch(e) {}
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val targetUrl = request?.url?.toString() ?: return false
                                    if (session.adBlockRef.get() && BrowserAdBlocker.isAdRequest(targetUrl)) {
                                        session.sessionScope.launch { session.blockedAdsCount++ }
                                        return true
                                    }
                                    return false
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString() ?: return null
                                    if (session.adBlockRef.get() && BrowserAdBlocker.isAdRequest(reqUrl)) {
                                        session.sessionScope.launch { session.blockedAdsCount++ }
                                        return BrowserAdBlocker.emptyResponse()
                                    }
                                    val cookie = runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                                    val detected = BrowserVideoDownloader.classifyVideoUrl(
                                        url = reqUrl,
                                        pageTitle = session.latestPageTitleRef.get(),
                                        referer = request.requestHeaders?.get("Referer") ?: session.latestPageUrlRef.get(),
                                        userAgent = request.requestHeaders?.get("User-Agent") ?: session.latestUserAgentRef.get(),
                                        cookie = cookie
                                    )
                                    if (detected != null) {
                                        session.addDetectedVideo(detected)
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    session.pageProgress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    session.currentTitle = title
                                    session.latestPageTitleRef.set(title)
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    if (session.adBlockRef.get()) {
                                        session.sessionScope.launch { session.blockedAdsCount++ }
                                        return false
                                    }
                                    val href = view?.hitTestResult?.extra
                                    if (!href.isNullOrBlank() && href.startsWith("http")) {
                                        view.loadUrl(href)
                                    }
                                    return false
                                }
                            }

                            session.webView = this
                            loadUrl(session.currentUrl)
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Active Download Progress Card
            androidx.compose.animation.AnimatedVisibility(
                visible = session.activeDownloadTitle != null,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceElevated,
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AccentVault.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Download, null, tint = AccentVault, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = session.activeDownloadTitle ?: "Downloading...",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = session.activeDownloadStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            TextButton(
                                onClick = {
                                    session.activeDownloadJob?.cancel()
                                    session.activeDownloadJob = null
                                    session.activeDownloadTitle = null
                                    onShowMessage("Download cancelled")
                                }
                            ) {
                                Text("Cancel", color = DangerRed)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { session.activeDownloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = AccentVault,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                    }
                }
            }
        }

        // Slim thumb-friendly bottom browser toolbar
        HorizontalDivider(thickness = 1.dp, color = BorderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceDark)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = { session.webView?.goBack() }, enabled = session.canGoBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (session.canGoBack) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                    )
                }
                IconButton(onClick = { session.webView?.goForward() }, enabled = session.canGoForward) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (session.canGoForward) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                    )
                }
                IconButton(onClick = {
                    session.wipePrivateSession(reloadHome = true)
                    onShowMessage("Cleared private browsing session")
                }) {
                    Icon(
                        Icons.Default.DeleteSweep,
                        contentDescription = "Clear Session & Home",
                        tint = TextSecondary
                    )
                }
            }

            val hasVideos = session.detectedVideos.isNotEmpty()
            val dlShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .clip(dlShape)
                    .background(if (hasVideos) AccentVault else SurfaceElevated)
                    .border(1.dp, if (hasVideos) AccentVault else BorderSubtle, dlShape)
                    .clickable(enabled = hasVideos) { showDetectedSheet = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = "Detected Videos",
                    tint = if (hasVideos) Color.White else TextSecondary,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = when (session.detectedVideos.size) {
                        0 -> "No Videos"
                        1 -> "Download (1)"
                        else -> "Download (${session.detectedVideos.size})"
                    },
                    color = if (hasVideos) Color.White else TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Detected Videos Sheet — sorted largest first with clear file sizes to distinguish real videos from ads
    if (showDetectedSheet) {
        val sortedVideos = remember(session.detectedVideos) {
            session.detectedVideos.sortedByDescending { it.sizeBytes ?: -1L }
        }
        ModalBottomSheet(onDismissRequest = { showDetectedSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    "Detected Videos on Page (${sortedVideos.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Sorted largest first so you can easily spot the real video vs. short ads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sortedVideos, key = { it.url }) { vid ->
                        val sizeText = when {
                            vid.isProbingSize -> "Checking size..."
                            vid.sizeBytes != null && vid.sizeBytes > 0L -> {
                                val prefix = if (vid.isSizeEstimated) "~" else ""
                                "$prefix${formatFileSize(vid.sizeBytes)}"
                            }
                            else -> "Size unknown"
                        }
                        val isLikelyReal = (vid.sizeBytes ?: 0L) >= 5L * 1024L * 1024L

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isLikelyReal) AccentVault.copy(alpha = 0.55f) else BorderMedium,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    showDetectedSheet = false
                                    videoToDownload = vid
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(AccentVault.copy(alpha = 0.22f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Videocam, null, tint = AccentVault, modifier = Modifier.size(22.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = vid.title,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isLikelyReal) AccentVault.copy(alpha = 0.26f)
                                                else Color.White.copy(alpha = 0.1f)
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = sizeText,
                                            color = if (isLikelyReal) Color.White else TextSecondary,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    val details = buildList {
                                        add(if (vid.isHls) "HLS" else vid.ext.uppercase())
                                        vid.resolutionLabel?.let { add(it) }
                                        vid.durationSec?.let { add(formatDuration(it * 1000L)) }
                                    }.joinToString(" • ")
                                    Text(
                                        text = details,
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.Download, contentDescription = "Download", tint = AccentVault)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Destination Picker & Filename Dialog
    videoToDownload?.let { vid ->
        var customName by remember(vid.url) { mutableStateOf(vid.title) }
        var saveToPublic by remember(vid.url) { mutableStateOf(false) }
        var selectedFolderId by remember(vid.url) { mutableStateOf<Long?>(null) }

        val dialogSizeLabel = vid.sizeBytes?.takeIf { it > 0L }?.let {
            val prefix = if (vid.isSizeEstimated) "~" else ""
            "$prefix${formatFileSize(it)}"
        }

        AlertDialog(
            onDismissRequest = { videoToDownload = null },
            title = { Text("Save Video", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dialogSizeLabel != null) {
                        Text(
                            text = buildList {
                                add("File size: $dialogSizeLabel")
                                vid.resolutionLabel?.let { add(it) }
                                vid.durationSec?.let { add(formatDuration(it * 1000L)) }
                            }.joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = AccentVault,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        label = { Text("Video name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Save destination:", style = MaterialTheme.typography.labelLarge, color = TextSecondary)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        item {
                            DestinationOptionRow(
                                label = "Private Videos (Root)",
                                icon = Icons.Default.Lock,
                                tint = AccentVault,
                                selected = !saveToPublic && selectedFolderId == null,
                                onClick = {
                                    saveToPublic = false
                                    selectedFolderId = null
                                }
                            )
                        }
                        items(vaultVideoFolders, key = { it.id }) { folder ->
                            DestinationOptionRow(
                                label = "Private / ${folder.name}",
                                icon = Icons.Default.Folder,
                                tint = AccentVault,
                                selected = !saveToPublic && selectedFolderId == folder.id,
                                onClick = {
                                    saveToPublic = false
                                    selectedFolderId = folder.id
                                }
                            )
                        }
                        item {
                            DestinationOptionRow(
                                label = "Public Videos (Movies/WarPlayer)",
                                icon = Icons.Default.Public,
                                tint = AccentOrange,
                                selected = saveToPublic,
                                onClick = {
                                    saveToPublic = true
                                    selectedFolderId = null
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = if (saveToPublic) AccentOrange else AccentVault),
                    onClick = {
                        val finalTitle = customName.trim().ifBlank { vid.title }
                        val toPublic = saveToPublic
                        val targetFolder = selectedFolderId
                        videoToDownload = null

                        session.activeDownloadJob?.cancel()
                        session.activeDownloadTitle = finalTitle
                        session.activeDownloadProgress = 0f
                        session.activeDownloadStatus = "Starting download..."

                        session.activeDownloadJob = session.sessionScope.launch {
                            val result = BrowserVideoDownloader.downloadVideo(
                                context = context,
                                repository = repository,
                                video = vid,
                                customTitle = finalTitle,
                                saveToPublic = toPublic,
                                targetVaultFolderId = targetFolder,
                                onProgress = { p, status ->
                                    session.activeDownloadProgress = p
                                    session.activeDownloadStatus = status
                                }
                            )
                            session.activeDownloadTitle = null
                            session.activeDownloadJob = null
                            result.onSuccess { msg ->
                                onShowMessage(msg)
                            }.onFailure { err ->
                                onShowMessage("Download failed: ${err.message ?: "Unable to fetch video"}")
                            }
                        }
                    }
                ) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { videoToDownload = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DestinationOptionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) tint.copy(alpha = 0.16f) else SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = tint)
        )
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            color = TextPrimary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
