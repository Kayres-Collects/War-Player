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
    val detectedAtMs: Long = System.currentTimeMillis()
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

    private val directVideoExts = setOf("mp4", "webm", "m4v", "mov", "mkv", "3gp")

    /**
     * Identifies progressive video URLs (.mp4, .webm, etc.) and HLS playlists (.m3u8)
     * while ignoring individual .ts segments and tiny non-video assets.
     */
    fun classifyVideoUrl(url: String, pageTitle: String?, referer: String?, userAgent: String?, cookie: String?): DetectedBrowserVideo? {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
        val ext = cleanPath.substringAfterLast('.', "")
        val isHls = ext == "m3u8" || cleanPath.contains(".m3u8")
        val isDirect = ext in directVideoExts ||
            url.lowercase().contains("mime=video%2f") ||
            url.lowercase().contains("mime=video/")

        if (!isHls && !isDirect) return null

        val guessedExt = when {
            isHls -> "ts"
            ext in directVideoExts -> ext
            url.lowercase().contains("webm") -> "webm"
            else -> "mp4"
        }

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
            cookie = cookie
        )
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

    private fun buildRequest(url: String, video: DetectedBrowserVideo): Request {
        val builder = Request.Builder().url(url)
        video.userAgent?.takeIf { it.isNotBlank() }?.let { builder.header("User-Agent", it) }
        video.referer?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
        video.cookie?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
        return builder.build()
    }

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

    private fun fetchText(url: String, video: DetectedBrowserVideo): String {
        client.newCall(buildRequest(url, video)).execute().use { resp ->
            if (!resp.isSuccessful) error("Playlist HTTP ${resp.code}")
            return resp.body?.string() ?: error("Empty playlist")
        }
    }

    private fun pickHighestBandwidthVariant(baseUrl: String, masterText: String): String? {
        val lines = masterText.lines().map { it.trim() }
        var bestBandwidth = -1L
        var bestUrl: String? = null
        var pendingBandwidth = 0L
        var expectUrl = false

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val match = Regex("BANDWIDTH=(\\d+)").find(line)
                pendingBandwidth = match?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                expectUrl = true
            } else if (expectUrl && line.isNotEmpty() && !line.startsWith("#")) {
                if (pendingBandwidth >= bestBandwidth) {
                    bestBandwidth = pendingBandwidth
                    bestUrl = resolveUrl(baseUrl, line)
                }
                expectUrl = false
            }
        }
        return bestUrl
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
