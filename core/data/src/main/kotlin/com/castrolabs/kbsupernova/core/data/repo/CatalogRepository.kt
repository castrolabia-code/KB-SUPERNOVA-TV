package com.castrolabs.kbsupernova.core.data.repo

import com.castrolabs.kbsupernova.core.data.db.ChannelEntity
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.data.db.SyncLogEntity
import com.castrolabs.kbsupernova.core.iptv.ChannelNormalizer
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.SyncResult
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CatalogRepository(private val db: KbDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val channels = db.channelDao()

    private fun Flow<List<ChannelEntity>>.models() = map { list -> list.map { it.toModel() } }

    fun observeArgentina(limit: Int = 300): Flow<List<Channel>> = channels.observeArgentina(limit).models()
    fun observeInternational(limit: Int = 120): Flow<List<Channel>> = channels.observeInternational(limit).models()
    fun observeCategory(category: ChannelCategory, limit: Int = 80): Flow<List<Channel>> =
        channels.observeByCategory("%,${category.iptvId},%", limit).models()
    fun observeOfficial(): Flow<List<Channel>> = channels.observeOfficial().models()
    fun observeAll(): Flow<List<Channel>> = channels.observeAll().models()
    fun observeAllPreview(limit: Int = 60): Flow<List<Channel>> = channels.observeAllPlayableFirst(limit).models()
    fun observeChannel(key: String): Flow<Channel?> = channels.observeByKey(key).map { it?.toModel() }
    fun observeActiveCount(): Flow<Int> = channels.observeActiveCount()
    fun observeStatusCounts(): Flow<Map<ChannelStatus, Int>> = channels.observeStatusCounts().map { rows ->
        rows.mapNotNull { r -> runCatching { ChannelStatus.valueOf(r.status) }.getOrNull()?.let { it to r.count } }.toMap()
    }

    fun search(query: String): Flow<List<Channel>> =
        channels.search("%" + ChannelNormalizer.comparableName(query) + "%").models()

    suspend fun channel(key: String): Channel? = channels.byKey(key)?.toModel()
    suspend fun channelByNumber(number: Int): Channel? = channels.byNumber(number)?.toModel()
    suspend fun isEmpty(): Boolean = channels.activeCount() == 0

    /** Resultado observado por el reproductor: la verificación más fuerte posible. */
    suspend fun reportPlayback(key: String, status: ChannelStatus, detail: String?) {
        val level = if (status == ChannelStatus.PLAYABLE) VerificationLevel.PLAYBACK else VerificationLevel.MANIFEST
        channels.updateStatus(key, status.name, level.name, clock(), detail)
    }

    fun observeLatestSync(): Flow<SyncResult?> = db.syncLogDao().observeLatest().map { it?.toModel() }

    suspend fun recentSyncs(limit: Int = 10): List<SyncResult> = db.syncLogDao().recent(limit).map { it.toModel() }
}

internal fun SyncLogEntity.toModel() = SyncResult(
    startedAt, finishedAt, success, totalChannels, newChannels, updatedChannels, removedChannels,
    sourcesOk, sourcesFailed, message, trigger,
)
