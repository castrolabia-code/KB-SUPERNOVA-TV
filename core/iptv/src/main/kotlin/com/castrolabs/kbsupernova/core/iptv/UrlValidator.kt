package com.castrolabs.kbsupernova.core.iptv

import java.net.URI

object UrlValidator {
    private const val MAX_URL_LENGTH = 2_048

    fun isValidHttpUrl(value: String?): Boolean {
        if (value.isNullOrBlank() || value.length > MAX_URL_LENGTH) return false
        if (value.any { it.isWhitespace() || it.code < 0x20 }) return false
        return try {
            val uri = URI(value)
            val scheme = uri.scheme?.lowercase()
            (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun hostOf(value: String): String? = try {
        URI(value).host?.lowercase()
    } catch (_: Exception) {
        null
    }

    /** true si la URL apunta a una dirección IP literal (IPv4 o IPv6) en lugar de un dominio. */
    fun isIpHost(value: String): Boolean {
        val host = hostOf(value)?.trim('[', ']') ?: return false
        return IPV4.matches(host) || (host.contains(':') && host.all { it.isLetterOrDigit() || it == ':' || it == '.' })
    }

    private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
}
