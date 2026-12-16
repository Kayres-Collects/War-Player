package com.warplayer.app.data.local.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class MediaStoreScanner(private val context: Context) {

    suspend fun scanVideos(): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaItemEntity>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATA
        )

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val title = displayName?.substringBeforeLast('.')?.ifBlank { null }
                        ?: rawTitle?.ifBlank { null }
                        ?: "Video $mediaId"
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val folderName = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.ifBlank { null }
                        ?: filePath?.let { File(it).parentFile?.name }
                        ?: "Videos"
                    val folderPath = filePath?.let { File(it).parent } ?: folderName

                    results += MediaItemEntity(
                        id = "pub_v_$mediaId",
                        title = title,
                        uri = contentUri.toString(),
                        filePath = filePath,
                        mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else "video/*",
                        mediaType = MediaType.VIDEO,
                        sourceType = MediaSourceType.LOCAL_PUBLIC,
                        durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                        folderName = folderName,
                        folderPath = folderPath,
                        artworkUri = contentUri.toString()
                    )
                }
            }
        }
        results
    }

    suspend fun scanAudio(): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaItemEntity>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA
        )

        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val title = rawTitle?.ifBlank { null }
                        ?: displayName?.substringBeforeLast('.')?.ifBlank { null }
                        ?: "Audio $mediaId"
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val folderName = filePath?.let { File(it).parentFile?.name } ?: "Music"
                    val folderPath = filePath?.let { File(it).parent } ?: folderName
                    results += MediaItemEntity(
                        id = "pub_a_$mediaId",
                        title = title,
                        uri = contentUri.toString(),
                        filePath = filePath,
                        mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else "audio/*",
                        mediaType = MediaType.AUDIO,
                        sourceType = MediaSourceType.LOCAL_PUBLIC,
                        durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                        folderName = folderName,
                        folderPath = folderPath,
                        artist = (if (artistCol >= 0) cursor.getString(artistCol) else null)
                            ?.takeUnless { it == "<unknown>" },
                        album = (if (albumCol >= 0) cursor.getString(albumCol) else null)
                            ?.takeUnless { it == "<unknown>" },
                        artworkUri = null
                    )
                }
            }
        }
        results
    }

    suspend fun scanImages(): List<MediaItemEntity> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaItemEntity>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.TITLE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATA
        )

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Images.Media.TITLE)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val title = displayName?.substringBeforeLast('.')?.ifBlank { null }
                        ?: rawTitle?.ifBlank { null }
                        ?: "Image $mediaId"
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val folderName = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.ifBlank { null }
                        ?: filePath?.let { File(it).parentFile?.name }
                        ?: "Pictures"
                    val folderPath = filePath?.let { File(it).parent } ?: folderName

                    results += MediaItemEntity(
                        id = "pub_i_$mediaId",
                        title = title,
                        uri = contentUri.toString(),
                        filePath = filePath,
                        mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else "image/*",
                        mediaType = MediaType.IMAGE,
                        sourceType = MediaSourceType.LOCAL_PUBLIC,
                        durationMs = 0L,
                        sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L,
                        dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol) else 0L,
                        folderName = folderName,
                        folderPath = folderPath,
                        artworkUri = contentUri.toString()
                    )
                }
            }
        }
        results
    }
}
