package com.castrolabs.kbsupernova.core.data.repo

import androidx.room.withTransaction
import com.castrolabs.kbsupernova.core.data.db.ChannelEntity
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.data.db.UserPlaylistEntity
import com.castrolabs.kbsupernova.core.iptv.M3uParser
import com.castrolabs.kbsupernova.core.iptv.SafeHttp
import com.castrolabs.kbsupernova.core.iptv.UrlValidator
import com.castrolabs.kbsupernova.core.iptv.UserPlaylistBuilder
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient

data class UserPlaylist(
    val id: Long,
    val name: String,
    val sourceUrl: String?,
    val addedAt: Long,
    val updatedAt: Long,
    val channelCount: Int,
    val lastError: String?,
)

/** Resultado de importar o actualizar una lista. */
sealed interface ImportOutcome {
    data class Success(val list: UserPlaylist, val channels: Int, val skippedAdult: Int, val skippedDuplicates: Int) : ImportOutcome
    data class Failure(val message: String) : ImportOutcome
}

/**
 * Listas M3U propias del usuario. Sus canales viven en la misma tabla que el catálogo
 * (para reutilizar favoritos, historial, diagnóstico y reproductor) pero marcados con
 * `sourceList`, de modo que la sincronización mensual nunca los toca.
 */
class UserListsRepository(
    private val db: KbDatabase,
    private val client: OkHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxBytes: Long = 20L * 1024 * 1024,
) {
    private val lists = db.userPlaylistDao()
    private val channels = db.channelDao()

    fun observeLists(): Flow<List<UserPlaylist>> = lists.observeAll().map { l -> l.map { it.toModel() } }

    fun observeChannels(listId: Long): Flow<List<Channel>> =
        channels.observeUserList(listId).map { l -> l.map { it.toModel() } }

    suspend fun importFromUrl(name: String, url: String): ImportOutcome {
        val clean = url.trim()
        if (!UrlValidator.isValidHttpUrl(clean)) return ImportOutcome.Failure("La dirección debe empezar con http:// o https://")
        val text = try {
            SafeHttp.downloadText(client, clean, maxBytes)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return ImportOutcome.Failure("No se pudo descargar la lista: ${e.message ?: e.javaClass.simpleName}")
        }
        return importText(name.ifBlank { defaultName(clean) }, text, clean)
    }

    /** Importa el contenido de un archivo .m3u/.m3u8 elegido por el usuario. */
    suspend fun importText(name: String, text: String, sourceUrl: String? = null): ImportOutcome {
        val now = clock()
        val id = lists.insert(
            UserPlaylistEntity(name = name.ifBlank { "Mi lista" }.take(60), sourceUrl = sourceUrl, addedAt = now,
                updatedAt = now, channelCount = 0, lastError = null),
        )
        val outcome = apply(id, text)
        if (outcome is ImportOutcome.Failure) lists.delete(id)
        return outcome
    }

    /** Vuelve a descargar una lista importada por URL. Conserva el diagnóstico de los enlaces sin cambios. */
    suspend fun refresh(id: Long): ImportOutcome {
        val list = lists.byId(id) ?: return ImportOutcome.Failure("La lista ya no existe")
        val url = list.sourceUrl ?: return ImportOutcome.Failure("La lista se importó desde un archivo: volvé a importarla")
        val text = try {
            SafeHttp.downloadText(client, url, maxBytes)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            val msg = "No se pudo descargar la lista: ${e.message ?: e.javaClass.simpleName}"
            lists.update(list.copy(lastError = msg, updatedAt = clock()))
            return ImportOutcome.Failure(msg)
        }
        return apply(id, text)
    }

    suspend fun delete(id: Long) {
        db.withTransaction {
            val keys = channels.userListKeys(id)
            keys.chunked(500).forEach { db.favoriteDao().deleteAll(it) }
            channels.deleteUserList(id)
            lists.delete(id)
        }
    }

    private suspend fun apply(id: Long, text: String): ImportOutcome {
        val parsed = M3uParser(maxEntries = 20_000).parse(text)
        if (parsed.entries.isEmpty()) {
            return ImportOutcome.Failure("El archivo no es una lista M3U válida o no tiene canales con enlaces http/https")
        }
        val built = UserPlaylistBuilder.build(id, parsed)
        if (built.channels.isEmpty()) return ImportOutcome.Failure("La lista no tiene canales utilizables")
        val now = clock()
        db.withTransaction {
            val previous = channels.syncRows(id).associateBy { it.key }
            val entities = built.channels.map { c ->
                val old = previous[c.key]
                val base = ChannelEntity.fromModel(c, now, firstSeenAt = old?.firstSeenAt ?: now)
                if (old != null && old.streamUrl == c.streamUrl) {
                    base.copy(status = old.status, verification = old.verification,
                        lastCheckedAt = old.lastCheckedAt, lastCheckDetail = old.lastCheckDetail)
                } else {
                    base.copy(status = ChannelStatus.PENDING.name, verification = VerificationLevel.NONE.name)
                }
            }
            entities.chunked(500).forEach { channels.upsertAll(it) }
            channels.deleteUserListExcept(id, built.channels.map { it.key })
            val list = lists.byId(id)!!
            lists.update(list.copy(channelCount = built.channels.size, updatedAt = now, lastError = null))
        }
        return ImportOutcome.Success(lists.byId(id)!!.toModel(), built.channels.size, built.skippedAdult, built.skippedDuplicates)
    }

    private fun defaultName(url: String): String =
        UrlValidator.hostOf(url)?.removePrefix("www.")?.let { "Lista de $it" } ?: "Mi lista"
}

private fun UserPlaylistEntity.toModel() = UserPlaylist(id, name, sourceUrl, addedAt, updatedAt, channelCount, lastError)
