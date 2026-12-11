package com.castrolabs.kbsupernova.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.castrolabs.kbsupernova.core.iptv.ChannelNormalizer
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.StreamLabel
import com.castrolabs.kbsupernova.core.model.VerificationLevel

@Entity(
    tableName = "channels",
    indices = [Index("number"), Index("active"), Index("countryCode"), Index("tvgBaseId"), Index("sourceList")],
)
data class ChannelEntity(
    @PrimaryKey val key: String,
    val tvgId: String?,
    /** tvg-id sin la señal (@SD) en minúsculas, para unir con la guía EPG. */
    val tvgBaseId: String?,
    val name: String,
    val searchName: String,
    val logoUrl: String?,
    val streamUrl: String,
    /** URLs alternativas separadas por salto de línea. */
    val alternateUrls: String,
    val countryCode: String?,
    /** Categorías con formato ",news,sports," para consultas LIKE. */
    val categories: String,
    val inArgentinaList: Boolean,
    val quality: String?,
    val labels: String,
    val httpReferrer: String?,
    val httpUserAgent: String?,
    val number: Int,
    val status: String,
    val verification: String,
    val lastCheckedAt: Long?,
    val lastCheckDetail: String?,
    /** false si el canal desapareció de las fuentes en una actualización completa. */
    val active: Boolean,
    val firstSeenAt: Long,
    val updatedAt: Long,
    /** Señal oficial curada (canales de aire y noticias). */
    @ColumnInfo(defaultValue = "0") val official: Boolean = false,
    /** Lista IPTV importada por el usuario a la que pertenece; null = catálogo público. */
    val sourceList: Long? = null,
    /** group-title declarado por la lista del usuario. */
    val userGroup: String? = null,
) {
    fun toModel(): Channel = Channel(
        key = key,
        tvgId = tvgId,
        name = name,
        logoUrl = logoUrl,
        streamUrl = streamUrl,
        alternateUrls = alternateUrls.split('\n').filter { it.isNotBlank() },
        countryCode = countryCode,
        categories = categories.split(',').mapNotNull { ChannelCategory.fromId(it) }.toSet(),
        inArgentinaList = inArgentinaList,
        quality = quality,
        labels = labels.split(',').mapNotNull { v -> StreamLabel.entries.firstOrNull { it.name == v } }.toSet(),
        httpReferrer = httpReferrer,
        httpUserAgent = httpUserAgent,
        number = number,
        status = runCatching { ChannelStatus.valueOf(status) }.getOrDefault(ChannelStatus.PENDING),
        verification = runCatching { VerificationLevel.valueOf(verification) }.getOrDefault(VerificationLevel.NONE),
        lastCheckedAt = lastCheckedAt,
        lastCheckDetail = lastCheckDetail,
        official = official,
        userListId = sourceList,
        group = userGroup,
    )

    companion object {
        fun fromModel(c: Channel, now: Long, firstSeenAt: Long = now): ChannelEntity = ChannelEntity(
            key = c.key,
            tvgId = c.tvgId,
            tvgBaseId = baseId(c.tvgId),
            name = c.name,
            searchName = ChannelNormalizer.comparableName(c.name),
            logoUrl = c.logoUrl,
            streamUrl = c.streamUrl,
            alternateUrls = c.alternateUrls.joinToString("\n"),
            countryCode = c.countryCode,
            categories = if (c.categories.isEmpty()) "" else c.categories.joinToString(",", ",", ",") { it.iptvId },
            inArgentinaList = c.inArgentinaList,
            quality = c.quality,
            labels = c.labels.joinToString(",") { it.name },
            httpReferrer = c.httpReferrer,
            httpUserAgent = c.httpUserAgent,
            number = c.number,
            status = c.status.name,
            verification = c.verification.name,
            lastCheckedAt = c.lastCheckedAt,
            lastCheckDetail = c.lastCheckDetail,
            active = true,
            firstSeenAt = firstSeenAt,
            updatedAt = now,
            official = c.official,
            sourceList = c.userListId,
            userGroup = c.group,
        )

        fun baseId(tvgId: String?): String? = tvgId?.substringBefore('@')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    }
}

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val channelKey: String,
    val position: Int,
    val addedAt: Long,
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val channelKey: String,
    val lastWatchedAt: Long,
)

@Entity(tableName = "programmes", indices = [Index(value = ["channelId", "startMillis"])])
data class ProgrammeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelId: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val description: String?,
)

@Entity(tableName = "sync_log")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long,
    val success: Boolean,
    val totalChannels: Int,
    val newChannels: Int,
    val updatedChannels: Int,
    val removedChannels: Int,
    val sourcesOk: Int,
    val sourcesFailed: Int,
    val message: String,
    @ColumnInfo(defaultValue = "manual") val trigger: String,
)

/** Lista IPTV importada por el usuario (por URL o desde un archivo). */
@Entity(tableName = "user_playlists")
data class UserPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** URL de origen; null si se importó desde un archivo. */
    val sourceUrl: String?,
    val addedAt: Long,
    val updatedAt: Long,
    val channelCount: Int,
    val lastError: String?,
)

/** Fila mínima usada para comparar el catálogo previo durante la sincronización. */
data class ChannelSyncRow(
    val key: String,
    val streamUrl: String,
    val alternateUrls: String,
    val active: Boolean,
    val firstSeenAt: Long,
    val status: String,
    val verification: String,
    val lastCheckedAt: Long?,
    val lastCheckDetail: String?,
)
