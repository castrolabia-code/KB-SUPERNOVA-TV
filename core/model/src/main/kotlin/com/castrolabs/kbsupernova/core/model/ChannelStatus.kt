package com.castrolabs.kbsupernova.core.model

/** Estados de diagnóstico exigidos por la especificación. */
enum class ChannelStatus(val label: String) {
    PLAYABLE("Disponible y reproducible"),
    PENDING("Disponible, pendiente de prueba"),
    GEO_BLOCKED("Con restricción geográfica"),
    AUTH_REQUIRED("Requiere autenticación"),
    UNREACHABLE("Temporalmente inaccesible"),
    UNSUPPORTED("No compatible");
}

/**
 * Qué tan profunda fue la verificación. Una respuesta HTTP 200 sobre la lista ([MANIFEST])
 * no implica reproducción: sólo [SEGMENTS] (segmentos multimedia descargables y códecs
 * compatibles) o [PLAYBACK] (el reproductor mostró imagen) permiten el estado PLAYABLE.
 */
enum class VerificationLevel(val label: String) {
    NONE("Sin verificar"),
    MANIFEST("Lista accesible"),
    SEGMENTS("Segmentos verificados"),
    PLAYBACK("Reproducción confirmada");
}
