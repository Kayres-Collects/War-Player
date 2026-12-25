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

private const val LIVE_VIDEO_SNIFFER_JS = """
(function() {
  try {
    function reportVideoEl(el) {
      if (!el) return;
      var s = el.currentSrc || el.src || el.getAttribute('src') || el.getAttribute('data-src');
      if (s && s.indexOf('http') === 0) {
        var dur = (isFinite(el.duration) && el.duration > 0) ? el.duration : -1;
        var vh = el.videoHeight || 0;
        WarVideoSniffer.onVideoElementFound(s, dur, vh);
      }
      var sources = el.querySelectorAll ? el.querySelectorAll('source') : [];
      for (var j = 0; j < sources.length; j++) {
        var ss = sources[j].src || sources[j].getAttribute('src') || sources[j].getAttribute('data-src');
        if (ss && ss.indexOf('http') === 0) {
          var dur2 = (isFinite(el.duration) && el.duration > 0) ? el.duration : -1;
          var vh2 = el.videoHeight || 0;
          WarVideoSniffer.onVideoElementFound(ss, dur2, vh2);
        }
      }
    }

    function scanDoc(doc) {
      if (!doc) return;
      try {
        var vids = doc.querySelectorAll('video');
        for (var i = 0; i < vids.length; i++) {
          reportVideoEl(vids[i]);
        }
        var frames = doc.querySelectorAll('iframe');
        for (var f = 0; f < frames.length; f++) {
          try {
            if (frames[f].contentDocument) scanDoc(frames[f].contentDocument);
          } catch(e) {}
        }
      } catch(e) {}
    }

    function scanPerf() {
      try {
        if (!window.performance || !performance.getEntriesByType) return;
        var entries = performance.getEntriesByType('resource');
        for (var i = 0; i < entries.length; i++) {
          var n = entries[i].name;
          if (!n || n.indexOf('http') !== 0) continue;
          var l = n.toLowerCase();
          if (l.indexOf('.m3u8') !== -1 || l.indexOf('format=m3u8') !== -1) {
            WarVideoSniffer.onHlsUrlFound(n);
          } else if (l.indexOf('.mp4') !== -1 || l.indexOf('.webm') !== -1 || l.indexOf('.m4v') !== -1) {
            WarVideoSniffer.onVideoUrlFound(n);
          }
        }
      } catch(e) {}
    }

    window.__warScanVideos = function() {
      scanDoc(document);
      scanPerf();
    };

    if (!window.__warSnifferInstalled) {
      window.__warSnifferInstalled = true;

      var events = ['loadedmetadata', 'loadeddata', 'play', 'playing', 'canplay'];
      for (var e = 0; e < events.length; e++) {
        document.addEventListener(events[e], function(ev) {
          if (ev && ev.target && ev.target.tagName === 'VIDEO') {
            reportVideoEl(ev.target);
          }
        }, true);
      }

      if (window.fetch) {
        var origFetch = window.fetch;
        window.fetch = function() {
          var reqArg = arguments[0];
          var reqUrl = (typeof reqArg === 'string') ? reqArg : (reqArg && reqArg.url ? reqArg.url : '');
          return origFetch.apply(this, arguments).then(function(resp) {
            try {
              var finalUrl = (resp && resp.url) || reqUrl || '';
              if (finalUrl.indexOf('http') === 0) {
                var ct = ((resp.headers && resp.headers.get('content-type')) || '').toLowerCase();
                if (ct.indexOf('mpegurl') !== -1) {
                  WarVideoSniffer.onHlsUrlFound(finalUrl);
                } else if (ct.indexOf('video/') === 0) {
                  WarVideoSniffer.onVideoUrlFound(finalUrl);
                } else if (ct === '' || ct.indexOf('text/') === 0 || ct.indexOf('octet-stream') !== -1) {
                  var cl = parseInt((resp.headers && resp.headers.get('content-length')) || '0', 10);
                  if (!cl || cl < 524288) {
                    resp.clone().text().then(function(txt) {
                      if (txt && txt.trim().indexOf('#EXTM3U') === 0) {
                        WarVideoSniffer.onHlsUrlFound(finalUrl);
                      }
                    }).catch(function() {});
                  }
                }
              }
            } catch(err) {}
            return resp;
          });
        };
      }

      if (window.XMLHttpRequest) {
        var origOpen = XMLHttpRequest.prototype.open;
        var origSend = XMLHttpRequest.prototype.send;
        XMLHttpRequest.prototype.open = function(method, url) {
          this.__warUrl = url;
          return origOpen.apply(this, arguments);
        };
        XMLHttpRequest.prototype.send = function() {
          this.addEventListener('load', function() {
            try {
              var finalUrl = this.responseURL || this.__warUrl || '';
              if (typeof finalUrl !== 'string' || finalUrl.indexOf('http') !== 0) return;
              var ct = (this.getResponseHeader('content-type') || '').toLowerCase();
              if (ct.indexOf('mpegurl') !== -1) {
                WarVideoSniffer.onHlsUrlFound(finalUrl);
              } else if (ct.indexOf('video/') === 0) {
                WarVideoSniffer.onVideoUrlFound(finalUrl);
              } else if ((this.responseType === '' || this.responseType === 'text') && this.responseText) {
                if (this.responseText.trim().indexOf('#EXTM3U') === 0) {
                  WarVideoSniffer.onHlsUrlFound(finalUrl);
                }
              }
            } catch(err) {}
          });
          return origSend.apply(this, arguments);
        };
      }
    }

    window.__warScanVideos();
  } catch(e) {}
})();
"""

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

    fun triggerDomScan() {
        webView?.evaluateJavascript(LIVE_VIDEO_SNIFFER_JS, null)
    }

    fun addDetectedVideo(candidate: DetectedBrowserVideo) {
        sessionScope.launch {
            val existing = detectedVideos.firstOrNull { it.url == candidate.url }
            if (existing != null) {
                // Merge richer metadata if a later DOM/player event provided duration, resolution, or HLS status
                val merged = existing.copy(
                    isHls = existing.isHls || candidate.isHls,
                    ext = if (candidate.isHls) "ts" else existing.ext,
                    durationSec = existing.durationSec ?: candidate.durationSec,
                    resolutionLabel = existing.resolutionLabel ?: candidate.resolutionLabel,
                    fromPlayerDom = existing.fromPlayerDom || candidate.fromPlayerDom,
                    isLikelyAd = existing.isLikelyAd && candidate.isLikelyAd
                )
                if (merged != existing) {
                    detectedVideos = detectedVideos.map { if (it.url == candidate.url) merged else it }
                }
                return@launch
            }

            // Keep up to 40 videos, prioritizing non-ad & larger videos if trimming
            val updated = (listOf(candidate) + detectedVideos)
            detectedVideos = if (updated.size > 40) {
                updated.sortedWith(
                    compareBy<DetectedBrowserVideo> { it.isLikelyAd }
                        .thenByDescending { it.sizeBytes ?: -1L }
                        .thenByDescending { it.fromPlayerDom }
                ).take(40)
            } else {
                updated
            }

            // Probe exact file size + MIME type (or HLS estimated size/resolution/duration) in the background
            launch {
                val probe = BrowserVideoDownloader.probeVideoMetadata(candidate)
                if (probe.isConfirmedNonVideo) {
                    detectedVideos = detectedVideos.filterNot { it.url == candidate.url }
                    return@launch
                }
                detectedVideos = detectedVideos.map { item ->
                    if (item.url == candidate.url) {
                        val newIsHls = item.isHls || probe.upgradedToHls
                        val newSize = probe.sizeBytes ?: item.sizeBytes
                        val newDur = probe.durationSec ?: item.durationSec
                        val smallNonHlsClip = !newIsHls && newSize != null && newSize in 1L until (512L * 1024L)
                        val clearlyReal = (newSize != null && newSize >= 3L * 1024L * 1024L) || (newDur != null && newDur >= 30L)
                        val updatedLikelyAd = when {
                            BrowserAdBlocker.isAdRequest(item.url) -> true
                            clearlyReal -> false
                            smallNonHlsClip -> true
                            else -> item.isLikelyAd
                        }
                        item.copy(
                            isHls = newIsHls,
                            ext = probe.detectedExt ?: (if (newIsHls) "ts" else item.ext),
                            sizeBytes = newSize,
                            isSizeEstimated = probe.isEstimated,
                            isProbingSize = false,
                            resolutionLabel = probe.resolutionLabel ?: item.resolutionLabel,
                            durationSec = newDur,
                            isLikelyAd = updatedLikelyAd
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
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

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
                                            cookie = cookie,
                                            forceAsVideo = true
                                        )
                                        if (detected != null) session.addDetectedVideo(detected)
                                    }

                                    @JavascriptInterface
                                    fun onHlsUrlFound(foundUrl: String?) {
                                        if (foundUrl.isNullOrBlank()) return
                                        val cookie = runCatching { CookieManager.getInstance().getCookie(foundUrl) }.getOrNull()
                                        val detected = BrowserVideoDownloader.classifyVideoUrl(
                                            url = foundUrl,
                                            pageTitle = session.latestPageTitleRef.get(),
                                            referer = session.latestPageUrlRef.get(),
                                            userAgent = session.latestUserAgentRef.get(),
                                            cookie = cookie,
                                            forceAsHls = true
                                        )
                                        if (detected != null) session.addDetectedVideo(detected)
                                    }

                                    @JavascriptInterface
                                    fun onVideoElementFound(foundUrl: String?, durationSec: Double, videoHeight: Int) {
                                        if (foundUrl.isNullOrBlank()) return
                                        val cookie = runCatching { CookieManager.getInstance().getCookie(foundUrl) }.getOrNull()
                                        val durLong = if (durationSec.isFinite() && durationSec > 0.5) durationSec.toLong() else null
                                        val resLabel = if (videoHeight >= 144) "${videoHeight}p" else null
                                        val detected = BrowserVideoDownloader.classifyVideoUrl(
                                            url = foundUrl,
                                            pageTitle = session.latestPageTitleRef.get(),
                                            referer = session.latestPageUrlRef.get(),
                                            userAgent = session.latestUserAgentRef.get(),
                                            cookie = cookie,
                                            forceAsVideo = true,
                                            durationHintSec = durLong,
                                            resolutionHint = resLabel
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
                                        val prevUrl = session.latestPageUrlRef.get()
                                        session.urlInput = url
                                        session.currentUrl = url
                                        session.latestPageUrlRef.set(url)
                                        if (prevUrl != url) {
                                            session.detectedVideos = emptyList()
                                            session.blockedAdsCount = 0
                                        }
                                    }
                                    session.canGoBack = view?.canGoBack() == true
                                    session.canGoForward = view?.canGoForward() == true
                                    view?.evaluateJavascript(LIVE_VIDEO_SNIFFER_JS, null)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    session.canGoBack = view?.canGoBack() == true
                                    session.canGoForward = view?.canGoForward() == true
                                    session.currentTitle = view?.title
                                    session.latestPageTitleRef.set(view?.title)
                                    view?.evaluateJavascript(LIVE_VIDEO_SNIFFER_JS, null)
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
                                    val headers = request.requestHeaders
                                    val cookie = runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                                    val detected = BrowserVideoDownloader.classifyVideoUrl(
                                        url = reqUrl,
                                        pageTitle = session.latestPageTitleRef.get(),
                                        referer = headers?.get("Referer") ?: session.latestPageUrlRef.get(),
                                        userAgent = headers?.get("User-Agent") ?: session.latestUserAgentRef.get(),
                                        cookie = cookie,
                                        requestHeaders = headers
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

            val realVideoCount = session.detectedVideos.count { !it.isLikelyAd }
            val totalVideoCount = session.detectedVideos.size
            val hasVideos = totalVideoCount > 0
            val dlShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .clip(dlShape)
                    .background(if (hasVideos) AccentVault else SurfaceElevated)
                    .border(1.dp, if (hasVideos) AccentVault else BorderSubtle, dlShape)
                    .clickable {
                        session.triggerDomScan()
                        showDetectedSheet = true
                    }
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
                    text = when {
                        realVideoCount > 0 -> "Download ($realVideoCount)"
                        totalVideoCount > 0 -> "Videos ($totalVideoCount)"
                        else -> "Scan Videos"
                    },
                    color = if (hasVideos) Color.White else TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Detected Videos Sheet — real videos ranked first, largest first, with Rescan & Hide Ads toggle
    if (showDetectedSheet) {
        var hideLikelyAds by remember { mutableStateOf(false) }
        val adCount = remember(session.detectedVideos) { session.detectedVideos.count { it.isLikelyAd } }
        val sortedVideos = remember(session.detectedVideos, hideLikelyAds) {
            session.detectedVideos
                .let { list -> if (hideLikelyAds) list.filterNot { it.isLikelyAd } else list }
                .sortedWith(
                    compareBy<DetectedBrowserVideo> { it.isLikelyAd }
                        .thenByDescending { it.sizeBytes ?: -1L }
                        .thenByDescending { it.fromPlayerDom }
                        .thenByDescending { it.durationSec ?: -1L }
                )
        }
        ModalBottomSheet(onDismissRequest = { showDetectedSheet = false }, containerColor = SurfaceCard) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Detected Videos (${sortedVideos.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (adCount > 0) {
                            val chipShape = RoundedCornerShape(14.dp)
                            Text(
                                text = if (hideLikelyAds) "Show Ads ($adCount)" else "Hide Ads ($adCount)",
                                color = if (hideLikelyAds) AccentVault else TextSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(chipShape)
                                    .background(if (hideLikelyAds) AccentVault.copy(alpha = 0.2f) else SurfaceElevated)
                                    .border(1.dp, if (hideLikelyAds) AccentVault.copy(alpha = 0.5f) else BorderSubtle, chipShape)
                                    .clickable { hideLikelyAds = !hideLikelyAds }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        val scanShape = RoundedCornerShape(14.dp)
                        Row(
                            modifier = Modifier
                                .clip(scanShape)
                                .background(SurfaceElevated)
                                .border(1.dp, BorderSubtle, scanShape)
                                .clickable {
                                    session.triggerDomScan()
                                    onShowMessage("Rescanned page for videos")
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = AccentVault, modifier = Modifier.size(14.dp))
                            Text(
                                "Rescan",
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Main videos are ranked first by size. If a video isn't listed yet, press Play on the page then tap Rescan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                if (sortedVideos.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hideLikelyAds && adCount > 0) {
                                "Only short ad clips detected so far.\nTap Play on the main video, then tap Rescan."
                            } else {
                                "No videos detected yet.\nTap Play on the video first, then tap Rescan."
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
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
                            val isLikelyReal = !vid.isLikelyAd && ((vid.sizeBytes ?: 0L) >= 3L * 1024L * 1024L || (vid.durationSec ?: 0L) >= 30L || vid.isHls)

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
                                        .background(
                                            if (vid.isLikelyAd) Color.White.copy(alpha = 0.08f)
                                            else AccentVault.copy(alpha = 0.22f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        null,
                                        tint = if (vid.isLikelyAd) TextSecondary else AccentVault,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = vid.title,
                                        color = if (vid.isLikelyAd) TextSecondary else TextPrimary,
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
                                        if (vid.isLikelyAd) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(DangerRed.copy(alpha = 0.2f))
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "Ad / Clip",
                                                    color = DangerRed,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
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
                                Icon(
                                    Icons.Default.Download,
                                    contentDescription = "Download",
                                    tint = if (vid.isLikelyAd) TextSecondary else AccentVault
                                )
                            }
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
