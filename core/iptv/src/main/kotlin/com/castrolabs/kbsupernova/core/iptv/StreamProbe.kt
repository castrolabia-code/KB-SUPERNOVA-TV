package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.StreamLabel
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import com.castrolabs.kbsupernova.core.model.YouTubeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

data class ProbeRequest(
    val url: String,
    val referrer: String? = null,
    val userAgent: String? = null,
    val labels: Set<StreamLabel> = emptySet(),
)

data class ProbeResult(
    val status: ChannelStatus,
    val verification: VerificationLevel,
    val detail: String,
    val elapsedMillis: Long,
)

/** Decide si el dispositivo puede decodificar un códec RFC 6381 (p. ej. "avc1.64001f"). */
fun interface CodecSupport {
    fun isSupported(codec: String): Boolean

    companion object {
        /** Conservador: H.264, H.265, AAC, AC-3/E-AC-3, MP3. En Android se usa MediaCodecList. */
        val COMMON = CodecSupport { codec ->
            val c = codec.trim().lowercase()
            listOf("avc1", "avc3", "hvc1", "hev1", "mp4a", "ac-3", "ec-3", "mp3", ".mp3").any { c.startsWith(it) }
        }
    }
}

/**
 * Diagnóstico liviano de una transmisión. Descarga como máximo: la lista maestra, una
 * lista de medios y los primeros bytes de un segmento. Nunca descarga video completo.
 *
 * Distingue "respuesta HTTP exitosa" de "transmisión reproducible": sólo devuelve
 * [ChannelStatus.PLAYABLE] cuando un segmento multimedia respondió con datos y los
 * códecs declarados son compatibles.
 */
