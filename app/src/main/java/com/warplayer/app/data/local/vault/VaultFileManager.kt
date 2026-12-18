package com.warplayer.app.data.local.vault

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class VaultMoveResult(
    val vaultItem: MediaItemEntity,
    val originalDeletedDirectly: Boolean,
    val originalUri: Uri
)

/**
 * Manages moving files into app-private storage (hidden from Gallery, Files, and MediaStore)
 * for both Private Videos and Private Audio, plus restoring back to public storage.
 */
class VaultFileManager(private val context: Context) {

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    fun openAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure {
                val fallback = android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
            }
        }
    }

    fun createPublicDeleteIntentSender(uris: List<Uri>): android.content.IntentSender? {
        if (uris.isEmpty()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            }.getOrNull()
        } else {
            null
        }
    }

    private fun vaultRoot(mediaType: MediaType): File {
        val sub = when (mediaType) {
            MediaType.VIDEO -> "video"
            MediaType.AUDIO -> "audio"
            MediaType.IMAGE -> "image"
        }
        val dir = File(context.filesDir, "vault/$sub")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
        return dir
    }

    /**
     * Moves a public [MediaItemEntity] into the app-private vault.
     * When All Files Access is granted, performs a direct silent move (no Android "Delete?" dialog!)
     * using atomic renameTo() where possible or direct transfer + unlink + MediaStore index removal.
     */
    suspend fun importFromMediaItem(
        source: MediaItemEntity,
        targetVaultFolderId: Long?,
        deleteOriginal: Boolean = true
    ): Result<VaultMoveResult> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceUri = Uri.parse(source.uri)
            val extension = guessExtension(source.title, source.filePath, source.mimeType, source.mediaType)
            val uuid = UUID.randomUUID().toString()
            val destFile = File(vaultRoot(source.mediaType), "$uuid.$extension")
            val sourceFile = source.filePath?.takeIf { it.isNotBlank() }?.let { File(it) }

            var movedSilently = false

            // Fast path: direct filesystem move when All Files Access is granted
            if (deleteOriginal && hasAllFilesAccess() && sourceFile != null && sourceFile.exists()) {
                if (sourceFile.renameTo(destFile)) {
                    movedSilently = true
                } else {
                    FileInputStream(sourceFile).use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    }
                    movedSilently = sourceFile.delete()
                }
                if (movedSilently) {
                    // Clean up MediaStore entry immediately so Gallery & library don't show a ghost file
                    runCatching { context.contentResolver.delete(sourceUri, null, null) }
                    runCatching {
                        android.media.MediaScannerConnection.scanFile(
                            context,
                            arrayOf(sourceFile.absolutePath),
                            null,
                            null
                        )
                    }
                }
            }

            // Fallback path when All Files Access isn't granted yet
            if (!destFile.exists() || destFile.length() == 0L) {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("Unable to read source media file")

                if (deleteOriginal && !movedSilently) {
                    movedSilently = runCatching {
                        val deletedRows = context.contentResolver.delete(sourceUri, null, null)
                        deletedRows > 0 || (sourceFile != null && sourceFile.delete())
                    }.getOrDefault(false)
                }
            }

            val vaultItem = MediaItemEntity(
                id = "vault_$uuid",
                title = source.title,
                uri = Uri.fromFile(destFile).toString(),
                filePath = destFile.absolutePath,
                mimeType = source.mimeType,
                mediaType = source.mediaType,
                sourceType = MediaSourceType.VAULT_PRIVATE,
                durationMs = source.durationMs,
                sizeBytes = destFile.length(),
                dateAddedSec = System.currentTimeMillis() / 1000L,
                folderName = when (source.mediaType) {
                    MediaType.VIDEO -> "Private Videos"
                    MediaType.AUDIO -> "Private Audio"
                    MediaType.IMAGE -> "Private Images"
                },
                folderPath = destFile.parent ?: "",
                artist = source.artist,
                album = source.album,
                artworkUri = if (source.mediaType == MediaType.VIDEO || source.mediaType == MediaType.IMAGE) Uri.fromFile(destFile).toString() else source.artworkUri,
                customCoverPath = source.customCoverPath,
                vaultFolderId = targetVaultFolderId,
                originalPublicName = "${source.title}.$extension",
                lastPositionMs = source.lastPositionMs
            )

            VaultMoveResult(
                vaultItem = vaultItem,
                originalDeletedDirectly = movedSilently,
                originalUri = sourceUri
            )
        }
    }

    /**
     * Imports an arbitrary picked document URI (from Android system file picker) directly into the vault.
     */
    suspend fun importFromDocumentUri(
        sourceUri: Uri,
        mediaType: MediaType,
        targetVaultFolderId: Long?
    ): Result<MediaItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val mimeType = context.contentResolver.getType(sourceUri)
            val displayName = queryDisplayName(sourceUri) ?: "Imported_${System.currentTimeMillis()}"
            val baseTitle = displayName.substringBeforeLast('.').ifBlank { displayName }
            val ext = displayName.substringAfterLast('.', "").ifBlank {
                guessExtension(baseTitle, null, mimeType, mediaType)
            }

            val uuid = UUID.randomUUID().toString()
            val destFile = File(vaultRoot(mediaType), "$uuid.$ext")

            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to open selected file")

            var durationMs = 0L
            var artist: String? = null
            var album: String? = null
            if (mediaType != MediaType.IMAGE) {
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(destFile.absolutePath)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    retriever.release()
                }
            }

            MediaItemEntity(
                id = "vault_$uuid",
                title = baseTitle,
                uri = Uri.fromFile(destFile).toString(),
                filePath = destFile.absolutePath,
                mimeType = mimeType ?: when (mediaType) {
                    MediaType.VIDEO -> "video/*"
                    MediaType.AUDIO -> "audio/*"
                    MediaType.IMAGE -> "image/*"
                },
                mediaType = mediaType,
                sourceType = MediaSourceType.VAULT_PRIVATE,
                durationMs = durationMs,
                sizeBytes = destFile.length(),
                dateAddedSec = System.currentTimeMillis() / 1000L,
                folderName = when (mediaType) {
                    MediaType.VIDEO -> "Private Videos"
                    MediaType.AUDIO -> "Private Audio"
                    MediaType.IMAGE -> "Private Images"
                },
                folderPath = destFile.parent ?: "",
                artist = artist,
                album = album,
                artworkUri = if (mediaType == MediaType.VIDEO || mediaType == MediaType.IMAGE) Uri.fromFile(destFile).toString() else null,
                vaultFolderId = targetVaultFolderId,
                originalPublicName = displayName
            )
        }
    }

    /**
     * Restores a vault file back to public MediaStore (Movies/WarPlayer, Music/WarPlayer, or Pictures/WarPlayer)
     * and deletes the private copy.
     */
    suspend fun restoreToPublicStorage(item: MediaItemEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = item.filePath ?: error("Vault file path missing")
            val sourceFile = File(sourcePath)
            require(sourceFile.exists()) { "Vault file not found on disk" }

            val ext = sourceFile.extension.ifBlank {
                when (item.mediaType) {
                    MediaType.VIDEO -> "mp4"
                    MediaType.AUDIO -> "mp3"
                    MediaType.IMAGE -> "jpg"
                }
            }
            val targetName = item.originalPublicName?.ifBlank { null } ?: "${item.title}.$ext"

            val collection = when (item.mediaType) {
                MediaType.VIDEO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
                MediaType.AUDIO -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                MediaType.IMAGE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                put(
                    MediaStore.MediaColumns.MIME_TYPE,
                    item.mimeType ?: when (item.mediaType) {
                        MediaType.VIDEO -> "video/mp4"
                        MediaType.AUDIO -> "audio/mpeg"
                        MediaType.IMAGE -> "image/jpeg"
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relDir = when (item.mediaType) {
                        MediaType.VIDEO -> "${Environment.DIRECTORY_MOVIES}/WarPlayer"
                        MediaType.AUDIO -> "${Environment.DIRECTORY_MUSIC}/WarPlayer"
                        MediaType.IMAGE -> "${Environment.DIRECTORY_PICTURES}/WarPlayer"
                    }
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                }
            }

            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Failed to create public destination file")

            context.contentResolver.openOutputStream(destUri)?.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to write restored file")

            sourceFile.delete()
            destUri
        }
    }

    suspend fun deleteVaultFile(item: MediaItemEntity) = withContext(Dispatchers.IO) {
        item.filePath?.let { path ->
            runCatching { File(path).delete() }
        }
        item.customCoverPath?.let { path ->
            runCatching { File(path).delete() }
        }
    }

    suspend fun deletePublicFile(item: MediaItemEntity): Boolean = withContext(Dispatchers.IO) {
        val deleted = runCatching {
            val uri = Uri.parse(item.uri)
            val rows = context.contentResolver.delete(uri, null, null)
            rows > 0 || (!item.filePath.isNullOrBlank() && File(item.filePath).delete())
        }.getOrDefault(false)
        item.customCoverPath?.let { path ->
            runCatching { File(path).delete() }
        }
        deleted
    }

    suspend fun saveCustomCover(
        mediaId: String,
        imageUri: Uri,
        cropRectNormalized: android.graphics.RectF? = null,
        rotationDegrees: Int = 0
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val coversDir = File(context.filesDir, "covers").apply { if (!exists()) mkdirs() }
            val safeId = mediaId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            // Use timestamp suffix so Coil cache immediately refreshes to the new cover photo
            val destFile = File(coversDir, "${safeId}_${System.currentTimeMillis()}.jpg")

            val decoded = decodeOrientedBitmap(imageUri, maxDim = 1600)
                ?: error("Unable to decode selected image")

            val rotated = if (rotationDegrees % 360 != 0) {
                val matrix = android.graphics.Matrix().apply { postRotate((rotationDegrees % 360).toFloat()) }
                android.graphics.Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val cropped = if (cropRectNormalized != null) {
                val left = (cropRectNormalized.left * rotated.width).toInt().coerceIn(0, (rotated.width - 1).coerceAtLeast(0))
                val top = (cropRectNormalized.top * rotated.height).toInt().coerceIn(0, (rotated.height - 1).coerceAtLeast(0))
                val right = (cropRectNormalized.right * rotated.width).toInt().coerceIn(left + 1, rotated.width)
                val bottom = (cropRectNormalized.bottom * rotated.height).toInt().coerceIn(top + 1, rotated.height)
                val w = (right - left).coerceAtLeast(1)
                val h = (bottom - top).coerceAtLeast(1)
                android.graphics.Bitmap.createBitmap(rotated, left, top, w, h).also {
                    if (it !== rotated) rotated.recycle()
                }
            } else {
                rotated
            }

            val maxOut = 960
            val finalBmp = if (cropped.width > maxOut || cropped.height > maxOut) {
                val scale = minOf(maxOut.toFloat() / cropped.width, maxOut.toFloat() / cropped.height)
                val targetW = (cropped.width * scale).toInt().coerceAtLeast(1)
                val targetH = (cropped.height * scale).toInt().coerceAtLeast(1)
                android.graphics.Bitmap.createScaledBitmap(cropped, targetW, targetH, true).also {
                    if (it !== cropped) cropped.recycle()
                }
            } else {
                cropped
            }

            FileOutputStream(destFile).use { out ->
                finalBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
            }
            finalBmp.recycle()
            destFile.absolutePath
        }
    }

    private fun decodeOrientedBitmap(imageUri: Uri, maxDim: Int): android.graphics.Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val res = runCatching {
                val source = if (imageUri.scheme == "file" && !imageUri.path.isNullOrBlank()) {
                    android.graphics.ImageDecoder.createSource(File(imageUri.path!!))
                } else {
                    android.graphics.ImageDecoder.createSource(context.contentResolver, imageUri)
                }
                android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    if (w > maxDim || h > maxDim) {
                        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
                        decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                    }
                }
            }.getOrNull()
            if (res != null) return res
        }
        val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() } ?: return null
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return android.graphics.BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
    }

    suspend fun deleteCustomCoverFile(path: String?) = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    private fun guessExtension(title: String, path: String?, mime: String?, mediaType: MediaType): String {
        val fromPath = path?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }
        if (!fromPath.isNullOrBlank()) return fromPath
        val fromTitle = title.substringAfterLast('.', "").takeIf { title.contains('.') && it.length in 2..5 }
        if (!fromTitle.isNullOrBlank()) return fromTitle
        return when {
            mime?.contains("png") == true -> "png"
            mime?.contains("webp") == true -> "webp"
            mime?.contains("gif") == true -> "gif"
            mime?.contains("heic") == true || mime?.contains("heif") == true -> "heic"
            mime?.contains("jpeg") == true || mime?.contains("jpg") == true -> "jpg"
            mime?.contains("mkv") == true || mime?.contains("matroska") == true -> "mkv"
            mime?.contains("webm") == true -> "webm"
            mime?.contains("flac") == true -> "flac"
            mime?.contains("wav") == true -> "wav"
            mime?.contains("ogg") == true -> "ogg"
            mime?.contains("aac") == true || mime?.contains("mp4a") == true -> "m4a"
            mediaType == MediaType.VIDEO -> "mp4"
            mediaType == MediaType.IMAGE -> "jpg"
            else -> "mp3"
        }
    }
}
