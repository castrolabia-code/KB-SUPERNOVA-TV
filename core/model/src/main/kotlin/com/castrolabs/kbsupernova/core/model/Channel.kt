package com.castrolabs.kbsupernova.core.model

/**
 * Canal del catálogo. [key] es un identificador estable usado por favoritos e historial:
 * se conserva entre actualizaciones aunque cambie la URL de la transmisión.
 */
data class Channel(
    val key: String,
    val tvgId: String?,
    val name: String,
    val logoUrl: String?,
    val streamUrl: String,
    val alternateUrls: List<String> = emptyList(),
    val countryCode: String?,
    val categories: Set<ChannelCategory> = emptySet(),
    val inArgentinaList: Boolean = false,
    val quality: String? = null,
    val labels: Set<StreamLabel> = emptySet(),
    val httpReferrer: String? = null,
    val httpUserAgent: String? = null,
    val number: Int = 0,
    val status: ChannelStatus = ChannelStatus.PENDING,
    val verification: VerificationLevel = VerificationLevel.NONE,
    val lastCheckedAt: Long? = null,
    val lastCheckDetail: String? = null,
    /** Señal oficial curada (ver OfficialChannels): se muestra en "Canales de aire". */
    val official: Boolean = false,
    /** Id de la lista IPTV importada por el usuario, o null si viene del catálogo público. */
    val userListId: Long? = null,
    /** Grupo declarado por la lista del usuario (group-title), sólo para listas importadas. */
    val group: String? = null,
)

/** Etiquetas que iptv-org agrega al título del canal, p. ej. "[Geo-blocked]". */
enum class StreamLabel(val raw: String) {
    NOT_24_7("Not 24/7"),
    GEO_BLOCKED("Geo-blocked");

    companion object {
        fun fromRaw(value: String): StreamLabel? =
            entries.firstOrNull { it.raw.equals(value.trim(), ignoreCase = true) }
    }
}

/**
 * Algunas señales oficiales sólo se publican en vivo en el canal de YouTube del propio
 * canal. Se guardan como "youtube:channel/UC…" y se reproducen con el reproductor
 * insertado oficial de YouTube (nunca se extrae el video).
 */
object YouTubeSource {
    private const val PREFIX = "youtube:channel/"
    private val ID = Regex("^UC[\\w-]{22}$")

    fun url(channelId: String): String {
        require(ID.matches(channelId)) { "ID de canal de YouTube inválido" }
        return PREFIX + channelId
    }

    fun channelId(url: String?): String? =
        url?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.takeIf { ID.matches(it) }

    fun isYouTube(url: String?): Boolean = channelId(url) != null

    fun watchUrl(channelId: String) = "https://www.youtube.com/channel/$channelId/live"
}
