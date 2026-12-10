package com.castrolabs.kbsupernova.core.iptv

/**
 * Fuentes públicas del proyecto iptv-org (https://github.com/iptv-org/iptv).
 * iptv-org sólo indexa enlaces públicos; el proyecto excluye enlaces bloqueados por
 * reclamos de titulares de derechos (blocklist) y contenido NSFW de las listas por defecto.
 */
enum class PlaylistSource(
    val id: String,
    val url: String,
    val displayName: String,
    /** Qué significa group-title en esta lista. */
    val groupMeaning: GroupMeaning,
    /** Prioridad para resolver nombres/logos al fusionar (menor = más prioritaria). */
    val priority: Int,
    val markArgentina: Boolean = false,
) {
    ARGENTINA(
        id = "ar",
        url = "https://iptv-org.github.io/iptv/countries/ar.m3u",
        displayName = "iptv-org · Argentina",
        groupMeaning = GroupMeaning.CATEGORY,
        priority = 0,
        markArgentina = true,
    ),
    LATAM(
        id = "latam",
        url = "https://iptv-org.github.io/iptv/regions/latam.m3u",
        displayName = "iptv-org · Latinoamérica",
        groupMeaning = GroupMeaning.CATEGORY,
        priority = 1,
    ),
    INTERNATIONAL_BY_COUNTRY(
        id = "index_country",
        url = "https://iptv-org.github.io/iptv/index.country.m3u",
        displayName = "iptv-org · Internacional (por país)",
        groupMeaning = GroupMeaning.COUNTRY,
        priority = 2,
    ),
    INTERNATIONAL_BY_CATEGORY(
        id = "index",
        url = "https://iptv-org.github.io/iptv/index.m3u",
        displayName = "iptv-org · Internacional (categorías)",
        groupMeaning = GroupMeaning.CATEGORY,
        priority = 3,
    );

    enum class GroupMeaning { CATEGORY, COUNTRY }
}
