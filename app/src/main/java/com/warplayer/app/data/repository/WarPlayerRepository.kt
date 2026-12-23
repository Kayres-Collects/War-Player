package com.warplayer.app.data.repository

import android.net.Uri
import com.warplayer.app.data.local.db.MediaItemEntity
import com.warplayer.app.data.local.db.MediaSourceType
import com.warplayer.app.data.local.db.MediaTagCrossRef
import com.warplayer.app.data.local.db.MediaType
import com.warplayer.app.data.local.db.NetworkServerEntity
import com.warplayer.app.data.local.db.PlaylistEntity
import com.warplayer.app.data.local.db.PlaylistItemEntity
import com.warplayer.app.data.local.db.TagEntity
import com.warplayer.app.data.local.db.TagFilterEngine
import com.warplayer.app.data.local.db.TagScope
import com.warplayer.app.data.local.db.VaultFolderEntity
import com.warplayer.app.data.local.db.WarPlayerDatabase
import com.warplayer.app.data.local.scanner.MediaStoreScanner
import com.warplayer.app.data.local.vault.VaultFileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class WarPlayerRepository(
    private val db: WarPlayerDatabase,
    private val scanner: MediaStoreScanner,
    private val vaultFileManager: VaultFileManager
) {
    private val mediaDao = db.mediaDao()
    private val vaultFolderDao = db.vaultFolderDao()
    private val tagDao = db.tagDao()
    private val playlistDao = db.playlistDao()
    private val networkServerDao = db.networkServerDao()
    private val folderCoverDao = db.folderCoverDao()

    fun hasAllFilesAccess(): Boolean = vaultFileManager.hasAllFilesAccess()

    fun openAllFilesAccessSettings() = vaultFileManager.openAllFilesAccessSettings()

    fun observeFolderCovers(): Flow<List<com.warplayer.app.data.local.db.FolderCoverEntity>> =
        folderCoverDao.observeAllCovers()

    suspend fun setFolderCover(
        folderKey: String,
        imageUri: Uri,
        cropRectNormalized: android.graphics.RectF? = null,
        rotationDegrees: Int = 0
    ): Result<String> {
        val oldPath = folderCoverDao.getCoverPath(folderKey)
        val res = vaultFileManager.saveCustomCover("folder_$folderKey", imageUri, cropRectNormalized, rotationDegrees)
        res.onSuccess { newPath ->
            folderCoverDao.upsert(com.warplayer.app.data.local.db.FolderCoverEntity(folderKey, newPath))
            if (oldPath != null && oldPath != newPath) {
                vaultFileManager.deleteCustomCoverFile(oldPath)
            }
        }
        return res
    }

    suspend fun clearFolderCover(folderKey: String) {
        val oldPath = folderCoverDao.getCoverPath(folderKey)
        vaultFileManager.deleteCustomCoverFile(oldPath)
        folderCoverDao.deleteByKey(folderKey)
    }

    // --- Public Library ---
    fun observePublicVideos(): Flow<List<MediaItemEntity>> =
        mediaDao.observeBySourceAndType(MediaSourceType.LOCAL_PUBLIC, MediaType.VIDEO)

    fun observePublicAudio(): Flow<List<MediaItemEntity>> =
        mediaDao.observeBySourceAndType(MediaSourceType.LOCAL_PUBLIC, MediaType.AUDIO)

    fun observePublicImages(): Flow<List<MediaItemEntity>> =
        mediaDao.observeBySourceAndType(MediaSourceType.LOCAL_PUBLIC, MediaType.IMAGE)

    fun observeAllPublicMedia(): Flow<List<MediaItemEntity>> =
        mediaDao.observeBySource(MediaSourceType.LOCAL_PUBLIC)

    fun observeRecentlyPlayedPublic(): Flow<List<MediaItemEntity>> =
        mediaDao.observeRecentlyPlayedPublic()

    fun observeRecentlyPlayedPublicByType(mediaType: MediaType): Flow<List<MediaItemEntity>> =
        mediaDao.observeRecentlyPlayedPublicByType(mediaType)

    suspend fun refreshPublicLibrary() = withContext(Dispatchers.IO) {
        syncScannedType(MediaType.VIDEO, scanner.scanVideos())
        syncScannedType(MediaType.AUDIO, scanner.scanAudio())
        syncScannedType(MediaType.IMAGE, scanner.scanImages())
    }

    private suspend fun syncScannedType(type: MediaType, scanned: List<MediaItemEntity>) {
        val existingIds = mediaDao.getPublicIdsByType(type).toSet()
        val scannedIds = scanned.map { it.id }.toSet()

        val removedIds = (existingIds - scannedIds).toList()
        if (removedIds.isNotEmpty()) {
            mediaDao.deleteByIds(removedIds)
        }

        val newItems = scanned.filter { it.id !in existingIds }
        if (newItems.isNotEmpty()) {
            mediaDao.insertIgnore(newItems)
        }

        // Preserve user-owned fields (lastPositionMs, playCount, isFavorite, tags) while updating metadata
        scanned.filter { it.id in existingIds }.forEach { item ->
            mediaDao.updateScannedMetadata(
                id = item.id,
                title = item.title,
                uri = item.uri,
                filePath = item.filePath,
                mimeType = item.mimeType,
                durationMs = item.durationMs,
                sizeBytes = item.sizeBytes,
                dateAddedSec = item.dateAddedSec,
                folderName = item.folderName,
                folderPath = item.folderPath,
                artist = item.artist,
                album = item.album,
                artworkUri = item.artworkUri
            )
        }
    }

    suspend fun savePlaybackProgress(mediaId: String, positionMs: Long, incrementPlayCount: Boolean = false) {
        if (incrementPlayCount) {
            mediaDao.updatePlaybackProgress(mediaId, positionMs)
        } else {
            mediaDao.savePositionOnly(mediaId, positionMs)
        }
    }

    suspend fun getMediaById(id: String): MediaItemEntity? = mediaDao.getById(id)

    suspend fun toggleFavorite(item: MediaItemEntity) {
        mediaDao.setFavorite(item.id, !item.isFavorite)
    }

    suspend fun renameMedia(mediaId: String, newTitle: String) {
        if (newTitle.isNotBlank()) {
            mediaDao.renameItem(mediaId, newTitle.trim())
        }
    }

    suspend fun setCustomCover(
        item: MediaItemEntity,
        imageUri: Uri,
        cropRectNormalized: android.graphics.RectF? = null,
        rotationDegrees: Int = 0
    ): Result<String> {
        val oldPath = item.customCoverPath
        val result = vaultFileManager.saveCustomCover(item.id, imageUri, cropRectNormalized, rotationDegrees)
        result.onSuccess { newPath ->
            mediaDao.updateCustomCover(item.id, newPath)
            if (oldPath != null && oldPath != newPath) {
                vaultFileManager.deleteCustomCoverFile(oldPath)
            }
        }
        return result
    }

    suspend fun clearCustomCover(item: MediaItemEntity) {
        vaultFileManager.deleteCustomCoverFile(item.customCoverPath)
        mediaDao.updateCustomCover(item.id, null)
    }

    suspend fun deletePublicItems(items: List<MediaItemEntity>): Int {
        var count = 0
        items.forEach { item ->
            vaultFileManager.deletePublicFile(item)
            mediaDao.deleteById(item.id)
            count++
        }
        return count
    }

    // --- Tags & Mood Presets (Strictly Scoped PUBLIC vs PRIVATE) ---
    fun observeTags(scope: TagScope): Flow<List<TagEntity>> = tagDao.observeTagsByScope(scope)

    fun observeAllTagCrossRefs(): Flow<List<MediaTagCrossRef>> = tagDao.observeAllCrossRefs()

    fun observeTagsForMedia(mediaId: String, scope: TagScope): Flow<List<TagEntity>> =
        tagDao.observeTagsForMedia(mediaId, scope)

    suspend fun seedDefaultMoodTagsIfNeeded(scope: TagScope) {
        val existing = tagDao.getTagsByScope(scope)
        if (existing.isNotEmpty()) return
        val defaults = listOf(
            "Chill" to 0xFF38BDF8L,
            "Workout" to 0xFFEF4444L,
            "Focus" to 0xFF8B5CF6L,
            "Late Night" to 0xFF6366F1L,
            "Hype" to 0xFFF97316L,
            "Sad" to 0xFF64748BL,
            "Favorites" to 0xFFEAB308L
        )
        defaults.forEach { (name, color) ->
            tagDao.insertTag(
                TagEntity(
                    name = name,
                    colorHex = color,
                    scope = scope,
                    isMoodPreset = true
                )
            )
        }
    }

    suspend fun createTag(name: String, colorHex: Long, scope: TagScope, isMoodPreset: Boolean = false): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Tag name cannot be empty" }
        val existingId = tagDao.getTagIdByNameAndScope(clean, scope)
        if (existingId != null && existingId > 0L) return existingId
        val insertedId = tagDao.insertTag(
            TagEntity(
                name = clean,
                colorHex = colorHex,
                scope = scope,
                isMoodPreset = isMoodPreset
            )
        )
        return if (insertedId > 0L) insertedId else (tagDao.getTagIdByNameAndScope(clean, scope) ?: -1L)
    }

    suspend fun deleteTag(tag: TagEntity) {
        tagDao.deleteTag(tag)
    }

    suspend fun assignTagToMedia(mediaIds: List<String>, tagId: Long) {
        if (tagId <= 0L) return
        mediaIds.forEach { mediaId ->
            tagDao.addTagToMedia(MediaTagCrossRef(mediaId = mediaId, tagId = tagId))
        }
    }

    suspend fun removeTagFromMedia(mediaId: String, tagId: Long) {
        tagDao.removeTagFromMedia(mediaId, tagId)
    }

    suspend fun removeTagFromMediaBatch(mediaIds: List<String>, tagId: Long) {
        mediaIds.forEach { mediaId ->
            tagDao.removeTagFromMedia(mediaId, tagId)
        }
    }

    // --- Private Vault (Separate Video & Audio Vaults + Nested Subfolders) ---
    fun observeVaultFolders(mediaType: MediaType, parentId: Long?): Flow<List<VaultFolderEntity>> =
        vaultFolderDao.observeChildFolders(mediaType, parentId)

    fun observeAllVaultFolders(mediaType: MediaType): Flow<List<VaultFolderEntity>> =
        vaultFolderDao.observeAllFolders(mediaType)

    fun observeVaultItemsInFolder(mediaType: MediaType, folderId: Long?): Flow<List<MediaItemEntity>> =
        mediaDao.observeVaultItemsInFolder(mediaType, folderId)

    fun observeAllVaultItems(mediaType: MediaType): Flow<List<MediaItemEntity>> =
        mediaDao.observeAllVaultItems(mediaType)

    fun observeAllVaultMedia(): Flow<List<MediaItemEntity>> =
        mediaDao.observeBySource(MediaSourceType.VAULT_PRIVATE)

    suspend fun upsertVaultMedia(item: MediaItemEntity) {
        mediaDao.upsert(item)
    }

    suspend fun createVaultFolder(name: String, mediaType: MediaType, parentId: Long?): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Folder name cannot be empty" }
        return vaultFolderDao.insert(
            VaultFolderEntity(
                name = clean,
                mediaType = mediaType,
                parentId = parentId
            )
        )
    }

    suspend fun renameVaultFolder(folderId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            vaultFolderDao.rename(folderId, clean)
        }
    }

    suspend fun moveVaultFolder(folderId: Long, mediaType: MediaType, targetParentId: Long?): Boolean {
        val all = vaultFolderDao.observeAllFolders(mediaType).first()
        if (TagFilterEngine.wouldCreateCycle(all, folderId, targetParentId)) {
            return false
        }
        vaultFolderDao.moveFolder(folderId, targetParentId)
        return true
    }

    suspend fun deleteVaultFolder(folder: VaultFolderEntity) {
        // Move direct items up to parent folder before deleting the folder so files aren't lost
        val itemsInFolder = mediaDao.observeVaultItemsInFolder(folder.mediaType, folder.id).first()
        if (itemsInFolder.isNotEmpty()) {
            mediaDao.moveVaultItemsToFolder(itemsInFolder.map { it.id }, folder.parentId)
        }
        vaultFolderDao.delete(folder)
    }

    suspend fun moveVaultItemsToFolder(mediaIds: List<String>, targetFolderId: Long?) {
        if (mediaIds.isNotEmpty()) {
            mediaDao.moveVaultItemsToFolder(mediaIds, targetFolderId)
        }
    }

    fun createPublicDeleteIntentSender(uris: List<Uri>): android.content.IntentSender? =
        vaultFileManager.createPublicDeleteIntentSender(uris)

    suspend fun removePublicIdsFromDb(ids: List<String>) {
        if (ids.isNotEmpty()) {
            mediaDao.deleteByIds(ids)
        }
    }

    suspend fun movePublicItemToVault(
        source: MediaItemEntity,
        targetVaultFolderId: Long?,
        deleteOriginal: Boolean = true
    ): Result<com.warplayer.app.data.local.vault.VaultMoveResult> {
        val result = vaultFileManager.importFromMediaItem(source, targetVaultFolderId, deleteOriginal)
        result.onSuccess { moveRes ->
            mediaDao.upsert(moveRes.vaultItem)
            if (moveRes.originalDeletedDirectly) {
                mediaDao.deleteById(source.id)
            }
        }
        return result
    }

    /**
     * Copies [sources] into the Private Vault. Returns the count copied plus any original
     * public [MediaItemEntity] items that still need Android 11+ [MediaStore.createDeleteRequest]
     * confirmation so no duplicate remains in public storage.
     */
    suspend fun movePublicItemsToVault(
        sources: List<MediaItemEntity>,
        targetVaultFolderId: Long? = null
    ): Pair<Int, List<MediaItemEntity>> {
        var movedCount = 0
        val pendingDeleteOriginals = mutableListOf<MediaItemEntity>()
        sources.forEach { source ->
            val res = movePublicItemToVault(source, targetVaultFolderId, deleteOriginal = true)
            res.onSuccess { moveRes ->
                movedCount++
                if (!moveRes.originalDeletedDirectly) {
                    pendingDeleteOriginals += source
                }
            }
        }
        return movedCount to pendingDeleteOriginals
    }

    suspend fun importDocumentToVault(
        uri: Uri,
        mediaType: MediaType,
        targetVaultFolderId: Long?
    ): Result<MediaItemEntity> {
        val result = vaultFileManager.importFromDocumentUri(uri, mediaType, targetVaultFolderId)
        result.onSuccess { vaultItem ->
            mediaDao.upsert(vaultItem)
        }
        return result
    }

    suspend fun restoreVaultItemToPublic(item: MediaItemEntity): Result<Uri> {
        val result = vaultFileManager.restoreToPublicStorage(item)
        result.onSuccess {
            mediaDao.deleteById(item.id)
            refreshPublicLibrary()
        }
        return result
    }

    suspend fun deleteVaultItemPermanently(item: MediaItemEntity) {
        vaultFileManager.deleteVaultFile(item)
        mediaDao.deleteById(item.id)
    }

    // --- Playlists (Public & Private) ---
    fun observePlaylists(scope: TagScope): Flow<List<PlaylistEntity>> =
        playlistDao.observePlaylists(scope)

    fun observePlaylistMedia(playlistId: Long): Flow<List<MediaItemEntity>> =
        playlistDao.observePlaylistMedia(playlistId)

    suspend fun createPlaylist(name: String, scope: TagScope, mediaType: MediaType? = null): Long {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Playlist name cannot be empty" }
        return playlistDao.insertPlaylist(PlaylistEntity(name = clean, scope = scope, mediaType = mediaType))
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) = playlistDao.deletePlaylist(playlist)

    suspend fun addMediaToPlaylist(playlistId: Long, mediaIds: List<String>) {
        mediaIds.forEachIndexed { idx, id ->
            playlistDao.addItemToPlaylist(PlaylistItemEntity(playlistId = playlistId, mediaId = id, sortOrder = idx))
        }
    }

    suspend fun removeMediaFromPlaylist(playlistId: Long, mediaId: String) {
        playlistDao.removeItemFromPlaylist(playlistId, mediaId)
    }

    // --- Network Servers ---
    fun observeNetworkServers(): Flow<List<NetworkServerEntity>> = networkServerDao.observeServers()

    suspend fun saveNetworkServer(server: NetworkServerEntity): Long = networkServerDao.upsert(server)

    suspend fun deleteNetworkServer(server: NetworkServerEntity) = networkServerDao.delete(server)
}
