package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.YouTubeSource

/**
 * Señal oficial publicada por el propio canal: su sitio/CDN o su canal verificado de YouTube.
 *
 * @property sources en orden de preferencia: primero la señal HLS oficial (si existe) y luego
 * la transmisión en vivo del canal oficial de YouTube como respaldo.
 */
data class OfficialChannel(
    val tvgId: String,
    val name: String,
    val logoAsset: String,
    val categories: Set<ChannelCategory>,
    val sources: List<String>,
    val referrer: String? = null,
    val userAgent: String? = null,
    val note: String,
)

/**
 * Canales de aire y de noticias de Argentina con fuentes oficiales, revisadas a mano
 * (diciembre de 2026). No se usan retransmisiones de terceros: si un canal no publica una
 * señal propia, se usa la transmisión en vivo de su canal oficial de YouTube.
 */
object OfficialChannels {
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    private val GENERAL = setOf(ChannelCategory.GENERAL, ChannelCategory.ENTERTAINMENT)
    private val NEWS = setOf(ChannelCategory.NEWS)

    /** Orden del dial porteño: 2, 7, 9, 11, 13; luego las señales de noticias. */
    val ALL: List<OfficialChannel> = listOf(
        OfficialChannel(
            tvgId = "AmericaTV.ar", name = "América TV", logoAsset = "america",
            categories = GENERAL,
            sources = listOf(
                "https://prepublish.f.qaotic.net/a07/americahls-100056/playlist_720p.m3u8",
                YouTubeSource.url("UC6NVDkuzY2exMOVFw4i9oHw"),
            ),
            userAgent = MOBILE_UA,
            note = "Señal oficial (CDN de América) · respaldo: YouTube @americaenvivo",
        ),
        OfficialChannel(
            tvgId = "TelevisionPublica.ar", name = "TV Pública", logoAsset = "tvpublica",
            categories = GENERAL,
            sources = listOf(YouTubeSource.url("UCs231K71Bnu5295_x0MB5Pg")),
            note = "En vivo en YouTube @CanalSieteOk",
        ),
        OfficialChannel(
            tvgId = "ElNueve.ar", name = "El Nueve", logoAsset = "elnueve",
            categories = GENERAL,
            sources = listOf(YouTubeSource.url("UCUT4NmGqjrVpKf2JyiS_bbA")),
            note = "En vivo en YouTube @elnueve (canal oficial)",
        ),
        OfficialChannel(
            tvgId = "TelefeNoticias.ar", name = "Telefe Noticias", logoAsset = "telefe",
            categories = NEWS,
            sources = listOf(YouTubeSource.url("UChxGASjdNEYHhVKpl667Huw")),
            note = "Señal 24 h de Telefe Noticias en YouTube @Telefenoticias",
        ),
        OfficialChannel(
            tvgId = "ElTrece.ar", name = "El Trece", logoAsset = "eltrece",
            categories = GENERAL,
            sources = listOf(
                YouTubeSource.url("UC0DM_mHV2u6dj8ig51GkQwg"),
                "https://livetrx01.vodgc.net/eltrecetv/index.m3u8",
            ),
            referrer = "https://vodgc.net",
            note = "En vivo en YouTube @eltrece (verificado) · alternativa: señal HLS del CDN de Artear (sin verificar)",
        ),
        OfficialChannel(
            tvgId = "C5N.ar", name = "C5N", logoAsset = "c5n",
            categories = NEWS,
            sources = listOf(YouTubeSource.url("UCFgk2Q2mVO1BklRQhSv6p0w")),
            note = "En vivo 24 h en YouTube @c5n",
        ),
        OfficialChannel(
            tvgId = "TN.ar", name = "TN", logoAsset = "tn",
            categories = NEWS,
            sources = listOf(YouTubeSource.url("UCj6PcyLvpnIRT_2W_mwa9Aw")),
            note = "En vivo 24 h en YouTube @todonoticias",
        ),
        OfficialChannel(
            tvgId = "A24.ar", name = "A24", logoAsset = "a24",
            categories = NEWS,
            sources = listOf(YouTubeSource.url("UCR9120YBAqMfntqgRTKmkjQ")),
            note = "En vivo 24 h en YouTube @A24com",
        ),
        OfficialChannel(
            tvgId = "Canal26.ar", name = "Canal 26", logoAsset = "canal26",
            categories = NEWS,
            sources = listOf("https://stream-gtlc.telecentro.net.ar/hls/canal26hls/main.m3u8"),
            note = "Señal oficial (CDN de Telecentro)",
        ),
    )

    /** Clave de catálogo de cada canal oficial (misma regla que el resto del catálogo). */
    val keys: List<String> get() = ALL.map { ChannelNormalizer.channelKey(it.tvgId, it.name, "ar") }

    fun logoUri(asset: String) = "file:///android_asset/logos/$asset.png"
}

/**
 * Marcas de TV paga. En Argentina estas señales se distribuyen sólo por suscripción, así que
 * las copias que aparecen en listas públicas son retransmisiones sin autorización: se excluyen
 * (los nombres siguen visibles en el catálogo informativo "Señales premium").
 */
object PayTvFilter {
    private val BRANDS = Regex(
        "^(disney|cartoon ?network|cartoonito|discovery|amc|axn|hbo|cinemax|espn|tnt|fox sports|fx|warner|" +
            "sony (channel|movies)|universal (tv|channel|premiere|cinema|reality|comedy|crime)|studio universal|" +
            "nickelodeon|nick jr|dsports|directv sports|tyc sports|star channel|paramount network|comedy central|" +
            "e!|history|h2|a&e|lifetime|national geographic|nat geo|cinecanal|tcm|animal planet|tlc|food network|" +
            "hgtv|investigation discovery|id |film ?& ?arts|golden( plus| edge| premier)?|space|cinemundo|" +
            "telemundo internacional|telefe internacional|eurochannel|europa europa|el gourmet|dhe|quiero|" +
            "isat|tooncast|gloob|baby ?tv|dreamworks|lifetime|f1 ?tv|nba ?tv|win sports\\+|fox (channel|life))(?![\\w])",
        RegexOption.IGNORE_CASE,
    )

    fun isPayTv(name: String): Boolean = BRANDS.containsMatchIn(name.trim())
}
