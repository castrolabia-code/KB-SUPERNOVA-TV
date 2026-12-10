package com.castrolabs.kbsupernova.core.iptv

import java.io.BufferedReader
import java.io.Reader

/** Entrada cruda de una lista M3U/M3U8 extendida. */
data class PlaylistEntry(
    val title: String,
    val url: String,
    val attributes: Map<String, String>,
    val httpReferrer: String?,
    val httpUserAgent: String?,
) {
    val tvgId: String? get() = attributes["tvg-id"]?.takeIf { it.isNotBlank() }
    val tvgLogo: String? get() = attributes["tvg-logo"]?.takeIf { it.isNotBlank() }
    val groupTitle: String? get() = attributes["group-title"]?.takeIf { it.isNotBlank() }
}

data class ParsedPlaylist(
    val entries: List<PlaylistEntry>,
    val epgUrls: List<String>,
    val skippedLines: Int,
)

/**
 * Parser tolerante y acotado de listas M3U extendidas (formato usado por iptv-org).
 *
 * Medidas de seguridad sobre contenido remoto:
 *  - descarta líneas más largas que [maxLineLength];
 *  - corta al alcanzar [maxEntries];
 *  - sólo acepta URLs http/https válidas (ver [UrlValidator]).
 */
class M3uParser(
    private val maxEntries: Int = 60_000,
    private val maxLineLength: Int = 8_192,
) {

    fun parse(text: String): ParsedPlaylist = parse(text.reader())

    fun parse(reader: Reader): ParsedPlaylist {
        val entries = ArrayList<PlaylistEntry>()
        val epgUrls = LinkedHashSet<String>()
        var skipped = 0
        var pendingInfo: String? = null
        var referrer: String? = null
        var userAgent: String? = null

        val buffered = if (reader is BufferedReader) reader else BufferedReader(reader)
        buffered.useLines { lines ->
            for (raw in lines) {
                if (entries.size >= maxEntries) break
                if (raw.length > maxLineLength) {
                    skipped++
                    continue
                }
                val line = raw.trim().removePrefix("﻿")
                when {
                    line.isEmpty() -> Unit
                    line.startsWith("#EXTM3U") -> {
                        val attrs = parseAttributes(line)
                        listOfNotNull(attrs["x-tvg-url"], attrs["url-tvg"])
                            .flatMap { it.split(',') }
                            .map { it.trim() }
                            .filter { UrlValidator.isValidHttpUrl(it) }
                            .forEach { epgUrls += it }
                    }
                    line.startsWith("#EXTINF") -> {
                        pendingInfo = line
                        referrer = null
                        userAgent = null
                    }
                    line.startsWith("#EXTVLCOPT:") -> {
                        val opt = line.removePrefix("#EXTVLCOPT:")
                        val sep = opt.indexOf('=')
                        if (sep > 0) {
                            val k = opt.substring(0, sep).trim().lowercase()
                            val v = opt.substring(sep + 1).trim()
                            when (k) {
                                "http-referrer" -> referrer = v
                                "http-user-agent" -> userAgent = v
                            }
                        }
                    }
                    line.startsWith("#") -> Unit // otras directivas se ignoran
                    else -> {
                        val info = pendingInfo
                        pendingInfo = null
                        if (info == null || !UrlValidator.isValidHttpUrl(line)) {
                            skipped++
                        } else {
                            val attrs = parseAttributes(info)
                            entries += PlaylistEntry(
                                title = parseTitle(info),
                                url = line,
                                attributes = attrs,
                                httpReferrer = referrer ?: attrs["http-referrer"]?.takeIf { it.isNotBlank() },
                                httpUserAgent = userAgent ?: attrs["http-user-agent"]?.takeIf { it.isNotBlank() },
                            )
                        }
                    }
                }
            }
        }
        return ParsedPlaylist(entries, epgUrls.toList(), skipped)
    }

    companion object {
        private val ATTR_REGEX = Regex("""([A-Za-z0-9_-]+)="([^"]*)"""")

        internal fun parseAttributes(line: String): Map<String, String> {
            // Los atributos están entre "#EXTINF:-1" y la coma que precede al título.
            val head = titleSeparatorIndex(line).let { if (it >= 0) line.substring(0, it) else line }
            return ATTR_REGEX.findAll(head).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        }

        internal fun parseTitle(line: String): String {
            val idx = titleSeparatorIndex(line)
            return if (idx >= 0) line.substring(idx + 1).trim() else ""
        }

        /** Primera coma que no está dentro de comillas. */
        private fun titleSeparatorIndex(line: String): Int {
            var inQuotes = false
            for (i in line.indices) {
                when (line[i]) {
                    '"' -> inQuotes = !inQuotes
                    ',' -> if (!inQuotes) return i
                }
            }
            return -1
        }
    }
}
