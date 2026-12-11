package com.castrolabs.kbsupernova.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ChannelDao {
    @Query("SELECT COUNT(*) FROM channels WHERE active = 1 AND sourceList IS NULL")
    suspend fun activeCount(): Int

    @Query("SELECT COUNT(*) FROM channels WHERE active = 1 AND sourceList IS NULL")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT `key`, streamUrl, alternateUrls, active, firstSeenAt, status, verification, lastCheckedAt, lastCheckDetail FROM channels WHERE sourceList IS NULL")
    suspend fun syncRows(): List<ChannelSyncRow>

    @Upsert
    suspend fun upsertAll(channels: List<ChannelEntity>)

    @Query("UPDATE channels SET active = 0, updatedAt = :now WHERE `key` IN (:keys)")
    suspend fun deactivate(keys: List<String>, now: Long)

    @Query("SELECT * FROM channels WHERE `key` = :key")
    suspend fun byKey(key: String): ChannelEntity?

    @Query("SELECT * FROM channels WHERE `key` = :key")
    fun observeByKey(key: String): Flow<ChannelEntity?>

    @Query("SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL AND number = :number LIMIT 1")
    suspend fun byNumber(number: Int): ChannelEntity?

    @Query("SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL ORDER BY number")
    fun observeAll(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE active = 1 AND official = 1 AND sourceList IS NULL ORDER BY number")
    fun observeOfficial(): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE active = 1 AND official = 1 AND sourceList IS NULL ORDER BY number")
    suspend fun officialChannels(): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE sourceList = :listId ORDER BY number")
    fun observeUserList(listId: Long): Flow<List<ChannelEntity>>

    @Query("SELECT `key` FROM channels WHERE sourceList = :listId")
    suspend fun userListKeys(listId: Long): List<String>

    @Query("DELETE FROM channels WHERE sourceList = :listId")
    suspend fun deleteUserList(listId: Long)

    @Query("SELECT `key`, streamUrl, alternateUrls, active, firstSeenAt, status, verification, lastCheckedAt, lastCheckDetail FROM channels WHERE sourceList = :listId")
    suspend fun syncRows(listId: Long): List<ChannelSyncRow>

    @Query("DELETE FROM channels WHERE sourceList = :listId AND `key` NOT IN (:keep)")
    suspend fun deleteUserListExcept(listId: Long, keep: List<String>)

    @Query("SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL AND status NOT IN ('UNSUPPORTED','AUTH_REQUIRED') ORDER BY number LIMIT :limit")
    fun observeAllPlayableFirst(limit: Int): Flow<List<ChannelEntity>>

    @Query(
        "SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL AND (inArgentinaList = 1 OR countryCode = 'ar') " +
            "AND status NOT IN ('UNSUPPORTED','AUTH_REQUIRED') ORDER BY number LIMIT :limit",
    )
    fun observeArgentina(limit: Int): Flow<List<ChannelEntity>>

    @Query(
        "SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL AND inArgentinaList = 0 AND (countryCode IS NULL OR countryCode != 'ar') " +
            "AND status NOT IN ('UNSUPPORTED','AUTH_REQUIRED') ORDER BY CASE status WHEN 'PLAYABLE' THEN 0 ELSE 1 END, number LIMIT :limit",
    )
    fun observeInternational(limit: Int): Flow<List<ChannelEntity>>

    /** [pattern] tiene la forma "%,news,%". Argentina y Latinoamérica (por idioma) primero. */
    @Query(
        "SELECT * FROM channels WHERE active = 1 AND sourceList IS NULL AND categories LIKE :pattern " +
            "AND status NOT IN ('UNSUPPORTED','AUTH_REQUIRED') " +
            "ORDER BY CASE WHEN inArgentinaList = 1 OR countryCode = 'ar' THEN 0 " +
            "WHEN countryCode IN ('uy','cl','py','bo','pe','ec','co','ve','mx','es','cr','pa','gt','hn','sv','ni','do','cu','pr') THEN 1 ELSE 2 END, " +
            "CASE status WHEN 'PLAYABLE' THEN 0 ELSE 1 END, number LIMIT :limit",
    )
    fun observeByCategory(pattern: String, limit: Int): Flow<List<ChannelEntity>>

    @Query("SELECT * FROM channels WHERE active = 1 AND searchName LIKE :pattern ORDER BY number LIMIT 200")
    fun search(pattern: String): Flow<List<ChannelEntity>>

    @Query(
        "SELECT * FROM channels WHERE active = 1 AND (lastCheckedAt IS NULL OR lastCheckedAt < :olderThan) " +
            "ORDER BY CASE WHEN `key` IN (SELECT channelKey FROM favorites) THEN 0 " +
            "WHEN inArgentinaList = 1 OR countryCode = 'ar' THEN 1 ELSE 2 END, number LIMIT :limit",
    )
    suspend fun diagnosticsCandidates(olderThan: Long, limit: Int): List<ChannelEntity>

    @Query(
        "UPDATE channels SET status = :status, verification = :verification, lastCheckedAt = :checkedAt, " +
            "lastCheckDetail = :detail WHERE `key` = :key",
    )
    suspend fun updateStatus(key: String, status: String, verification: String, checkedAt: Long, detail: String?)

    @Query("SELECT status, COUNT(*) AS count FROM channels WHERE active = 1 GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCount>>

    @Query("SELECT tvgBaseId FROM channels WHERE active = 1 AND tvgBaseId IS NOT NULL")
    suspend fun allTvgBaseIds(): List<String>
}

data class StatusCount(val status: String, val count: Int)

@Dao
interface FavoriteDao {
    @Query("SELECT c.* FROM favorites f JOIN channels c ON c.`key` = f.channelKey ORDER BY f.position")
    fun observeFavoriteChannels(): Flow<List<ChannelEntity>>

    @Query("SELECT channelKey FROM favorites ORDER BY position")
    fun observeKeys(): Flow<List<String>>

    @Query("SELECT * FROM favorites ORDER BY position")
    suspend fun all(): List<FavoriteEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM favorites")
    suspend fun maxPosition(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE channelKey = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM favorites WHERE channelKey IN (:keys)")
    suspend fun deleteAll(keys: List<String>)

    @Upsert
    suspend fun upsertAll(favorites: List<FavoriteEntity>)
}

@Dao
interface HistoryDao {
    @Query("SELECT c.* FROM history h JOIN channels c ON c.`key` = h.channelKey WHERE c.active = 1 ORDER BY h.lastWatchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ChannelEntity>>

    @Upsert
    suspend fun upsert(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE channelKey NOT IN (SELECT channelKey FROM history ORDER BY lastWatchedAt DESC LIMIT 50)")
    suspend fun trim()
}

@Dao
interface ProgrammeDao {
    @Query("SELECT * FROM programmes WHERE channelId = :channelId AND endMillis > :now ORDER BY startMillis LIMIT 2")
    fun observeNowNext(channelId: String, now: Long): Flow<List<ProgrammeEntity>>

    @Query("SELECT * FROM programmes WHERE channelId IN (:channelIds) AND endMillis > :now AND startMillis < :until ORDER BY channelId, startMillis")
    suspend fun upcoming(channelIds: List<String>, now: Long, until: Long): List<ProgrammeEntity>

    @Query("DELETE FROM programmes")
    suspend fun clear()

    @Query("DELETE FROM programmes WHERE endMillis < :before")
    suspend fun deleteEndedBefore(before: Long)

    @Insert
    suspend fun insertAll(programmes: List<ProgrammeEntity>)

    @Query("SELECT COUNT(*) FROM programmes")
    suspend fun count(): Int
}

@Dao
interface SyncLogDao {
    @Insert
    suspend fun insert(entry: SyncLogEntity)

    @Query("SELECT * FROM sync_log ORDER BY finishedAt DESC LIMIT 1")
    fun observeLatest(): Flow<SyncLogEntity?>

    @Query("SELECT * FROM sync_log ORDER BY finishedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<SyncLogEntity>
}

@Dao
interface UserPlaylistDao {
    @Query("SELECT * FROM user_playlists ORDER BY addedAt")
    fun observeAll(): Flow<List<UserPlaylistEntity>>

    @Query("SELECT * FROM user_playlists WHERE id = :id")
    suspend fun byId(id: Long): UserPlaylistEntity?

    @Insert
    suspend fun insert(entity: UserPlaylistEntity): Long

    @androidx.room.Update
    suspend fun update(entity: UserPlaylistEntity)

    @Query("DELETE FROM user_playlists WHERE id = :id")
    suspend fun delete(id: Long)
}
