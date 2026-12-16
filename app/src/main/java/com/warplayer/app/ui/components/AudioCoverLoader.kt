package com.warplayer.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import java.io.File

/**
 * Request model for loading per-track embedded cover art directly from an individual audio file
 * (never using Android's shared album_id bucket art which duplicates covers across unrelated tracks).
 */
data class AudioCoverRequest(
    val mediaId: String,
    val uri: String,
    val filePath: String? = null
)

class AudioCoverKeyer : Keyer<AudioCoverRequest> {
    override fun key(data: AudioCoverRequest, options: Options): String {
        return "audio_cover_${data.mediaId}_${data.uri}"
    }
}

class AudioCoverFetcher(
    private val context: Context,
    private val data: AudioCoverRequest,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val retriever = MediaMetadataRetriever()
        return try {
            val path = data.filePath
            val parsedUri = Uri.parse(data.uri)
            when {
                !path.isNullOrBlank() && File(path).exists() -> retriever.setDataSource(path)
                parsedUri.scheme == "file" && !parsedUri.path.isNullOrBlank() -> retriever.setDataSource(parsedUri.path)
                else -> retriever.setDataSource(context, parsedUri)
            }

            val bytes = retriever.embeddedPicture ?: return null
            val bitmap = decodeSampledBitmap(bytes, maxDim = 512) ?: return null
            DrawableResult(
                drawable = BitmapDrawable(context.resources, bitmap),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDim: Int) = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }.getOrNull()

    class Factory(private val context: Context) : Fetcher.Factory<AudioCoverRequest> {
        override fun create(data: AudioCoverRequest, options: Options, imageLoader: ImageLoader): Fetcher {
            return AudioCoverFetcher(context, data, options)
        }
    }
}
