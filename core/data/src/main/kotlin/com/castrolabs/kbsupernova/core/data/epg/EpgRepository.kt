package com.castrolabs.kbsupernova.core.data.epg

import androidx.room.withTransaction
import com.castrolabs.kbsupernova.core.data.db.ChannelEntity
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.data.db.ProgrammeEntity
import com.castrolabs.kbsupernova.core.iptv.ResponseTooLargeException
import com.castrolabs.kbsupernova.core.iptv.SafeHttp
import com.castrolabs.kbsupernova.core.iptv.UrlValidator
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.NowNext
import com.castrolabs.kbsupernova.core.model.Programme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FilterInputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

data class EpgRefreshResult(val programmes: Int, val errors: List<String>)

/**
 * Guía de programación. Si no hay datos para un canal se devuelve un estado vacío:
 * nunca se inventa programación.
 */
class EpgRepository(
    private val db: KbDatabase,
    private val client: OkHttpClient,
    private val parser: XmltvParser = XmltvParser(),
    private val maxDownloadBytes: Long = 80L * 1024 * 1024,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun observeNowNext(channel: Channel): Flow<NowNext> {
        val id = ChannelEntity.baseId(channel.tvgId) ?: return flowOf(NowNext(null, null))
        val now = clock()
        return db.programmeDao().observeNowNext(id, now).map { list ->
            val current = list.firstOrNull { it.startMillis <= now }
            val next = list.firstOrNull { it.startMillis > now }
            NowNext(current?.toModel(), next?.toModel())
        }
    }

    suspend fun nowNext(channel: Channel): NowNext {
        val id = ChannelEntity.baseId(channel.tvgId) ?: return NowNext(null, null)
        val now = clock()
        val list = db.programmeDao().upcoming(listOf(id), now, now + TimeUnit.HOURS.toMillis(12))
        return NowNext(list.firstOrNull { it.startMillis <= now }?.toModel(), list.firstOrNull { it.startMillis > now }?.toModel())
    }

    /** Programas próximos para la grilla, agrupados por tvg-id base. */
    suspend fun upcomingFor(channels: List<Channel>, hours: Int = 4): Map<String, List<Programme>> {
        val ids = channels.mapNotNull { ChannelEntity.baseId(it.tvgId) }.distinct()
        if (ids.isEmpty()) return emptyMap()
        val now = clock()
        return ids.chunked(500).flatMap { chunk ->
            db.programmeDao().upcoming(chunk, now, now + TimeUnit.HOURS.toMillis(hours.toLong()))
        }.map { it.toModel() }.groupBy { it.channelId }
    }

    suspend fun refresh(urls: List<String>): EpgRefreshResult = withContext(Dispatchers.IO) {
        val wanted = db.channelDao().allTvgBaseIds().toHashSet()
        if (wanted.isEmpty() || urls.isEmpty()) return@withContext EpgRefreshResult(0, emptyList())
        val now = clock()
        val windowStart = now - TimeUnit.HOURS.toMillis(2)
        val windowEnd = now + TimeUnit.HOURS.toMillis(36)
        val collected = ArrayList<Programme>()
        val errors = ArrayList<String>()
        for (url in urls.filter { UrlValidator.isValidHttpUrl(it) }.take(5)) {
            try {
                download(url) { stream ->
                    parser.parse(stream, wanted, windowStart, windowEnd) { collected += it }
                }
            } catch (e: Exception) {
                errors += "$url: ${if (e is ResponseTooLargeException) "demasiado grande" else e.message ?: e.javaClass.simpleName}"
            }
        }
        if (collected.isNotEmpty()) {
            val unique = collected.distinctBy { Triple(it.channelId, it.startMillis, it.title) }
            db.withTransaction {
                db.programmeDao().clear()
                unique.chunked(1000).forEach { chunk -> db.programmeDao().insertAll(chunk.map { it.toEntity() }) }
            }
        } else {
            db.programmeDao().deleteEndedBefore(now - TimeUnit.HOURS.toMillis(2))
        }
        EpgRefreshResult(collected.size, errors)
    }

    private fun download(url: String, block: (InputStream) -> Unit) {
        val request = Request.Builder().url(url).header("User-Agent", SafeHttp.USER_AGENT).build()
        val longClient = client.newBuilder().readTimeout(60, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES).build()
        longClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val limited = LimitedInputStream(response.body.byteStream(), maxDownloadBytes)
            val gz = url.substringBefore('?').endsWith(".gz", true)
            val stream = if (gz) GZIPInputStream(limited) else limited
            stream.use(block)
        }
    }

    /** Para pruebas: importa XMLTV desde un flujo ya abierto. */
    suspend fun importFrom(input: InputStream): Int {
        val wanted = db.channelDao().allTvgBaseIds().toHashSet()
        val now = clock()
        val list = ArrayList<Programme>()
        parser.parse(input, wanted, now - TimeUnit.HOURS.toMillis(2), now + TimeUnit.HOURS.toMillis(36)) { list += it }
        db.withTransaction {
            db.programmeDao().clear()
            db.programmeDao().insertAll(list.map { it.toEntity() })
        }
        return list.size
    }

    private class LimitedInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) check(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) check(it) }
        private fun check(n: Int) {
            count += n
            if (count > limit) throw ResponseTooLargeException(limit)
        }
    }
}

private fun ProgrammeEntity.toModel() = Programme(channelId, title, startMillis, endMillis, description)
private fun Programme.toEntity() = ProgrammeEntity(0, channelId, title, startMillis, endMillis, description)
