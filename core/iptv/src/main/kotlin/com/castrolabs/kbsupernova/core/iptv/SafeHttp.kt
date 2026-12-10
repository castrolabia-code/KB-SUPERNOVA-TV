package com.castrolabs.kbsupernova.core.iptv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

class ResponseTooLargeException(limit: Long) : IOException("La respuesta supera el límite de $limit bytes")
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/** Descargas acotadas: tiempo de espera, tamaño máximo y sólo http/https. */
object SafeHttp {
    const val USER_AGENT = "KBSupernovaTV/0.1 (Android TV; Castro Labs)"

    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Descarga texto con un límite estricto de bytes (descomprime .gz si corresponde). */
    suspend fun downloadText(client: OkHttpClient, url: String, maxBytes: Long): String =
        String(downloadBytes(client, url, maxBytes), Charsets.UTF_8)

    suspend fun downloadBytes(client: OkHttpClient, url: String, maxBytes: Long): ByteArray =
        withContext(Dispatchers.IO) {
            require(UrlValidator.isValidHttpUrl(url)) { "URL inválida: $url" }
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpStatusException(response.code)
                val body = response.body
                val declared = body.contentLength()
                if (declared > maxBytes) throw ResponseTooLargeException(maxBytes)
                val raw = body.byteStream()
                val gz = url.substringBefore('?').endsWith(".gz", ignoreCase = true)
                val input = if (gz) GZIPInputStream(raw) else raw
                input.use { readLimited(it, maxBytes) }
            }
        }

    fun readLimited(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
