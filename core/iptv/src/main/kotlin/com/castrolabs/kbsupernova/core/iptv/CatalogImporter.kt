package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.Channel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient

data class SourceOutcome(val source: PlaylistSource, val entries: Int, val error: String?)

data class ImportResult(
    val channels: List<Channel>,
    val outcomes: List<SourceOutcome>,
    val epgUrls: List<String>,
) {
    val failedSources: List<SourceOutcome> get() = outcomes.filter { it.error != null }
    val allSucceeded: Boolean get() = failedSources.isEmpty()
    val anySucceeded: Boolean get() = outcomes.any { it.error == null }
}

/** Descarga y combina las fuentes. No toca la base de datos: eso lo decide la capa de datos. */
class CatalogImporter(
    private val fetcher: suspend (PlaylistSource) -> String,
    private val parser: M3uParser = M3uParser(),
    private val builder: CatalogBuilder = CatalogBuilder(),
) {
    constructor(client: OkHttpClient, maxBytesPerSource: Long = 25L * 1024 * 1024) :
        this(fetcher = { source -> SafeHttp.downloadText(client, source.url, maxBytesPerSource) })

    suspend fun import(sources: List<PlaylistSource> = PlaylistSource.entries): ImportResult = coroutineScope {
        val results = sources.map { source ->
            async {
                try {
                    source to Result.success(parser.parse(fetcher(source)))
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    source to Result.failure(e)
                }
            }
        }.map { it.await() }

        val parsed = results.mapNotNull { (s, r) -> r.getOrNull()?.let { s to it } }
        ImportResult(
            channels = builder.build(parsed),
            outcomes = results.map { (s, r) ->
                SourceOutcome(s, r.getOrNull()?.entries?.size ?: 0, r.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName })
            },
            epgUrls = parsed.flatMap { it.second.epgUrls }.distinct(),
        )
    }
}
