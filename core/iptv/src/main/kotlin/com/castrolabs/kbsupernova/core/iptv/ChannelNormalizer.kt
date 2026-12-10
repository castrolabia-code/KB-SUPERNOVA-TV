package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.StreamLabel
import java.text.Normalizer
import java.util.Locale

data class CleanTitle(val name: String, val quality: String?, val labels: Set<StreamLabel>)

object ChannelNormalizer {
    private val QUALITY_REGEX = Regex("""\((\d{3,4}[pi])\)""", RegexOption.IGNORE_CASE)
    private val LABEL_REGEX = Regex("""\[([^\]]+)]""")
    private val DIACRITICS = Regex("""\p{InCombiningDiacriticalMarks}+""")
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")

    /** "A24 (1080p) [Not 24/7]" -> name="A24", quality="1080p", labels={NOT_24_7}. */
    fun cleanTitle(title: String): CleanTitle {
        val quality = QUALITY_REGEX.find(title)?.groupValues?.get(1)?.lowercase()
        val labels = LABEL_REGEX.findAll(title).mapNotNull { StreamLabel.fromRaw(it.groupValues[1]) }.toSet()
        val name = title
            .replace(QUALITY_REGEX, "")
            .replace(LABEL_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return CleanTitle(name.ifEmpty { title.trim() }, quality, labels)
    }

    /** Nombre comparable: minúsculas, sin acentos ni signos. "Canal 9 Río Cuarto" -> "canal9riocuarto". */
    fun comparableName(name: String): String {
        val decomposed = Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(DIACRITICS, "").replace(NON_ALNUM, "")
    }

    /** Código de país a partir de un tvg-id de iptv-org: "A24.ar@SD" -> "ar". */
    fun countryFromTvgId(tvgId: String?): String? {
        if (tvgId.isNullOrBlank()) return null
        val base = tvgId.substringBefore('@')
        val dot = base.lastIndexOf('.')
        if (dot < 0 || dot == base.length - 1) return null
        val code = base.substring(dot + 1).lowercase(Locale.ROOT)
        return code.takeIf { it.length == 2 && it.all { c -> c in 'a'..'z' } }
    }

    private val countryNameToCode: Map<String, String> by lazy {
        Locale.getISOCountries().associateBy { code ->
            comparableName(Locale("", code).getDisplayCountry(Locale.ENGLISH))
        }.mapValues { it.value.lowercase(Locale.ROOT) } + mapOf(
            "russia" to "ru", "southkorea" to "kr", "northkorea" to "kp", "unitedstates" to "us",
            "unitedkingdom" to "gb", "vietnam" to "vn", "turkey" to "tr", "iran" to "ir",
            "syria" to "sy", "laos" to "la", "bolivia" to "bo", "venezuela" to "ve",
            "czechrepublic" to "cz", "kosovo" to "xk", "taiwan" to "tw", "moldova" to "md",
        )
    }

    /** Nombre de país en inglés (group-title de index.country.m3u) -> código ISO. */
    fun countryFromName(name: String?): String? {
        if (name.isNullOrBlank()) return null
        return countryNameToCode[comparableName(name)]
    }

    /**
     * Clave estable de deduplicación. Si existe tvg-id se usa completo (incluye la señal/feed,
     * p. ej. "@SD" o "@Panregional", que son emisiones distintas). Si no, nombre normalizado + país.
     */
    fun channelKey(tvgId: String?, name: String, countryCode: String?): String =
        if (!tvgId.isNullOrBlank()) "id:" + tvgId.trim().lowercase(Locale.ROOT)
        else "name:" + comparableName(name) + "|" + (countryCode ?: "")

    /** URL comparable para detectar el mismo enlace escrito de formas distintas. */
    fun comparableUrl(url: String): String =
        url.trim().removeSuffix("/").replaceFirst(Regex("^https?://", RegexOption.IGNORE_CASE), "").lowercase(Locale.ROOT)
}
