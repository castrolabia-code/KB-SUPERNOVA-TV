package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import com.castrolabs.kbsupernova.core.model.YouTubeSource
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Test

class OfficialChannelsTest {
    private fun parse(text: String) = M3uParser().parse(text)

    @Test
    fun officialChannelsComeFirstInDialOrderWithBundledLogos() {
        val list = parse(
            "#EXTM3U\n" +
                "#EXTINF:-1 tvg-id=\"Zeta.ar\" group-title=\"General\",Zeta\nhttps://z.example.com/z.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"C5N.ar\" tvg-logo=\"https://x.example/c5n.png\" group-title=\"News\",C5N\nhttps://c5n.example.com/live.m3u8\n",
        )
        val channels = CatalogBuilder().build(listOf(PlaylistSource.ARGENTINA to list))
        val official = channels.filter { it.official }
        assertThat(official.map { it.name }).containsExactlyElementsIn(OfficialChannels.ALL.map { it.name }).inOrder()
        assertThat(official.map { it.number }).isEqualTo((1..OfficialChannels.ALL.size).toList())
        assertThat(official.all { it.logoUrl!!.startsWith("file:///android_asset/logos/") }).isTrue()
        // La señal oficial curada es la principal; la de la lista pública queda como alternativa.
        val c5n = official.single { it.name == "C5N" }
        assertThat(YouTubeSource.isYouTube(c5n.streamUrl)).isTrue()
        assertThat(c5n.alternateUrls).contains("https://c5n.example.com/live.m3u8")
        assertThat(channels.last().name).isEqualTo("Zeta")
        // Con varias señales oficiales, la primera listada es la principal (América: HLS antes que YouTube).
        val america = official.single { it.name == "América TV" }
        assertThat(america.streamUrl).isEqualTo(OfficialChannels.ALL.first { it.name == "América TV" }.sources[0])
        assertThat(YouTubeSource.isYouTube(america.alternateUrls.first())).isTrue()
    }

    @Test
    fun payTvAndBareIpLinksAreExcluded() {
        val list = parse(
            "#EXTM3U\n" +
                "#EXTINF:-1 tvg-id=\"ESPN.ar\" group-title=\"Sports\",ESPN 2\nhttps://cdn.example.com/espn.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"DisneyChannel.ar\" group-title=\"Kids\",Disney Channel\nhttps://cdn.example.com/disney.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"Local.ar\" group-title=\"General\",Canal Local\nhttp://190.2.3.4:8000/play/a01/index.m3u8\n" +
                "#EXTINF:-1 tvg-id=\"Bueno.ar\" group-title=\"General\",Canal Bueno\nhttps://bueno.example.com/live.m3u8\n",
        )
        val builder = CatalogBuilder(official = emptyList())
        val channels = builder.build(listOf(PlaylistSource.ARGENTINA to list))
        assertThat(channels.map { it.name }).containsExactly("Canal Bueno")
        assertThat(builder.lastStats.payTvExcluded).isEqualTo(2)
        assertThat(builder.lastStats.ipLinksExcluded).isEqualTo(1)
    }

    @Test
    fun payTvFilterDoesNotCatchFreeChannels() {
        assertThat(PayTvFilter.isPayTv("HBO Max")).isTrue()
        assertThat(PayTvFilter.isPayTv("TNT Sports")).isTrue()
        assertThat(PayTvFilter.isPayTv("Telefe")).isFalse()
        assertThat(PayTvFilter.isPayTv("Canal 26")).isFalse()
        assertThat(PayTvFilter.isPayTv("Hoy Noticias")).isFalse()
    }

    @Test
    fun youTubeSourceRoundTrip() {
        val url = YouTubeSource.url("UCFgk2Q2mVO1BklRQhSv6p0w")
        assertThat(url).isEqualTo("youtube:channel/UCFgk2Q2mVO1BklRQhSv6p0w")
        assertThat(YouTubeSource.channelId(url)).isEqualTo("UCFgk2Q2mVO1BklRQhSv6p0w")
        assertThat(YouTubeSource.channelId("youtube:channel/../../x")).isNull()
        assertThat(YouTubeSource.channelId("https://example.com/live.m3u8")).isNull()
        assertThat(OfficialChannels.ALL.flatMap { it.sources }.all { YouTubeSource.isYouTube(it) || UrlValidator.isValidHttpUrl(it) }).isTrue()
    }

