package com.castrolabs.kbsupernova.core.iptv

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class M3uParserTest {

    private val sample = """
        #EXTM3U x-tvg-url="https://epg.example.org/guide.xml.gz"
        #EXTINF:-1 tvg-id="A24.ar@SD" tvg-logo="https://i.imgur.com/LnXQkIU.png" group-title="News",A24 (1080p)
        http://138.59.227.20:8000/play/a05u/index.m3u8
        #EXTINF:-1 tvg-id="AlternaTV.ar@SD" tvg-logo="https://tv.alterna.ar/alternatv.png" group-title="Culture;Documentary;Music",AlternaTV (720p) [Not 24/7]
        https://tv.alterna.ar/web/live.m3u8
        #EXTINF:-1 tvg-id="Canal3Arroyito.ar@SD" tvg-logo="https://i.imgur.com/FHVdMwg.jpeg" http-referrer="https://canal3.cespalarroyito.coop/" group-title="General",Canal 3 Arroyito (1080p)
        #EXTVLCOPT:http-referrer=https://canal3.cespalarroyito.coop/
        #EXTVLCOPT:http-user-agent=Mozilla/5.0 Test
        https://envivo.cespalarroyito.coop/live/Canal3Arroyito.m3u8
        #EXTINF:-1 tvg-id="Comma.ar@SD" group-title="News",Noticias, Ahora
        https://example.com/comma.m3u8
    """.trimIndent()

    @Test
    fun parsesEntriesAttributesAndHeaders() {
        val result = M3uParser().parse(sample)
        assertThat(result.entries).hasSize(4)
        assertThat(result.epgUrls).containsExactly("https://epg.example.org/guide.xml.gz")

        val a24 = result.entries[0]
        assertThat(a24.tvgId).isEqualTo("A24.ar@SD")
        assertThat(a24.groupTitle).isEqualTo("News")
        assertThat(a24.title).isEqualTo("A24 (1080p)")
        assertThat(a24.url).isEqualTo("http://138.59.227.20:8000/play/a05u/index.m3u8")

        val arroyito = result.entries[2]
        assertThat(arroyito.httpReferrer).isEqualTo("https://canal3.cespalarroyito.coop/")
        assertThat(arroyito.httpUserAgent).isEqualTo("Mozilla/5.0 Test")
    }

    @Test
    fun titleKeepsCommasAfterSeparator() {
        val result = M3uParser().parse(sample)
        assertThat(result.entries[3].title).isEqualTo("Noticias, Ahora")
    }

    @Test
    fun skipsInvalidUrlsAndOrphanLines() {
        val text = """
            #EXTM3U
            https://orphan.example.com/no-extinf.m3u8
            #EXTINF:-1 tvg-id="X.ar",Bad
            ftp://example.com/stream
            #EXTINF:-1 tvg-id="Y.ar",Js
            javascript:alert(1)
            #EXTINF:-1 tvg-id="Z.ar",Good
            https://ok.example.com/live.m3u8
        """.trimIndent()
        val result = M3uParser().parse(text)
        assertThat(result.entries.map { it.title }).containsExactly("Good")
        assertThat(result.skippedLines).isEqualTo(3)
    }

    @Test
    fun enforcesEntryAndLineLimits() {
        val many = buildString {
            appendLine("#EXTM3U")
            repeat(50) {
                appendLine("#EXTINF:-1 tvg-id=\"C$it.ar\",Canal $it")
                appendLine("https://example.com/$it.m3u8")
            }
            appendLine("#EXTINF:-1,Long")
            appendLine("https://example.com/" + "a".repeat(10_000))
        }
        assertThat(M3uParser(maxEntries = 10).parse(many).entries).hasSize(10)
        assertThat(M3uParser().parse(many).entries).hasSize(50)
    }

    @Test
    fun handlesBomAndWindowsLineEndings() {
        val text = "﻿#EXTM3U\r\n#EXTINF:-1 tvg-id=\"A.ar\",Canal A\r\nhttps://a.example.com/x.m3u8\r\n"
        val result = M3uParser().parse(text)
        assertThat(result.entries).hasSize(1)
        assertThat(result.entries[0].url).isEqualTo("https://a.example.com/x.m3u8")
    }
}