class StreamProbe(
    baseClient: OkHttpClient,
    private val codecSupport: CodecSupport = CodecSupport.COMMON,
    private val maxPlaylistBytes: Long = 512L * 1024,
    private val segmentProbeBytes: Int = 4096,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Base de YouTube (configurable para pruebas). */
    private val youtubeBase: String = "https://www.youtube.com",
) {
    private val client = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    private class Fetched(val code: Int, val contentType: String?, val body: ByteArray, val finalUrl: String)

    suspend fun probe(request: ProbeRequest): ProbeResult = withContext(Dispatchers.IO) {
        val start = clock()
        fun result(status: ChannelStatus, level: VerificationLevel, detail: String) =
            ProbeResult(status, level, detail, clock() - start)

        YouTubeSource.channelId(request.url)?.let { id ->
            return@withContext try {
                probeYouTube(id, ::result)
            } catch (e: InterruptedIOException) {
                result(ChannelStatus.UNREACHABLE, VerificationLevel.NONE, "YouTube: tiempo de espera agotado")
            } catch (e: IOException) {
                result(ChannelStatus.UNREACHABLE, VerificationLevel.NONE, "YouTube: error de red (${e.javaClass.simpleName})")
            }
        }
        if (!UrlValidator.isValidHttpUrl(request.url)) {
            return@withContext result(ChannelStatus.UNSUPPORTED, VerificationLevel.NONE, "URL inválida")
        }
        try {
            val first = fetch(request, request.url, rangeBytes = null, limit = maxPlaylistBytes)
            httpFailure(first.code, request.labels)?.let { (status, msg) ->
                return@withContext result(status, VerificationLevel.NONE, msg)
            }
            val text = first.body.toString(Charsets.UTF_8).trimStart('﻿', ' ', '\n', '\r')
            when {
                text.startsWith("#EXTM3U") -> probeHls(request, first.finalUrl, text, ::result)
                text.contains("<MPD", ignoreCase = true) ->
                    result(ChannelStatus.PENDING, VerificationLevel.MANIFEST, "DASH: manifiesto accesible; segmentos sin verificar")
                looksLikeMedia(first.contentType, first.body) ->
                    result(ChannelStatus.PLAYABLE, VerificationLevel.SEGMENTS, "Flujo multimedia directo con datos")
                else -> result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST,
                    "La respuesta no es una transmisión (${first.contentType ?: "tipo desconocido"})")
            }
        } catch (e: ResponseTooLargeException) {
            result(ChannelStatus.UNSUPPORTED, VerificationLevel.NONE, "Lista demasiado grande")
        } catch (e: InterruptedIOException) {
            result(ChannelStatus.UNREACHABLE, VerificationLevel.NONE, "Tiempo de espera agotado")
        } catch (e: IOException) {
            result(ChannelStatus.UNREACHABLE, VerificationLevel.NONE, "Error de red: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Señal oficial publicada en YouTube: consulta la página pública "/channel/ID/live"
     * (sin descargar video) y luego oEmbed para confirmar que el dueño permite insertarla.
     */
    private fun probeYouTube(
        channelId: String,
        result: (ChannelStatus, VerificationLevel, String) -> ProbeResult,
    ): ProbeResult {
        val page = Request.Builder().url("$youtubeBase/channel/$channelId/live")
            .header("User-Agent", DESKTOP_UA)
            .header("Accept-Language", "es-AR,es;q=0.9")
            .header("Cookie", "CONSENT=YES+1; SOCS=CAI")
            .build()
        val html = client.newCall(page).execute().use { r ->
            if (!r.isSuccessful) {
                return result(ChannelStatus.UNREACHABLE, VerificationLevel.NONE, "YouTube respondió HTTP ${r.code}")
            }
            String(readUpTo(r.body.byteStream(), MAX_YOUTUBE_PAGE), Charsets.UTF_8)
        }
        val videoId = liveVideoId(html)
            ?: return result(ChannelStatus.UNREACHABLE, VerificationLevel.MANIFEST, "El canal no está transmitiendo en vivo ahora")
        val oembed = Request.Builder()
            .url("$youtubeBase/oembed?format=json&url=https://www.youtube.com/watch?v=$videoId")
            .header("User-Agent", DESKTOP_UA)
            .build()
        return client.newCall(oembed).execute().use { r ->
            when {
                r.isSuccessful -> result(ChannelStatus.PLAYABLE, VerificationLevel.PLATFORM_LIVE,
                    "YouTube: transmisión en vivo activa e insertable")
                r.code == 401 || r.code == 403 -> result(ChannelStatus.UNSUPPORTED, VerificationLevel.PLATFORM_LIVE,
                    "El canal no permite ver su vivo fuera de YouTube")
                else -> result(ChannelStatus.PENDING, VerificationLevel.MANIFEST,
                    "En vivo en YouTube; no se pudo confirmar la inserción (HTTP ${r.code})")
            }
        }
    }

    private fun probeHls(
        request: ProbeRequest,
        baseUrl: String,
        text: String,
        result: (ChannelStatus, VerificationLevel, String) -> ProbeResult,
    ): ProbeResult {
        var mediaUrl = baseUrl
        var mediaText = text
        if (text.contains("#EXT-X-STREAM-INF")) {
            val variants = HlsPlaylist.parseVariants(text)
            if (variants.isEmpty()) return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST, "Lista maestra sin variantes")
            val playable = variants.filter { v -> v.codecs.isEmpty() || v.codecs.all { codecSupport.isSupported(it) } }
            if (playable.isEmpty()) {
                return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST,
                    "Códecs no compatibles: " + variants.flatMap { it.codecs }.distinct().joinToString())
            }
            val chosen = playable.minBy { it.bandwidth ?: Long.MAX_VALUE } // la más liviana
            mediaUrl = resolve(baseUrl, chosen.uri) ?: return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST, "Variante con URL inválida")
            val media = fetch(request, mediaUrl, null, maxPlaylistBytes)
            httpFailure(media.code, request.labels)?.let { (s, m) -> return result(s, VerificationLevel.MANIFEST, "Variante: $m") }
            mediaText = media.body.toString(Charsets.UTF_8)
            mediaUrl = media.finalUrl
        }
        if (HlsPlaylist.hasUnsupportedDrm(mediaText)) {
            return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST, "Protegido con DRM no compatible")
        }
        val segment = HlsPlaylist.lastSegmentUri(mediaText)
            ?: return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST, "Lista de medios sin segmentos")
        val segmentUrl = resolve(mediaUrl, segment)
            ?: return result(ChannelStatus.UNSUPPORTED, VerificationLevel.MANIFEST, "Segmento con URL inválida")
        val seg = fetch(request, segmentUrl, rangeBytes = segmentProbeBytes, limit = segmentProbeBytes.toLong() * 4)
        httpFailure(seg.code, request.labels)?.let { (s, m) -> return result(s, VerificationLevel.MANIFEST, "Segmento: $m") }
        if (seg.body.isEmpty()) return result(ChannelStatus.UNREACHABLE, VerificationLevel.MANIFEST, "Segmento vacío")
        return result(ChannelStatus.PLAYABLE, VerificationLevel.SEGMENTS, "HLS: lista y segmento accesibles")
    }

    private fun fetch(request: ProbeRequest, url: String, rangeBytes: Int?, limit: Long): Fetched {
        val builder = Request.Builder().url(url)
            .header("User-Agent", request.userAgent ?: SafeHttp.USER_AGENT)
        request.referrer?.let { builder.header("Referer", it) }
        rangeBytes?.let { builder.header("Range", "bytes=0-${it - 1}") }
        client.newCall(builder.build()).execute().use { response ->
            val body = if (response.isSuccessful) {
                val stream = response.body.byteStream()
                if (rangeBytes != null) readUpTo(stream, rangeBytes) else SafeHttp.readLimited(stream, limit)
            } else ByteArray(0)
            return Fetched(response.code, response.header("Content-Type"), body, response.request.url.toString())
        }
    }

    private fun readUpTo(input: java.io.InputStream, max: Int): ByteArray {
        val buf = ByteArray(max)
        var read = 0
        while (read < max) {
            val n = input.read(buf, read, max - read)
            if (n < 0) break
            read += n
        }
        return buf.copyOf(read)
    }

    companion object {
        private const val MAX_YOUTUBE_PAGE = 3 * 1024 * 1024
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        private val VIDEO_ID = Regex("\"videoId\":\"([\\w-]{11})\"")

        /** Id del video en vivo si la página "/live" corresponde a una transmisión activa. */
        fun liveVideoId(html: String): String? {
            if (!html.contains("\"isLive\":true") && !html.contains("\"isLiveNow\":true")) return null
            return VIDEO_ID.find(html)?.groupValues?.get(1)
        }

        /** Traduce códigos HTTP de error a un estado. null si el código es exitoso. */
        fun httpFailure(code: Int, labels: Set<StreamLabel> = emptySet()): Pair<ChannelStatus, String>? = when (code) {
            in 200..299 -> null
            401, 407 -> ChannelStatus.AUTH_REQUIRED to "Requiere autenticación (HTTP $code)"
            451 -> ChannelStatus.GEO_BLOCKED to "No disponible en esta región (HTTP 451)"
            403 -> if (StreamLabel.GEO_BLOCKED in labels)
                ChannelStatus.GEO_BLOCKED to "Acceso denegado por región (HTTP 403)"
            else ChannelStatus.AUTH_REQUIRED to "Acceso denegado (HTTP 403)"
            404, 410 -> ChannelStatus.UNREACHABLE to "Recurso no encontrado (HTTP $code)"
            else -> ChannelStatus.UNREACHABLE to "Servidor respondió HTTP $code"
        }

        fun resolve(base: String, ref: String): String? =
            base.toHttpUrlOrNull()?.resolve(ref.trim())?.toString()?.takeIf { UrlValidator.isValidHttpUrl(it) }

        private fun looksLikeMedia(contentType: String?, body: ByteArray): Boolean {
            val ct = contentType?.lowercase() ?: ""
            if (ct.startsWith("video/") || ct.startsWith("audio/") || ct.contains("mp2t") || ct.contains("octet-stream")) {
                return body.isNotEmpty()
            }
            // MPEG-TS: byte de sincronía 0x47
            return body.size >= 188 && body[0] == 0x47.toByte()
        }
    }
}
