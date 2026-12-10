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
