package com.warplayer.app.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class MediaType {
    VIDEO,
    AUDIO,
    IMAGE
}

enum class MediaSourceType {
    LOCAL_PUBLIC,
    VAULT_PRIVATE,
    NETWORK
}

enum class TagScope {
    PUBLIC,
    PRIVATE
}

enum class NetworkProtocol {
    SMB,
    WEBDAV,
    FTP,
    HTTP_STREAM
}

class Converters {
    @TypeConverter fun fromMediaType(value: MediaType): String = value.name
    @TypeConverter fun toMediaType(value: String): MediaType = MediaType.valueOf(value)

    @TypeConverter fun fromSourceType(value: MediaSourceType): String = value.name
    @TypeConverter fun toSourceType(value: String): MediaSourceType = MediaSourceType.valueOf(value)

    @TypeConverter fun fromTagScope(value: TagScope): String = value.name
    @TypeConverter fun toTagScope(value: String): TagScope = TagScope.valueOf(value)

    @TypeConverter fun fromNetworkProtocol(value: NetworkProtocol): String = value.name
    @TypeConverter fun toNetworkProtocol(value: String): NetworkProtocol = NetworkProtocol.valueOf(value)
}

@Entity(
    tableName = "media_items",
    indices = [
        Index("mediaType"),
        Index("sourceType"),
        Index("vaultFolderId")
    ]
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val uri: String,
    val filePath: String? = null,
    val mimeType: String? = null,
    val mediaType: MediaType,
    val sourceType: MediaSourceType,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateAddedSec: Long = 0L,
    val folderName: String = "Root",
    val folderPath: String = "",
    val artist: String? = null,
    val album: String? = null,
    val artworkUri: String? = null,
    val customCoverPath: String? = null,
    val vaultFolderId: Long? = null,
    val originalPublicName: String? = null,
    val lastPositionMs: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val isFavorite: Boolean = false
)

@Entity(
    tableName = "vault_folders",
    foreignKeys = [
        ForeignKey(
            entity = VaultFolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("mediaType"),
        Index("parentId")
    ]
)
data class VaultFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val mediaType: MediaType,
    val parentId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tags",
    indices = [
        Index(value = ["name", "scope"], unique = true),
        Index("scope")
    ]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: Long = 0xFFFF6B2B,
    val scope: TagScope,
    val isMoodPreset: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_tag_cross_ref",
    primaryKeys = ["mediaId", "tagId"],
    foreignKeys = [
        ForeignKey(
            entity = MediaItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["id"],
            childColumns = ["tagId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("mediaId"),
        Index("tagId")
    ]
)
data class MediaTagCrossRef(
    val mediaId: String,
    val tagId: Long
)

@Entity(
    tableName = "playlists",
    indices = [Index("scope")]
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val scope: TagScope,
    val mediaType: MediaType? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MediaItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("playlistId"),
        Index("mediaId")
    ]
)
data class PlaylistItemEntity(
    val playlistId: Long,
    val mediaId: String,
    val sortOrder: Int = 0
)

@Entity(tableName = "network_servers")
data class NetworkServerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val protocol: NetworkProtocol,
    val host: String,
    val port: Int = 0,
    val shareOrPath: String = "",
    val username: String = "",
    val password: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "folder_covers")
data class FolderCoverEntity(
    @PrimaryKey val folderKey: String,
    val coverPath: String
)
