package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.StreamLabel
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test

class StreamProbeTest {
    private lateinit var server: MockWebServer
    private val routes = HashMap<String, MockResponse>()
    private val probe = StreamProbe(OkHttpClient())

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                routes[request.path] ?: MockResponse().setResponseCode(404)
        }
        server.start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun url(path: String) = server.url(path).toString()

    @Test
    fun masterMediaAndSegmentOk_isPlayableWithSegmentVerification() = runTest {
        routes["/master.m3u8"] = MockResponse().setBody(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=800000,CODECS=\"avc1.4d401f,mp4a.40.2\"\nlow/index.m3u8\n" +
                "#EXT-X-STREAM-INF:BANDWIDTH=3000000,CODECS=\"avc1.640028,mp4a.40.2\"\nhigh/index.m3u8\n",
        )
        routes["/low/index.m3u8"] = MockResponse().setBody(
            "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg1.ts\n#EXTINF:6.0,\nseg2.ts\n",
        )
        routes["/low/seg2.ts"] = MockResponse().setResponseCode(206).setBody("G".repeat(4096))
        val r = probe.probe(ProbeRequest(url("/master.m3u8")))
        assertThat(r.status).isEqualTo(ChannelStatus.PLAYABLE)
        assertThat(r.verification).isEqualTo(VerificationLevel.SEGMENTS)
        // Sólo debe pedir los primeros bytes del segmento.
        val paths = (1..server.requestCount).map { server.takeRequest() }
        assertThat(paths.last().getHeader("Range")).isEqualTo("bytes=0-4095")
        assertThat(paths.map { it.path }).doesNotContain("/high/index.m3u8")
    }

    @Test
    fun http200WithMissingSegments_isNotPlayable() = runTest {
        routes["/live.m3u8"] = MockResponse().setBody("#EXTM3U\n#EXTINF:6.0,\ngone.ts\n")
        val r = probe.probe(ProbeRequest(url("/live.m3u8")))
        assertThat(r.status).isEqualTo(ChannelStatus.UNREACHABLE)
        assertThat(r.verification).isEqualTo(VerificationLevel.MANIFEST)
    }

    @Test
    fun unauthorizedAndForbidden() = runTest {
        routes["/401.m3u8"] = MockResponse().setResponseCode(401)
        routes["/403.m3u8"] = MockResponse().setResponseCode(403)
        routes["/451.m3u8"] = MockResponse().setResponseCode(451)
        assertThat(probe.probe(ProbeRequest(url("/401.m3u8"))).status).isEqualTo(ChannelStatus.AUTH_REQUIRED)
        assertThat(probe.probe(ProbeRequest(url("/403.m3u8"))).status).isEqualTo(ChannelStatus.AUTH_REQUIRED)
        assertThat(probe.probe(ProbeRequest(url("/403.m3u8"), labels = setOf(StreamLabel.GEO_BLOCKED))).status)
            .isEqualTo(ChannelStatus.GEO_BLOCKED)
        assertThat(probe.probe(ProbeRequest(url("/451.m3u8"))).status).isEqualTo(ChannelStatus.GEO_BLOCKED)
    }

    @Test
    fun unsupportedCodecsAndDrmAndHtml() = runTest {
        routes["/vp9.m3u8"] = MockResponse().setBody(
            "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1,CODECS=\"weird.codec\"\nx.m3u8\n",
        )
        routes["/drm.m3u8"] = MockResponse().setBody(
            "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://key\"\n#EXTINF:6,\ns.ts\n",
        )
        routes["/page"] = MockResponse().setHeader("Content-Type", "text/html").setBody("<html>hola</html>")
        assertThat(probe.probe(ProbeRequest(url("/vp9.m3u8"))).status).isEqualTo(ChannelStatus.UNSUPPORTED)
        assertThat(probe.probe(ProbeRequest(url("/drm.m3u8"))).status).isEqualTo(ChannelStatus.UNSUPPORTED)
        assertThat(probe.probe(ProbeRequest(url("/page"))).status).isEqualTo(ChannelStatus.UNSUPPORTED)
    }

    @Test
    fun sendsReferrerAndUserAgent() = runTest {
        routes["/r.m3u8"] = MockResponse().setResponseCode(401)
        probe.probe(ProbeRequest(url("/r.m3u8"), referrer = "https://ref.example/", userAgent = "UA-Test"))
        val req = server.takeRequest()
        assertThat(req.getHeader("Referer")).isEqualTo("https://ref.example/")
        assertThat(req.getHeader("User-Agent")).isEqualTo("UA-Test")
    }

    @Test
    fun unreachableHostIsTemporarilyUnavailable() = runTest {
        val dead = MockWebServer().apply { start() }
        val deadUrl = dead.url("/x.m3u8").toString()
        dead.shutdown()
        assertThat(probe.probe(ProbeRequest(deadUrl)).status).isEqualTo(ChannelStatus.UNREACHABLE)
    }

    @Test
    fun invalidUrl() = runTest {
        assertThat(probe.probe(ProbeRequest("file:///etc/passwd")).status).isEqualTo(ChannelStatus.UNSUPPORTED)
    }
}
