package com.castrolabs.kbsupernova.core.model

/**
 * Categorías reales de iptv-org (https://iptv-org.github.io/api/categories.json).
 * No se inventan etiquetas: un canal sólo pertenece a una categoría si la fuente lo declara.
 */
enum class ChannelCategory(val iptvId: String, val displayName: String) {
    GENERAL("general", "General"),
    NEWS("news", "Noticias"),
    SPORTS("sports", "Deportes"),
    MUSIC("music", "Música"),
    ENTERTAINMENT("entertainment", "Entretenimiento"),
    KIDS("kids", "Infantiles"),
    DOCUMENTARY("documentary", "Documentales"),
    ANIMATION("animation", "Animación"),
    AUTO("auto", "Autos"),
    BUSINESS("business", "Negocios"),
    CLASSIC("classic", "Clásicos"),
    COMEDY("comedy", "Comedia"),
    COOKING("cooking", "Cocina"),
    CULTURE("culture", "Cultura"),
    EDUCATION("education", "Educación"),
    FAMILY("family", "Familia"),
    INTERACTIVE("interactive", "Interactivo"),
    LEGISLATIVE("legislative", "Legislativos"),
    LIFESTYLE("lifestyle", "Estilo de vida"),
    MOVIES("movies", "Cine"),
    OUTDOOR("outdoor", "Aire libre"),
    PUBLIC("public", "Públicos"),
    RELAX("relax", "Relax"),
    RELIGIOUS("religious", "Religiosos"),
    SCIENCE("science", "Ciencia"),
    SERIES("series", "Series"),
    SHOP("shop", "Compras"),
    TRAVEL("travel", "Viajes"),
    WEATHER("weather", "Clima"),
    XXX("xxx", "Adultos");

    companion object {
        private val byId = entries.associateBy { it.iptvId }

        /** Convierte el valor de group-title ("News;Sports") en categorías conocidas. */
        fun parseGroupTitle(groupTitle: String?): Set<ChannelCategory> {
            if (groupTitle.isNullOrBlank()) return emptySet()
            return groupTitle.split(';')
                .mapNotNull { byId[it.trim().lowercase()] }
                .toSet()
        }

        fun fromId(id: String): ChannelCategory? = byId[id.lowercase()]
    }
}
