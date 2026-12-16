package com.warplayer.app.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items WHERE sourceType = :sourceType AND mediaType = :mediaType ORDER BY dateAddedSec DESC")
    fun observeBySourceAndType(sourceType: MediaSourceType, mediaType: MediaType): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceType = :sourceType ORDER BY dateAddedSec DESC")
    fun observeBySource(sourceType: MediaSourceType): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceType = 'VAULT_PRIVATE' AND mediaType = :mediaType AND ((:folderId IS NULL AND vaultFolderId IS NULL) OR vaultFolderId = :folderId) ORDER BY title ASC")
    fun observeVaultItemsInFolder(mediaType: MediaType, folderId: Long?): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceType = 'VAULT_PRIVATE' AND mediaType = :mediaType ORDER BY dateAddedSec DESC")
    fun observeAllVaultItems(mediaType: MediaType): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceType = 'LOCAL_PUBLIC' AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 15")
    fun observeRecentlyPlayedPublic(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sourceType = 'LOCAL_PUBLIC' AND mediaType = :mediaType AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 5")
    fun observeRecentlyPlayedPublicByType(mediaType: MediaType): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaItemEntity?

    @Query("SELECT id FROM media_items WHERE sourceType = 'LOCAL_PUBLIC' AND mediaType = :mediaType")
    suspend fun getPublicIdsByType(mediaType: MediaType): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(items: List<MediaItemEntity>)

    @Query(
        """
        UPDATE media_items SET
            title = :title,
            uri = :uri,
            filePath = :filePath,
            mimeType = :mimeType,
            durationMs = :durationMs,
            sizeBytes = :sizeBytes,
            dateAddedSec = :dateAddedSec,
            folderName = :folderName,
            folderPath = :folderPath,
            artist = :artist,
            album = :album,
            artworkUri = :artworkUri
        WHERE id = :id
        """
    )
    suspend fun updateScannedMetadata(
        id: String,
        title: String,
        uri: String,
        filePath: String?,
        mimeType: String?,
        durationMs: Long,
        sizeBytes: Long,
        dateAddedSec: Long,
        folderName: String,
        folderPath: String,
        artist: String?,
        album: String?,
        artworkUri: String?
    )

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE media_items SET lastPositionMs = :positionMs, lastPlayedAt = :timestamp, playCount = playCount + 1 WHERE id = :id")
    suspend fun updatePlaybackProgress(id: String, positionMs: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE media_items SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun savePositionOnly(id: String, positionMs: Long)

    @Query("UPDATE media_items SET vaultFolderId = :targetFolderId WHERE id IN (:mediaIds)")
    suspend fun moveVaultItemsToFolder(mediaIds: List<String>, targetFolderId: Long?)

    @Query("UPDATE media_items SET title = :newTitle WHERE id = :mediaId")
    suspend fun renameItem(mediaId: String, newTitle: String)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id = :mediaId")
    suspend fun setFavorite(mediaId: String, favorite: Boolean)

    @Query("UPDATE media_items SET customCoverPath = :coverPath WHERE id = :mediaId")
    suspend fun updateCustomCover(mediaId: String, coverPath: String?)
}

@Dao
interface VaultFolderDao {
    @Query("SELECT * FROM vault_folders WHERE mediaType = :mediaType AND ((:parentId IS NULL AND parentId IS NULL) OR parentId = :parentId) ORDER BY name ASC")
    fun observeChildFolders(mediaType: MediaType, parentId: Long?): Flow<List<VaultFolderEntity>>

    @Query("SELECT * FROM vault_folders WHERE mediaType = :mediaType ORDER BY name ASC")
    fun observeAllFolders(mediaType: MediaType): Flow<List<VaultFolderEntity>>

    @Query("SELECT * FROM vault_folders WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VaultFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: VaultFolderEntity): Long

    @Query("UPDATE vault_folders SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE vault_folders SET parentId = :newParentId WHERE id = :id")
    suspend fun moveFolder(id: Long, newParentId: Long?)

    @Delete
    suspend fun delete(folder: VaultFolderEntity)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags WHERE scope = :scope ORDER BY isMoodPreset DESC, name ASC")
    fun observeTagsByScope(scope: TagScope): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags WHERE scope = :scope ORDER BY isMoodPreset DESC, name ASC")
    suspend fun getTagsByScope(scope: TagScope): List<TagEntity>

    @Query("SELECT id FROM tags WHERE LOWER(name) = LOWER(:name) AND scope = :scope LIMIT 1")
    suspend fun getTagIdByNameAndScope(name: String, scope: TagScope): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Update
    suspend fun updateTag(tag: TagEntity)

    @Delete
    suspend fun deleteTag(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTagToMedia(crossRef: MediaTagCrossRef)

    @Query("DELETE FROM media_tag_cross_ref WHERE mediaId = :mediaId AND tagId = :tagId")
    suspend fun removeTagFromMedia(mediaId: String, tagId: Long)

    @Query("SELECT * FROM media_tag_cross_ref")
    fun observeAllCrossRefs(): Flow<List<MediaTagCrossRef>>

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN media_tag_cross_ref c ON t.id = c.tagId
        WHERE c.mediaId = :mediaId AND t.scope = :scope
        ORDER BY t.name ASC
        """
    )
    fun observeTagsForMedia(mediaId: String, scope: TagScope): Flow<List<TagEntity>>
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists WHERE scope = :scope ORDER BY createdAt DESC")
    fun observePlaylists(scope: TagScope): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Delete
    suspend fun deletePlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addItemToPlaylist(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND mediaId = :mediaId")
    suspend fun removeItemFromPlaylist(playlistId: Long, mediaId: String)

    @Query(
        """
        SELECT m.* FROM media_items m
        INNER JOIN playlist_items p ON m.id = p.mediaId
        WHERE p.playlistId = :playlistId
        ORDER BY p.sortOrder ASC
        """
    )
    fun observePlaylistMedia(playlistId: Long): Flow<List<MediaItemEntity>>
}

@Dao
interface NetworkServerDao {
    @Query("SELECT * FROM network_servers ORDER BY createdAt DESC")
    fun observeServers(): Flow<List<NetworkServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: NetworkServerEntity): Long

    @Delete
    suspend fun delete(server: NetworkServerEntity)
}

@Dao
interface FolderCoverDao {
    @Query("SELECT * FROM folder_covers")
    fun observeAllCovers(): Flow<List<FolderCoverEntity>>

    @Query("SELECT coverPath FROM folder_covers WHERE folderKey = :folderKey LIMIT 1")
    suspend fun getCoverPath(folderKey: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(cover: FolderCoverEntity)

    @Query("DELETE FROM folder_covers WHERE folderKey = :folderKey")
    suspend fun deleteByKey(folderKey: String)
}
