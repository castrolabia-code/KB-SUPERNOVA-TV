package com.castrolabs.kbsupernova.core.iptv

data class HlsVariant(val uri: String, val bandwidth: Long?, val codecs: List<String>, val resolution: String?)

/** Utilidades mínimas para leer listas HLS durante el diagnóstico. */
object HlsPlaylist {
    private val ATTR = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

    fun parseVariants(master: String): List<HlsVariant> {
        val lines = master.lines().map { it.trim() }
        val result = ArrayList<HlsVariant>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val attrs = ATTR.findAll(line.substringAfter(':')).associate {
                    it.groupValues[1] to it.groupValues[2].trim('"')
                }
                var j = i + 1
                while (j < lines.size && (lines[j].isEmpty() || lines[j].startsWith("#"))) j++
                if (j < lines.size) {
                    result += HlsVariant(
                        uri = lines[j],
                        bandwidth = attrs["BANDWIDTH"]?.toLongOrNull(),
                        codecs = attrs["CODECS"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
                        resolution = attrs["RESOLUTION"],
                    )
                }
                i = j
            }
            i++
        }
        return result
    }

    /** El último segmento es el más reciente en una lista en vivo (menos probable que haya expirado). */
    fun lastSegmentUri(media: String): String? {
        val lines = media.lines().map { it.trim() }
        var last: String? = null
        var expectUri = false
        for (line in lines) {
            when {
                line.startsWith("#EXTINF") -> expectUri = true
                line.isEmpty() || line.startsWith("#") -> Unit
                expectUri -> {
                    last = line
                    expectUri = false
                }
            }
        }
        return last
    }

    /** FairPlay / SAMPLE-AES con claves propietarias no son compatibles. AES-128 sí lo es. */
    fun hasUnsupportedDrm(media: String): Boolean = media.lines().any { line ->
        line.startsWith("#EXT-X-KEY") || line.startsWith("#EXT-X-SESSION-KEY")
    } && media.lines().filter { it.startsWith("#EXT-X-KEY") || it.startsWith("#EXT-X-SESSION-KEY") }.any { line ->
        val method = Regex("""METHOD=([A-Z0-9-]+)""").find(line)?.groupValues?.get(1)
        method != null && method != "NONE" && method != "AES-128"
    }
}
