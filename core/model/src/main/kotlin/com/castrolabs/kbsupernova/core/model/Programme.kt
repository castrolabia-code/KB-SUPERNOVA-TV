package com.castrolabs.kbsupernova.core.model

/** Programa de la guía EPG (XMLTV). Tiempos en milisegundos epoch UTC. */
data class Programme(
    val channelId: String,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val description: String? = null,
) {
    fun isAiring(now: Long): Boolean = now in startMillis until endMillis

    /** Progreso 0..1, sólo válido si el programa está en emisión. */
    fun progress(now: Long): Float {
        val total = endMillis - startMillis
        if (total <= 0) return 0f
        return ((now - startMillis).toFloat() / total).coerceIn(0f, 1f)
    }
}

data class NowNext(val now: Programme?, val next: Programme?)
