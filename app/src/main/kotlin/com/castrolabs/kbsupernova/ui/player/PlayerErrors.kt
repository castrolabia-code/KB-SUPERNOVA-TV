package com.castrolabs.kbsupernova.ui.player

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.castrolabs.kbsupernova.core.iptv.StreamProbe
import com.castrolabs.kbsupernova.core.model.ChannelStatus

data class PlaybackErrorInfo(
    val status: ChannelStatus,
    val title: String,
    val message: String,
    /** Si tiene sentido reintentar automáticamente (errores transitorios de red). */
    val retryable: Boolean,
)

/** Traduce errores de Media3 a mensajes comprensibles y a un estado de diagnóstico. */
object PlayerErrorMapper {

    fun map(error: PlaybackException): PlaybackErrorInfo {
        httpCode(error)?.let { code -> return fromHttp(code) }
        return fromErrorCode(error.errorCode)
    }

    fun fromHttp(code: Int): PlaybackErrorInfo {
        val (status, detail) = StreamProbe.httpFailure(code) ?: (ChannelStatus.UNREACHABLE to "HTTP $code")
        return when (status) {
            ChannelStatus.GEO_BLOCKED -> PlaybackErrorInfo(status, "No disponible en tu región",
                "La señal restringe el acceso por ubicación ($detail).", retryable = false)
            ChannelStatus.AUTH_REQUIRED -> PlaybackErrorInfo(status, "Acceso restringido",
                "El canal requiere autenticación o bloquea reproductores externos ($detail).", retryable = false)
            else -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "Señal no disponible",
                "El servidor del canal no respondió correctamente ($detail).", retryable = code >= 500)
        }
    }

    fun fromErrorCode(code: Int): PlaybackErrorInfo = when (code) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "Problema de conexión",
            "No se pudo conectar con la transmisión. Verificá tu conexión a Internet o probá más tarde.", retryable = true)

        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ->
            PlaybackErrorInfo(ChannelStatus.PENDING, "Resincronizando", "Volviendo al punto en vivo…", retryable = true)

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "Señal no encontrada", "La transmisión ya no está en la dirección conocida.", retryable = false)

        PlaybackException.ERROR_CODE_IO_NO_PERMISSION, PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
            PlaybackErrorInfo(ChannelStatus.AUTH_REQUIRED, "Acceso restringido", "La transmisión no permite el acceso.", retryable = false)

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        -> PlaybackErrorInfo(ChannelStatus.UNSUPPORTED, "Formato no compatible",
            "Este televisor no puede reproducir el formato de esta señal.", retryable = false)

        in 6000..6999 -> PlaybackErrorInfo(ChannelStatus.UNSUPPORTED, "Contenido protegido",
            "La señal usa protección DRM no compatible con esta aplicación.", retryable = false)

        else -> PlaybackErrorInfo(ChannelStatus.UNREACHABLE, "No se pudo reproducir",
            "Ocurrió un error inesperado al reproducir el canal (código $code).", retryable = true)
    }

    private fun httpCode(error: Throwable): Int? {
        var t: Throwable? = error
        while (t != null) {
            if (t is HttpDataSource.InvalidResponseCodeException) return t.responseCode
            t = t.cause
        }
        return null
    }
}

/** Política de reintentos limitados con espera creciente. */
class RetryPolicy(private val maxRetries: Int = 3, private val baseDelayMillis: Long = 2_000) {
    var attempts = 0
        private set

    /** Devuelve la espera antes del próximo intento, o null si se agotaron. */
    fun next(): Long? {
        if (attempts >= maxRetries) return null
        val delay = baseDelayMillis shl attempts
        attempts++
        return delay
    }

    fun reset() {
        attempts = 0
    }
}
