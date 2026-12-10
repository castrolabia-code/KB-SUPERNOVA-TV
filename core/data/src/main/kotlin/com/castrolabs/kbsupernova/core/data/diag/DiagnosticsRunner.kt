package com.castrolabs.kbsupernova.core.data.diag

import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.iptv.ProbeRequest
import com.castrolabs.kbsupernova.core.iptv.StreamProbe
import com.castrolabs.kbsupernova.core.iptv.UrlValidator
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
                    val model = channel.toModel()
                    throttle(UrlValidator.hostOf(model.streamUrl) ?: "")
                    val r = probe.probe(ProbeRequest(model.streamUrl, model.httpReferrer, model.httpUserAgent, model.labels))
                    dao.updateStatus(channel.key, r.status.name, r.verification.name, clock(),
                        "${r.detail} · ${r.elapsedMillis} ms")
                    onProgress(done.incrementAndGet(), total)
                }
            }
        }.awaitAll()
        total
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
