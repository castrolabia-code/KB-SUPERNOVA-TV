package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.StreamLabel

/**
 * Combina varias listas en un catálogo deduplicado.
 *
 * Reglas:
 *  1. Un canal se identifica por [ChannelNormalizer.channelKey].
 *  2. La misma URL nunca se asigna a dos canales.
 *  3. Las categorías son la unión de las declaradas por las fuentes (sin inventar).
 *  4. La transmisión principal es la de mejor puntaje; el resto queda como alternativa.
 *  5. Se excluye contenido para adultos.
 *  6. Se excluyen señales de TV paga ([PayTvFilter]) y enlaces servidos desde una IP suelta
 *     (típicos de retransmisiones no autorizadas desde equipos de cabecera).
 *  7. Los [OfficialChannels] van primero, con su señal oficial como transmisión principal.
 */
data class BuildStats(val payTvExcluded: Int, val ipLinksExcluded: Int, val adultExcluded: Int)

class CatalogBuilder(
    private val maxAlternates: Int = 4,
    private val excludeAdult: Boolean = true,
    private val excludePayTv: Boolean = true,
    private val excludeIpHosts: Boolean = true,
    private val official: List<OfficialChannel> = OfficialChannels.ALL,
) {
    /** Estadísticas de la última llamada a [build] (para el informe y el registro). */
    var lastStats: BuildStats = BuildStats(0, 0, 0)
        private set

    private class Accumulator(val key: String, val tvgId: String?) {
        var name: String = ""
        var namePriority = Int.MAX_VALUE
        var logo: String? = null
        var logoPriority = Int.MAX_VALUE
        var country: String? = null
        val categories = LinkedHashSet<ChannelCategory>()
        var inArgentina = false
        var officialIndex: Int? = null
        val streams = ArrayList<StreamCandidate>()
    }

    private data class StreamCandidate(
        val url: String,
        val quality: String?,
        val labels: Set<StreamLabel>,
        val referrer: String?,
        val userAgent: String?,
        val priority: Int,
    ) {
        val score: Int
            get() {
                var s = 0
                if (priority < 0) return 100_000 - (priority + 1_000) // señal oficial: la primera listada gana
                if (StreamLabel.GEO_BLOCKED !in labels) s += 1000
                if (StreamLabel.NOT_24_7 !in labels) s += 500
                if (url.startsWith("https", ignoreCase = true)) s += 100
                s += (quality?.filter { it.isDigit() }?.toIntOrNull() ?: 0).coerceAtMost(1080) / 20
                s -= priority
                return s
            }
    }

    fun build(playlists: List<Pair<PlaylistSource, ParsedPlaylist>>): List<Channel> {
        val byKey = LinkedHashMap<String, Accumulator>()
        val urlOwner = HashMap<String, String>()
        val adultKeys = HashSet<String>()
        val payKeys = HashSet<String>()
        var ipLinks = 0

        official.forEachIndexed { index, o ->
            val key = ChannelNormalizer.channelKey(o.tvgId, o.name, "ar")
            val acc = Accumulator(key, o.tvgId).apply {
                name = o.name; namePriority = -1
                logo = OfficialChannels.logoUri(o.logoAsset); logoPriority = -1
                country = "ar"; inArgentina = true; officialIndex = index
                categories += o.categories
            }
            o.sources.forEachIndexed { i, url ->
                urlOwner[ChannelNormalizer.comparableUrl(url)] = key
                acc.streams += StreamCandidate(url, null, emptySet(), o.referrer, o.userAgent, priority = -1_000 + i)
            }
            byKey[key] = acc
        }

        for ((source, playlist) in playlists.sortedBy { it.first.priority }) {
            for (entry in playlist.entries) {
                val clean = ChannelNormalizer.cleanTitle(entry.title)
                if (clean.name.isBlank()) continue
                val categories = if (source.groupMeaning == PlaylistSource.GroupMeaning.CATEGORY)
                    ChannelCategory.parseGroupTitle(entry.groupTitle) else emptySet()

                val country = ChannelNormalizer.countryFromTvgId(entry.tvgId)
                    ?: (if (source.groupMeaning == PlaylistSource.GroupMeaning.COUNTRY)
                        ChannelNormalizer.countryFromName(entry.groupTitle) else null)
                    ?: (if (source.markArgentina) "ar" else null)

                val key = ChannelNormalizer.channelKey(entry.tvgId, clean.name, country)
                val isOfficial = byKey[key]?.officialIndex != null
                if (!isOfficial && excludePayTv && PayTvFilter.isPayTv(clean.name)) {
                    payKeys += key
                    continue
                }
                if (excludeIpHosts && UrlValidator.isIpHost(entry.url)) {
                    ipLinks++
                    continue
                }
                if (excludeAdult && ChannelCategory.XXX in categories) {
                    // Puede haber aparecido antes en una lista por país sin categoría: se excluye al final.
                    adultKeys += key
                    continue
                }
                val urlKey = ChannelNormalizer.comparableUrl(entry.url)
                val owner = urlOwner[urlKey]
                if (owner != null && owner != key) continue // URL ya usada por otro canal

                val acc = byKey.getOrPut(key) { Accumulator(key, entry.tvgId) }
                if (source.priority < acc.namePriority) {
                    acc.name = clean.name
                    acc.namePriority = source.priority
                }
                val logo = entry.tvgLogo?.takeIf { UrlValidator.isValidHttpUrl(it) }
                if (logo != null && source.priority < acc.logoPriority) {
                    acc.logo = logo
                    acc.logoPriority = source.priority
                }
                if (acc.country == null) acc.country = country
                acc.categories += categories
                acc.inArgentina = acc.inArgentina || source.markArgentina
                if (owner == null) {
                    urlOwner[urlKey] = key
                    acc.streams += StreamCandidate(
                        entry.url, clean.quality, clean.labels, entry.httpReferrer, entry.httpUserAgent, source.priority,
                    )
                }
            }
        }

        val channels = byKey.values
            .filter { it.streams.isNotEmpty() && it.key !in adultKeys && (it.officialIndex != null || it.key !in payKeys) }
            .map { acc ->
                val ordered = acc.streams.sortedByDescending { it.score }
                val best = ordered.first()
                Channel(
                    key = acc.key,
                    tvgId = acc.tvgId,
                    name = acc.name,
                    logoUrl = acc.logo,
                    streamUrl = best.url,
                    alternateUrls = ordered.drop(1).take(maxAlternates).map { it.url },
                    countryCode = acc.country,
                    categories = acc.categories.toSet(),
                    inArgentinaList = acc.inArgentina,
                    quality = best.quality,
                    labels = best.labels,
                    httpReferrer = best.referrer,
                    httpUserAgent = best.userAgent,
                    official = acc.officialIndex != null,
                ) to acc.officialIndex
            }
        lastStats = BuildStats(payKeys.size, ipLinks, adultKeys.size)

        // Numeración: primero los canales oficiales (orden del dial), luego Argentina y el resto por país y nombre.
        return channels
            .sortedWith(
                compareBy<Pair<Channel, Int?>> { it.second ?: Int.MAX_VALUE }
                    .thenComparator { a, b -> argentinaOrder.compare(a.first, b.first) },
            )
            .map { it.first }
            .mapIndexed { index, channel -> channel.copy(number = index + 1) }
    }

    private val argentinaOrder: Comparator<Channel> =
                compareByDescending<Channel> { it.inArgentinaList || it.countryCode == "ar" }
                    .thenBy { if (it.inArgentinaList || it.countryCode == "ar") "" else it.countryCode ?: "zz" }
                    .thenBy { ChannelNormalizer.comparableName(it.name) }
}
