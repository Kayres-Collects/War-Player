package com.warplayer.app.ui.vault.browser

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Lightweight, toggleable ad & popup blocker for the Private Browser.
 * Users can toggle this off with one tap if a site blocks access when an ad blocker is active.
 */
object BrowserAdBlocker {

    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "adnxs.com",
        "adsrvr.org",
        "advertising.com",
        "amazon-adsystem.com",
        "casalemedia.com",
        "criteo.com",
        "criteo.net",
        "exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "trafficjunky.com",
        "trafficfactory.biz",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "highperformanceformat.com",
        "topcreativeformat.com",
        "taboola.com",
        "outbrain.com",
        "mgid.com",
        "revcontent.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "moatads.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "smartadserver.com",
        "yieldmo.com",
        "sharethrough.com",
        "3lift.com",
        "bidswitch.net",
        "adform.net",
        "media.net",
        "zedo.com",
        "undertone.com",
        "clickadu.com",
        "hilltopads.net",
        "admaven.com",
        "pushame.com",
        "tsyndicate.com",
        "realsrv.com",
        "magsrv.com",
        "syndication.realsrv.com",
        "a.realsrv.com",
        "go.onclasrv.com",
        "mc.yandex.ru",
        "connect.facebook.net",
        "analytics.google.com",
        "google-analytics.com"
    )

    private val blockedUrlKeywords = listOf(
        "/pagead/",
        "/adserver/",
        "/ads/banner",
        "/popunder",
        "popunder.js",
        "adblock-detect",
        "doubleclick.net",
        "googlesyndication"
    )

    fun isAdRequest(url: String): Boolean {
        val lower = url.lowercase()
        val host = runCatching { Uri.parse(lower).host }.getOrNull() ?: return false
        if (matchesBlockedHost(host)) return true
        return blockedUrlKeywords.any { lower.contains(it) }
    }

    private fun matchesBlockedHost(host: String): Boolean {
        if (host in blockedHosts) return true
        var idx = host.indexOf('.')
        while (idx != -1 && idx + 1 < host.length) {
            val parent = host.substring(idx + 1)
            if (parent in blockedHosts) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}
