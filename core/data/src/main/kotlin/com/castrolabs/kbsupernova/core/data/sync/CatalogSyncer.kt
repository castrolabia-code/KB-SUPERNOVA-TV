package com.castrolabs.kbsupernova.core.data.sync

import androidx.room.withTransaction
import com.castrolabs.kbsupernova.core.data.db.ChannelEntity
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.data.db.SyncLogEntity
import com.castrolabs.kbsupernova.core.data.repo.toModel
import com.castrolabs.kbsupernova.core.iptv.CatalogImporter
import com.castrolabs.kbsupernova.core.iptv.ImportResult
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.SyncResult
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Aplica una importación sobre la base local de forma segura:
 *  - si ninguna fuente respondió, el catálogo anterior queda intacto;
 *  - los canales nuevos se insertan, los enlaces modificados se actualizan (y vuelven a
 *    "pendiente de prueba"), los existentes conservan su diagnóstico;
 *  - sólo se desactivan canales ausentes cuando TODAS las fuentes respondieron y el
 *    resultado no es sospechosamente pequeño;
 *  - favoritos e historial viven en tablas separadas por clave estable: no se tocan.
 */
class CatalogSyncer(
    private val db: KbDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    suspend fun sync(importer: CatalogImporter, trigger: String, onEpgUrls: suspend (List<String>) -> Unit = {}): SyncResult =
        mutex.withLock {
            val started = clock()
            val result = try {
                importer.import()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                return@withLock record(failure(started, trigger, "Error inesperado: ${e.message ?: e.javaClass.simpleName}", 0, 0))
            }
            if (!result.anySucceeded || result.channels.isEmpty()) {
                val detail = result.failedSources.joinToString("; ") { "${it.source.displayName}: ${it.error}" }
                return@withLock record(
                    failure(started, trigger, "Ninguna fuente disponible. Se conserva el catálogo anterior. $detail",
                        0, result.outcomes.size),
                )
            }
            val applied = apply(result, started, trigger)
            if (result.epgUrls.isNotEmpty()) onEpgUrls(result.epgUrls)
            record(applied)
        }

    private suspend fun apply(result: ImportResult, started: Long, trigger: String): SyncResult {
        val now = clock()
        var added = 0
        var updated = 0
        var removed = 0
        db.withTransaction {
            val dao = db.channelDao()
            val previous = dao.syncRows().associateBy { it.key }
            val previousActive = previous.values.count { it.active }

            val entities = result.channels.map { channel ->
                val old = previous[channel.key]
                if (old == null) {
                    added++
                    ChannelEntity.fromModel(channel, now)
                } else {
                    val linksChanged = old.streamUrl != channel.streamUrl ||
                        old.alternateUrls != channel.alternateUrls.joinToString("\n")
                    if (linksChanged || !old.active) updated++
                    val base = ChannelEntity.fromModel(channel, now, firstSeenAt = old.firstSeenAt)
                    if (linksChanged) {
                        base.copy(status = ChannelStatus.PENDING.name, verification = VerificationLevel.NONE.name)
                    } else {
                        base.copy(
                            status = old.status,
                            verification = old.verification,
                            lastCheckedAt = old.lastCheckedAt,
                            lastCheckDetail = old.lastCheckDetail,
                        )
                    }
                }
            }
            entities.chunked(500).forEach { dao.upsertAll(it) }

            val newKeys = result.channels.mapTo(HashSet()) { it.key }
            val missing = previous.values.filter { it.active && it.key !in newKeys }.map { it.key }
            val suspicious = previousActive > 0 && result.channels.size < previousActive * 0.5
            if (result.allSucceeded && !suspicious && missing.isNotEmpty()) {
                missing.chunked(500).forEach { dao.deactivate(it, now) }
                removed = missing.size
            }
        }
        val failed = result.failedSources
        val msg = buildString {
            append("Catálogo actualizado: ${result.channels.size} canales")
            append(" ($added nuevos, $updated actualizados, $removed retirados)")
            if (failed.isNotEmpty()) {
                append(". Fuentes con error: ")
                append(failed.joinToString { it.source.displayName })
                append(" (no se retiraron canales)")
            }
        }
        return SyncResult(
            startedAt = started,
            finishedAt = clock(),
            success = true,
            totalChannels = result.channels.size,
            newChannels = added,
            updatedChannels = updated,
            removedChannels = removed,
            sourcesOk = result.outcomes.size - failed.size,
            sourcesFailed = failed.size,
            message = msg,
            trigger = trigger,
        )
    }

    private fun failure(started: Long, trigger: String, message: String, ok: Int, failed: Int) = SyncResult(
        started, clock(), false, 0, 0, 0, 0, ok, failed, message.trim(), trigger,
    )

    private suspend fun record(result: SyncResult): SyncResult {
        db.syncLogDao().insert(
            SyncLogEntity(
                startedAt = result.startedAt, finishedAt = result.finishedAt, success = result.success,
                totalChannels = result.totalChannels, newChannels = result.newChannels,
                updatedChannels = result.updatedChannels, removedChannels = result.removedChannels,
                sourcesOk = result.sourcesOk, sourcesFailed = result.sourcesFailed,
                message = result.message, trigger = result.trigger,
            ),
        )
        return db.syncLogDao().recent(1).first().toModel()
    }
}
