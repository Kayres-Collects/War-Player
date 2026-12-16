package com.warplayer.app.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        MediaItemEntity::class,
        VaultFolderEntity::class,
        TagEntity::class,
        MediaTagCrossRef::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        NetworkServerEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class WarPlayerDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun vaultFolderDao(): VaultFolderDao
    abstract fun tagDao(): TagDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun networkServerDao(): NetworkServerDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_items ADD COLUMN customCoverPath TEXT")
            }
        }

        @Volatile
        private var INSTANCE: WarPlayerDatabase? = null

        fun getInstance(context: Context): WarPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WarPlayerDatabase::class.java,
                    "war_player.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