    private fun probeWith(page: MockResponse, oembed: MockResponse): Pair<ProbeResult, MockWebServer> {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path!!.startsWith("/channel/") -> page
                request.path!!.startsWith("/oembed") -> oembed
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
        val probe = StreamProbe(OkHttpClient(), youtubeBase = server.url("/").toString().trimEnd('/'))
        val r = kotlinx.coroutines.runBlocking { probe.probe(ProbeRequest(YouTubeSource.url("UCFgk2Q2mVO1BklRQhSv6p0w"))) }
        return r to server
    }

    @Test
    fun youTubeLiveAndEmbeddable_isPlayable() = runTest {
        val (r, server) = probeWith(
            MockResponse().setBody("""<html>{"videoDetails":{"videoId":"yLLN0GsIcKg","isLive":true}}</html>"""),
            MockResponse().setBody("""{"title":"C5N EN VIVO"}"""),
        )
        assertThat(r.status).isEqualTo(ChannelStatus.PLAYABLE)
        assertThat(r.verification).isEqualTo(VerificationLevel.PLATFORM_LIVE)
        assertThat(server.takeRequest().path).isEqualTo("/channel/UCFgk2Q2mVO1BklRQhSv6p0w/live")
        assertThat(server.takeRequest().path).contains("yLLN0GsIcKg")
        server.shutdown()
    }

    @Test
    fun youTubeNotLive_isUnreachable() = runTest {
        val (r, server) = probeWith(
            MockResponse().setBody("""<html>{"videoId":"abcdefghijk","isLive":false}</html>"""),
            MockResponse().setBody("{}"),
        )
        assertThat(r.status).isEqualTo(ChannelStatus.UNREACHABLE)
        assertThat(r.detail).contains("no está transmitiendo")
        assertThat(server.requestCount).isEqualTo(1)
        server.shutdown()
    }

    @Test
    fun youTubeEmbedDisabled_isUnsupported() = runTest {
        val (r, server) = probeWith(
            MockResponse().setBody("""{"videoId":"yLLN0GsIcKg","isLive":true}"""),
            MockResponse().setResponseCode(401),
        )
        assertThat(r.status).isEqualTo(ChannelStatus.UNSUPPORTED)
        server.shutdown()
    }

    @Test
    fun userPlaylistKeepsOrderDropsAdultAndDuplicates() {
        val list = parse(
            "#EXTM3U\n" +
                "#EXTINF:-1 tvg-logo=\"https://l.example/a.png\" group-title=\"Noticias\",Canal A\nhttps://a.example.com/a.m3u8\n" +
                "#EXTINF:-1 group-title=\"XXX\",Canal Adulto\nhttps://x.example.com/x.m3u8\n" +
                "#EXTINF:-1 group-title=\"Varios\",Canal B\nhttps://b.example.com/b.m3u8\n" +
                "#EXTINF:-1 group-title=\"Varios\",Canal B copia\nhttps://b.example.com/b.m3u8\n" +
                "#EXTINF:-1 group-title=\"Varios\",Canal A\nhttps://a2.example.com/a.m3u8\n",
        )
        val r = UserPlaylistBuilder.build(7, list)
        assertThat(r.channels.map { it.name }).containsExactly("Canal A", "Canal B", "Canal A").inOrder()
        assertThat(r.channels.map { it.key }.toSet()).hasSize(3)
        assertThat(r.channels.all { it.key.startsWith("user:7:") && it.userListId == 7L }).isTrue()
        assertThat(r.channels.first().group).isEqualTo("Noticias")
        assertThat(r.skippedAdult).isEqualTo(1)
        assertThat(r.skippedDuplicates).isEqualTo(1)
    }
}
