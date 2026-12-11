package com.castrolabs.kbsupernova.core.data.diag

import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.iptv.ProbeRequest
import com.castrolabs.kbsupernova.core.iptv.StreamProbe
import com.castrolabs.kbsupernova.core.iptv.UrlValidator
import com.castrolabs.kbsupernova.core.iptv.ProbeResult
import com.castrolabs.kbsupernova.core.data.db.ChannelEntity
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.YouTubeSource
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Ejecuta diagnósticos con moderación para no sobrecargar servidores:
 *  - como máximo [concurrency] pruebas simultáneas;
 *  - al menos [perHostSpacingMillis] entre pedidos al mismo servidor;
 *  - omite canales verificados hace menos de [recheckAfterMillis];
 *  - prioriza favoritos y canales argentinos.
 */
class DiagnosticsRunner(
    private val db: KbDatabase,
    private val probe: StreamProbe,
    private val concurrency: Int = 3,
    private val perHostSpacingMillis: Long = 1_500,
    private val recheckAfterMillis: Long = TimeUnit.DAYS.toMillis(7),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val hostLocks = HashMap<String, Mutex>()
    private val hostLast = HashMap<String, Long>()
    private val mapLock = Mutex()

    suspend fun run(maxChannels: Int, onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): Int = coroutineScope {
        val dao = db.channelDao()
        val candidates = dao.diagnosticsCandidates(clock() - recheckAfterMillis, maxChannels)
        val total = candidates.size
        val done = AtomicInteger(0)
        val semaphore = Semaphore(concurrency)
        onProgress(0, total)
        candidates.map { channel ->
            async {
                semaphore.withPermit {
                    check(channel)
                    onProgress(done.incrementAndGet(), total)
                }
            }
        }.awaitAll()
        total
    }

    /**
     * Verifica ahora los canales de aire y noticias oficiales (son pocos). Si la señal
     * principal falla prueba las alternativas oficiales (p. ej. el vivo de YouTube).
     */
    suspend fun checkOfficial(): Int = coroutineScope {
        val list = db.channelDao().officialChannels()
        list.map { async { semaphoreOfficial.withPermit { check(it) } } }.awaitAll()
        list.size
    }

    private val semaphoreOfficial = Semaphore(3)

    private suspend fun check(channel: ChannelEntity) {
        val model = channel.toModel()
        val urls = if (model.official) listOf(model.streamUrl) + model.alternateUrls else listOf(model.streamUrl)
        var result: ProbeResult? = null
        var usedIndex = 0
        for ((i, url) in urls.withIndex()) {
            throttle(UrlValidator.hostOf(url) ?: if (YouTubeSource.isYouTube(url)) "www.youtube.com" else "")
            val r = probe.probe(ProbeRequest(url, model.httpReferrer, model.httpUserAgent, model.labels))
            if (result == null || r.status == ChannelStatus.PLAYABLE) { result = r; usedIndex = i }
            if (r.status == ChannelStatus.PLAYABLE) break
        }
        val r = result ?: return
        val prefix = if (usedIndex > 0) "Señal alternativa ${usedIndex + 1}: " else ""
        db.channelDao().updateStatus(channel.key, r.status.name, r.verification.name, clock(),
            "$prefix${r.detail} · ${r.elapsedMillis} ms")
    }

    private suspend fun throttle(host: String) {
        val lock = mapLock.withLock { hostLocks.getOrPut(host) { Mutex() } }
        lock.withLock {
            val last = mapLock.withLock { hostLast[host] } ?: 0L
            val wait = last + perHostSpacingMillis - clock()
            if (wait > 0) delay(wait)
            mapLock.withLock { hostLast[host] = clock() }
        }
    }
}
