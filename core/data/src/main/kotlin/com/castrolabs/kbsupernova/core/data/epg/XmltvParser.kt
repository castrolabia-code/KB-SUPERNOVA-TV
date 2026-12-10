package com.castrolabs.kbsupernova.core.data.epg

import android.util.Xml
import com.castrolabs.kbsupernova.core.model.Programme
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Lector XMLTV en streaming (no carga el archivo completo en memoria).
 * Sólo conserva programas de canales conocidos dentro de la ventana [windowStart, windowEnd).
 * El id de canal se normaliza como el tvg-id base: minúsculas y sin "@señal".
 */
class XmltvParser(
    private val maxProgrammes: Int = 150_000,
) {
    fun parse(
        input: InputStream,
        wantedChannelIds: Set<String>,
        windowStart: Long,
        windowEnd: Long,
        onBatch: (List<Programme>) -> Unit,
    ): Int {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        val batch = ArrayList<Programme>(1000)
        var count = 0

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && count < maxProgrammes) {
            if (event == XmlPullParser.START_TAG && parser.name == "programme") {
                val channel = normalizeId(parser.getAttributeValue(null, "channel"))
                val start = parseTime(parser.getAttributeValue(null, "start"))
                val stop = parseTime(parser.getAttributeValue(null, "stop"))
                var title: String? = null
                var desc: String? = null
                val depth = parser.depth
                while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
                    if (parser.eventType == XmlPullParser.END_DOCUMENT) break
                    if (parser.eventType == XmlPullParser.START_TAG) {
                        when (parser.name) {
                            "title" -> if (title == null) title = parser.nextText().trim()
                            "desc" -> if (desc == null) desc = parser.nextText().trim().take(500)
                        }
                    }
                }
                if (channel != null && channel in wantedChannelIds && start != null && stop != null &&
                    stop > start && stop > windowStart && start < windowEnd && !title.isNullOrBlank()
                ) {
                    batch += Programme(channel, title.take(200), start, stop, desc?.takeIf { it.isNotEmpty() })
                    count++
                    if (batch.size >= 1000) {
                        onBatch(ArrayList(batch))
                        batch.clear()
                    }
                }
            }
            event = parser.next()
        }
        if (batch.isNotEmpty()) onBatch(batch)
        return count
    }

    companion object {
        fun normalizeId(id: String?): String? = id?.substringBefore('@')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

        /** Formato XMLTV: "20261209200000 +0000" (el desplazamiento es opcional; por defecto UTC). */
        fun parseTime(value: String?): Long? {
            if (value.isNullOrBlank()) return null
            val v = value.trim()
            val withOffset = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
            withOffset.parse(v, ParsePosition(0))?.let { return it.time }
            val utc = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            return utc.parse(v.take(14), ParsePosition(0))?.time
        }
    }
}
