package com.warplayer.app.ui.vault.browser

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.repository.WarPlayerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class DetectedBrowserVideo(
    val url: String,
    val title: String,
    val isHls: Boolean,
    val ext: String,
    val referer: String?,
    val userAgent: String?,
    val cookie: String?,
    val sizeBytes: Long? = null,
    val isSizeEstimated: Boolean = false,
    val isProbingSize: Boolean = true,
    val resolutionLabel: String? = null,
    val durationSec: Long? = null,
    val isLikelyAd: Boolean = false,
    val fromPlayerDom: Boolean = false,
    val needsContentTypeVerify: Boolean = false,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class VideoProbeResult(
    val sizeBytes: Long?,
    val isEstimated: Boolean,
    val resolutionLabel: String? = null,
    val durationSec: Long? = null,
    val upgradedToHls: Boolean = false,
    val detectedExt: String? = null,
    val isConfirmedNonVideo: Boolean = false
)

object BrowserVideoDownloader {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val directVideoExts = setOf("mp4", "webm", "m4v", "mov", "mkv", "3gp")

    private val nonVideoAssetExts = setOf(
        "js", "mjs", "css", "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "bmp", "avif",
        "woff", "woff2", "ttf", "otf", "eot", "json", "xml", "txt", "vtt", "srt", "ass",
        "ts", "m4s", "cmfv", "cmfa", "mp3", "aac", "ogg", "wav", "flac", "opus", "map"
    )

    private val likelyAdOrPreviewKeywords = listOf(
        "vast", "vpaid", "preroll", "midroll", "postroll", "outstream",
        "/ads/", "/ad/", "ad_video", "advideo", "adserver", "banner",
        "promo", "teaser", "preview", "_thumb", "/thumbs/", "/thumbnails/",
        "doubleclick", "googlesyndication", "exoclick", "exosrv",
        "trafficjunky", "juicyads", "popads", "adsterra", "magsrv", "realsrv"
    )

    /**
     * Identifies progressive video URLs (.mp4, .webm, extensionless CDN streams with Sec-Fetch-Dest: video
     * or Range headers, and JS-sniffed <video> sources) and HLS playlists (.m3u8 or #EXTM3U fetches),
     * while ignoring individual segments and non-video static assets.
     */
    fun classifyVideoUrl(
        url: String,
        pageTitle: String?,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        requestHeaders: Map<String, String>? = null,
        forceAsVideo: Boolean = false,
        forceAsHls: Boolean = false,
        durationHintSec: Long? = null,
        resolutionHint: String? = null
    ): DetectedBrowserVideo? {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val lowerUrl = url.lowercase()
        val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('.', "")

        // Never treat individual segments or known static non-video assets as downloadable videos
        if (!forceAsHls && !forceAsVideo && ext in nonVideoAssetExts) {
            return null
        }
        // Ignore HLS/DASH chunk URLs even if extensionless
        if (!forceAsHls && !forceAsVideo && (
                cleanPath.endsWith(".ts") ||
                    cleanPath.endsWith(".m4s") ||
                    cleanPath.contains("/seg-") ||
                    cleanPath.contains("/chunk-") ||
                    cleanPath.contains("segment_")
                )
        ) {
            return null
        }

        val secFetchDest = requestHeaders?.entries
            ?.firstOrNull { it.key.equals("Sec-Fetch-Dest", ignoreCase = true) }
            ?.value?.lowercase()
        val acceptHeader = requestHeaders?.entries
            ?.firstOrNull { it.key.equals("Accept", ignoreCase = true) }
            ?.value?.lowercase()
        val hasRangeHeader = requestHeaders?.entries
            ?.any { it.key.equals("Range", ignoreCase = true) && it.value.startsWith("bytes=", ignoreCase = true) } == true

        val isHls = forceAsHls ||
            ext == "m3u8" ||
            cleanPath.contains(".m3u8") ||
            lowerUrl.contains(".m3u8") ||
            lowerUrl.contains("format=m3u8") ||
            lowerUrl.contains("type=m3u8") ||
            cleanPath.endsWith("/master.m3u") ||
            cleanPath.endsWith("/playlist.m3u") ||
            cleanPath.endsWith("/index.m3u")

        val hasExplicitDirectHint = forceAsVideo ||
            ext in directVideoExts ||
            secFetchDest == "video" ||
            (acceptHeader != null && acceptHeader.contains("video/")) ||
            lowerUrl.contains("mime=video%2f") ||
            lowerUrl.contains("mime=video/") ||
            lowerUrl.contains("videoplayback") ||
            lowerUrl.contains(".mp4") ||
            lowerUrl.contains(".webm") ||
            lowerUrl.contains(".m4v") ||
            lowerUrl.contains(".mov") ||
            lowerUrl.contains(".mkv")

        val isSpeculativeRange = !isHls && !hasExplicitDirectHint && hasRangeHeader && ext !in nonVideoAssetExts && ext != "html" && ext != "htm"

        if (!isHls && !hasExplicitDirectHint && !isSpeculativeRange) return null

        val guessedExt = when {
            isHls -> "ts"
            ext in directVideoExts -> ext
            lowerUrl.contains("webm") -> "webm"
            lowerUrl.contains("mkv") -> "mkv"
            else -> "mp4"
        }

        val isLikelyAd = BrowserAdBlocker.isAdRequest(url) ||
            likelyAdOrPreviewKeywords.any { lowerUrl.contains(it) } ||
            (durationHintSec != null && durationHintSec in 1L..20L)

        val rawName = pageTitle
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
            ?: cleanPath.substringAfterLast('/').substringBeforeLast('.').takeIf { it.length >= 3 }
            ?: "Video_${System.currentTimeMillis() % 100000}"

        val safeTitle = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80).trim().ifBlank { "Downloaded Video" }

        return DetectedBrowserVideo(
            url = url,
            title = safeTitle,
            isHls = isHls,
            ext = guessedExt,
            referer = referer,
            userAgent = userAgent,
            cookie = cookie,
            resolutionLabel = resolutionHint,
            durationSec = durationHintSec,
            isLikelyAd = isLikelyAd,
            fromPlayerDom = forceAsVideo || forceAsHls || secFetchDest == "video",
            needsContentTypeVerify = isSpeculativeRange
        )
    }

    /**
     * Probes exact file size & Content-Type for direct videos (HEAD Content-Length or Range 0-0 Content-Range)
     * or estimates size + duration + resolution for HLS (.m3u8) streams so users can easily
     * distinguish real videos from short ad clips. Also upgrades extensionless HLS URLs and filters out
     * non-video false positives.
     */
    suspend fun probeVideoMetadata(video: DetectedBrowserVideo): VideoProbeResult = withContext(Dispatchers.IO) {
        if (video.isHls) {
            probeHlsMetadata(video)
        } else {
            probeDirectSize(video)
        }
    }

    private fun isDefinitelyNonVideoMime(contentType: String?): Boolean {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return ct.startsWith("text/html") ||
            ct.startsWith("text/css") ||
            ct.startsWith("text/javascript") ||
            ct.startsWith("application/javascript") ||
            ct.startsWith("application/json") ||
            ct.startsWith("image/") ||
            ct.startsWith("font/") ||
            ct.startsWith("audio/")
    }

    private fun isHlsMime(contentType: String?): Boolean {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return ct.contains("mpegurl") || ct == "application/vnd.apple.mpegurl" || ct == "application/x-mpegurl"
    }

    private fun isVideoMime(contentType: String?): Boolean {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return ct.startsWith("video/") || ct == "application/octet-stream" || ct == "binary/octet-stream"
    }

    private fun extFromContentType(contentType: String?): String? {
        val ct = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return null
        return when {
            ct.contains("webm") -> "webm"
            ct.contains("matroska") -> "mkv"
            ct.contains("quicktime") -> "mov"
            ct.contains("mp4") -> "mp4"
            ct.contains("3gpp") -> "3gp"
            else -> null
        }
    }

    private fun probeDirectSize(video: DetectedBrowserVideo): VideoProbeResult {
        // 1. Try lightweight HEAD request for Content-Type + Content-Length
        var detectedContentType: String? = null
        val headSize = runCatching {
            val req = buildRequestBuilder(video.url, video).head().build()
            probeClient.newCall(req).execute().use { resp ->
                detectedContentType = resp.header("Content-Type")
                if (resp.isSuccessful) {
                    resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                } else null
            }
        }.getOrNull()

        if (isHlsMime(detectedContentType)) {
            return probeHlsMetadata(video.copy(isHls = true, ext = "ts")).copy(upgradedToHls = true, detectedExt = "ts")
        }
        if (isDefinitelyNonVideoMime(detectedContentType)) {
            return VideoProbeResult(sizeBytes = null, isEstimated = false, isConfirmedNonVideo = true)
        }
        if (headSize != null) {
            if (video.needsContentTypeVerify && !isVideoMime(detectedContentType)) {
                return VideoProbeResult(sizeBytes = null, isEstimated = false, isConfirmedNonVideo = true)
            }
            return VideoProbeResult(
                sizeBytes = headSize,
                isEstimated = false,
                detectedExt = extFromContentType(detectedContentType)
            )
        }

        // 2. Fallback: 1-byte Range GET to read total size from Content-Range: bytes 0-0/TOTAL & Content-Type
        var rangeContentType: String? = null
        val rangeSize = runCatching {
            val req = buildRequestBuilder(video.url, video)
                .header("Range", "bytes=0-0")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                rangeContentType = resp.header("Content-Type")
                if (!resp.isSuccessful && resp.code != 206) return@use null
                val cr = resp.header("Content-Range")
                val fromRange = cr?.substringAfter('/', "")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
                fromRange ?: resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 1L }
            }
        }.getOrNull()

        val finalMime = rangeContentType ?: detectedContentType
        if (isHlsMime(finalMime)) {
            return probeHlsMetadata(video.copy(isHls = true, ext = "ts")).copy(upgradedToHls = true, detectedExt = "ts")
        }
        if (isDefinitelyNonVideoMime(finalMime)) {
            return VideoProbeResult(sizeBytes = null, isEstimated = false, isConfirmedNonVideo = true)
        }
        if (video.needsContentTypeVerify && !isVideoMime(finalMime)) {
            return VideoProbeResult(sizeBytes = null, isEstimated = false, isConfirmedNonVideo = true)
        }

        return VideoProbeResult(
            sizeBytes = rangeSize,
            isEstimated = false,
            detectedExt = extFromContentType(finalMime)
        )
    }

    private fun probeHlsMetadata(video: DetectedBrowserVideo): VideoProbeResult {
        return runCatching {
            var playlistUrl = video.url
            var playlistText = fetchTextWithClient(probeClient, playlistUrl, video)
            if (!playlistText.trimStart().startsWith("#EXTM3U")) {
                return VideoProbeResult(sizeBytes = null, isEstimated = true, isConfirmedNonVideo = true)
            }
            var bandwidthBps: Long? = null
            var resolution: String? = null

            if (playlistText.contains("#EXT-X-STREAM-INF")) {
                val best = pickHighestBandwidthVariantInfo(playlistUrl, playlistText)
                if (best != null) {
                    playlistUrl = best.url
                    bandwidthBps = best.bandwidthBps
                    resolution = best.resolution
                    playlistText = fetchTextWithClient(probeClient, playlistUrl, video)
                }
            }

            var totalDurationSec = 0.0
            val segments = mutableListOf<String>()
            for (rawLine in playlistText.lines()) {
                val line = rawLine.trim()
                if (line.startsWith("#EXTINF:")) {
                    val durStr = line.removePrefix("#EXTINF:").substringBefore(',').trim()
                    durStr.toDoubleOrNull()?.let { totalDurationSec += it }
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    segments += resolveUrl(playlistUrl, line)
                }
            }

            val durLong = totalDurationSec.toLong().takeIf { it > 0L }

            // Estimate size from declared bandwidth * duration, or probe first segment * segment count
            val estimatedBytes = if (bandwidthBps != null && bandwidthBps > 0L && totalDurationSec > 0.0) {
                ((bandwidthBps / 8.0) * totalDurationSec).toLong()
            } else if (segments.isNotEmpty()) {
                val firstSegSize = runCatching {
                    val req = buildRequestBuilder(segments.first(), video).head().build()
                    probeClient.newCall(req).execute().use { resp ->
                        resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    }
                }.getOrNull()
                firstSegSize?.let { it * segments.size }
            } else {
                null
            }

            VideoProbeResult(
                sizeBytes = estimatedBytes,
                isEstimated = true,
                resolutionLabel = resolution,
                durationSec = durLong
            )
        }.getOrDefault(VideoProbeResult(sizeBytes = null, isEstimated = true))
    }

    /**
     * Downloads a detected direct video or unencrypted HLS (.m3u8) stream and saves it either
     * directly into Private Videos (hidden from Gallery with .nomedia) or Public Movies/WarPlayer.
     */
    suspend fun downloadVideo(
        context: Context,
        repository: WarPlayerRepository,
        video: DetectedBrowserVideo,
        customTitle: String,
        saveToPublic: Boolean,
        targetVaultFolderId: Long?,
        onProgress: (progress: Float, statusText: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanTitle = customTitle.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { video.title }

        val vaultDir = File(context.filesDir, "vault/video").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }
        val uuid = UUID.randomUUID().toString()
        val tempFile = File(vaultDir, "$uuid.${video.ext}")

        try {
            if (video.isHls) {
                downloadHlsToFile(video, tempFile, onProgress)
            } else {
                downloadDirectToFile(video, tempFile, onProgress)
            }

            if (!tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                error("Downloaded file was empty")
            }

            if (saveToPublic) {
                onProgress(0.98f, "Saving to Public Videos...")
                saveFileToPublicVideos(context, tempFile, cleanTitle, video.ext)
                tempFile.delete()
                repository.refreshPublicLibrary()
                Result.success("Saved '$cleanTitle' to Public Videos")
            } else {
                onProgress(0.98f, "Adding to Private Videos...")
                var durationMs = 0L
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(tempFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    retriever.release()
                }
                val mime = when (video.ext) {
                    "webm" -> "video/webm"
                    "mkv" -> "video/x-matroska"
                    "ts" -> "video/mp2t"
                    else -> "video/mp4"
                }
                val entity = MediaItemEntity(
                    id = "vault_$uuid",
                    title = cleanTitle,
                    uri = Uri.fromFile(tempFile).toString(),
                    filePath = tempFile.absolutePath,
                    mimeType = mime,
                    mediaType = MediaType.VIDEO,
                    sourceType = MediaSourceType.VAULT_PRIVATE,
                    durationMs = durationMs,
                    sizeBytes = tempFile.length(),
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    folderName = "Private Videos",
                    folderPath = vaultDir.absolutePath,
                    artworkUri = Uri.fromFile(tempFile).toString(),
                    vaultFolderId = targetVaultFolderId,
                    originalPublicName = "$cleanTitle.${video.ext}"
                )
                repository.upsertVaultMedia(entity)
                Result.success("Saved '$cleanTitle' to Private Videos")
            }
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        }
    }

    private fun buildRequestBuilder(url: String, video: DetectedBrowserVideo): Request.Builder {
        val builder = Request.Builder().url(url)
        video.userAgent?.takeIf { it.isNotBlank() }?.let { builder.header("User-Agent", it) }
        video.referer?.takeIf { it.isNotBlank() }?.let { ref ->
            builder.header("Referer", ref)
            runCatching {
                val uri = URI(ref)
                if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                    val portPart = if (uri.port != -1) ":${uri.port}" else ""
                    builder.header("Origin", "${uri.scheme}://${uri.host}$portPart")
                }
            }
        }
        video.cookie?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        return builder
    }

    private fun buildRequest(url: String, video: DetectedBrowserVideo): Request =
        buildRequestBuilder(url, video).build()

    private suspend fun downloadDirectToFile(
        video: DetectedBrowserVideo,
        destFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        onProgress(0f, "Connecting...")
        client.newCall(buildRequest(video.url, video)).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body ?: error("Empty response body")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            val buffer = ByteArray(32 * 1024)

            body.byteStream().use { input ->
                FileOutputStream(destFile).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val frac = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 0.97f)
                            val mbDone = downloaded / (1024.0 * 1024.0)
                            val mbTotal = totalBytes / (1024.0 * 1024.0)
                            onProgress(frac, String.format(java.util.Locale.US, "%.1f / %.1f MB", mbDone, mbTotal))
                        } else {
                            val mbDone = downloaded / (1024.0 * 1024.0)
                            onProgress(0.5f, String.format(java.util.Locale.US, "Downloaded %.1f MB...", mbDone))
                        }
                    }
                }
            }
        }
    }

    private suspend fun downloadHlsToFile(
        video: DetectedBrowserVideo,
        destFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        onProgress(0f, "Reading HLS stream...")
        var playlistUrl = video.url
        var playlistText = fetchText(playlistUrl, video)

        // If master playlist, pick the highest bandwidth variant automatically
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val bestVariant = pickHighestBandwidthVariant(playlistUrl, playlistText)
                ?: error("No playable variant found in HLS master playlist")
            playlistUrl = bestVariant
            playlistText = fetchText(playlistUrl, video)
        }

        if (playlistText.contains("#EXT-X-KEY") && !playlistText.contains("METHOD=NONE")) {
            error("Stream is encrypted/DRM-protected and cannot be downloaded")
        }

        val segmentUrls = playlistText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { resolveUrl(playlistUrl, it) }

        if (segmentUrls.isEmpty()) {
            error("No video segments found in HLS playlist")
        }

        FileOutputStream(destFile).use { output ->
            val buffer = ByteArray(32 * 1024)
            segmentUrls.forEachIndexed { idx, segUrl ->
                coroutineContext.ensureActive()
                val frac = (idx.toFloat() / segmentUrls.size.toFloat()).coerceIn(0f, 0.96f)
                onProgress(frac, "Segment ${idx + 1} / ${segmentUrls.size}")
                client.newCall(buildRequest(segUrl, video)).execute().use { resp ->
                    if (!resp.isSuccessful) error("Segment ${idx + 1} failed (HTTP ${resp.code})")
                    val body = resp.body ?: return@use
                    body.byteStream().use { input ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
        }
    }

    private fun fetchText(url: String, video: DetectedBrowserVideo): String =
        fetchTextWithClient(client, url, video)

    private fun fetchTextWithClient(httpClient: OkHttpClient, url: String, video: DetectedBrowserVideo): String {
        httpClient.newCall(buildRequest(url, video)).execute().use { resp ->
            if (!resp.isSuccessful) error("Playlist HTTP ${resp.code}")
            return resp.body?.string() ?: error("Empty playlist")
        }
    }

    private data class HlsVariantInfo(
        val url: String,
        val bandwidthBps: Long,
        val resolution: String?
    )

    private fun pickHighestBandwidthVariant(baseUrl: String, masterText: String): String? =
        pickHighestBandwidthVariantInfo(baseUrl, masterText)?.url

    private fun pickHighestBandwidthVariantInfo(baseUrl: String, masterText: String): HlsVariantInfo? {
        val lines = masterText.lines().map { it.trim() }
        var best: HlsVariantInfo? = null
        var pendingBandwidth = 0L
        var pendingRes: String? = null
        var expectUrl = false

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bwMatch = Regex("BANDWIDTH=(\\d+)").find(line)
                pendingBandwidth = bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val resMatch = Regex("RESOLUTION=(\\d+)x(\\d+)").find(line)
                pendingRes = resMatch?.groupValues?.getOrNull(2)?.let { "${it}p" }
                expectUrl = true
            } else if (expectUrl && line.isNotEmpty() && !line.startsWith("#")) {
                if (best == null || pendingBandwidth >= best.bandwidthBps) {
                    best = HlsVariantInfo(
                        url = resolveUrl(baseUrl, line),
                        bandwidthBps = pendingBandwidth,
                        resolution = pendingRes
                    )
                }
                expectUrl = false
            }
        }
        return best
    }

    private fun resolveUrl(baseUrl: String, relative: String): String {
        return runCatching {
            URI(baseUrl).resolve(relative).toString()
        }.getOrDefault(relative)
    }

    private fun saveFileToPublicVideos(context: Context, sourceFile: File, title: String, ext: String) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val mime = when (ext) {
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "ts" -> "video/mp2t"
            else -> "video/mp4"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$title.$ext")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/WarPlayer")
            }
        }
        val destUri = context.contentResolver.insert(collection, values)
            ?: error("Unable to create public video file")
        context.contentResolver.openOutputStream(destUri)?.use { output ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("Unable to write public video file")
    }
}
