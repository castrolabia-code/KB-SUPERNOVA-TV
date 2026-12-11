package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory

/**
 * Convierte una lista M3U importada por el usuario en canales propios de esa lista.
 * Se respeta el orden de la lista; se descartan URLs repetidas y contenido para adultos.
 * La clave es estable entre actualizaciones de la misma lista (favoritos e historial).
 */
object UserPlaylistBuilder {
    private val ADULT = Regex("(?i)\\b(xxx|adult[oa]?s?|porn\\w*|\\+18|18\\+)\\b")

    data class Result(val channels: List<Channel>, val skippedAdult: Int, val skippedDuplicates: Int)

    fun build(listId: Long, playlist: ParsedPlaylist, maxChannels: Int = 5_000): Result {
        val seenUrls = HashSet<String>()
        val seenKeys = HashMap<String, Int>()
        var adult = 0
        var dup = 0
        val out = ArrayList<Channel>()
        for (entry in playlist.entries) {
            if (out.size >= maxChannels) break
            val clean = ChannelNormalizer.cleanTitle(entry.title)
            val name = clean.name.ifBlank { entry.title.trim() }
            if (name.isBlank()) continue
            val group = entry.groupTitle
            val categories = ChannelCategory.parseGroupTitle(group)
            if (ChannelCategory.XXX in categories || ADULT.containsMatchIn(name) || (group != null && ADULT.containsMatchIn(group))) {
                adult++
                continue
            }
            if (!seenUrls.add(ChannelNormalizer.comparableUrl(entry.url))) {
                dup++
                continue
            }
            val base = ChannelNormalizer.comparableName(name).ifBlank { "canal" }
            val n = seenKeys.merge(base, 1, Int::plus)!!
            val key = "user:$listId:" + if (n == 1) base else "$base#$n"
            out += Channel(
                key = key,
                tvgId = entry.tvgId,
                name = name,
                logoUrl = entry.tvgLogo?.takeIf { UrlValidator.isValidHttpUrl(it) },
                streamUrl = entry.url,
                countryCode = ChannelNormalizer.countryFromTvgId(entry.tvgId),
                categories = categories,
                quality = clean.quality,
                labels = clean.labels,
                httpReferrer = entry.httpReferrer,
                httpUserAgent = entry.httpUserAgent,
                number = out.size + 1,
                userListId = listId,
                group = group,
            )
        }
        return Result(out, adult, dup)
    }
}
