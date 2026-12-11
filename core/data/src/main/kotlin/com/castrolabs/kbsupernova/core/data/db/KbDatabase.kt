package com.castrolabs.kbsupernova.core.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ChannelEntity::class, FavoriteEntity::class, HistoryEntity::class, ProgrammeEntity::class, SyncLogEntity::class,
        UserPlaylistEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class KbDatabase : RoomDatabase() {
    abstract fun channelDao(): ChannelDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun programmeDao(): ProgrammeDao
    abstract fun syncLogDao(): SyncLogDao
    abstract fun userPlaylistDao(): UserPlaylistDao

    companion object {
        fun create(context: Context): KbDatabase =
            Room.databaseBuilder(context.applicationContext, KbDatabase::class.java, "kb_supernova.db").build()
    }
}
