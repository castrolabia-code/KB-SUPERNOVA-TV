package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.core.model.StreamLabel
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CatalogBuilderTest {
    private val parser = M3uParser()

    private fun pl(vararg lines: String) = parser.parse("#EXTM3U\n" + lines.joinToString("\n"))

    @Test
    fun deduplicatesByTvgIdAndMergesCategoriesAndStreams() {
        val ar = pl(
            "#EXTINF:-1 tvg-id=\"A24.ar@SD\" tvg-logo=\"https://logo/a24.png\" group-title=\"News\",A24 (720p)",
            "https://a.example.com/a24.m3u8",
        )
        val all = pl(
            "#EXTINF:-1 tvg-id=\"A24.ar@SD\" tvg-logo=\"https://other/a24.png\" group-title=\"News;General\",A24 (1080p)",
            "https://b.example.com/a24.m3u8",
            "#EXTINF:-1 tvg-id=\"a24.AR@SD\" group-title=\"News\",A24",
            "http://a.example.com/a24.m3u8/", // misma URL que la primera, escrita distinto
        )
        val channels = CatalogBuilder(official = emptyList()).build(listOf(
            PlaylistSource.INTERNATIONAL_BY_CATEGORY to all,
            PlaylistSource.ARGENTINA to ar,
        ))
        assertThat(channels).hasSize(1)
        val a24 = channels.single()
        assertThat(a24.key).isEqualTo("id:a24.ar@sd")
        assertThat(a24.logoUrl).isEqualTo("https://logo/a24.png") // prioridad: lista de Argentina
        assertThat(a24.categories).containsExactly(ChannelCategory.NEWS, ChannelCategory.GENERAL)
        assertThat(a24.inArgentinaList).isTrue()
        assertThat(a24.countryCode).isEqualTo("ar")
        assertThat(a24.alternateUrls).hasSize(1)
        assertThat(a24.streamUrl).isEqualTo("https://b.example.com/a24.m3u8") // 1080p, mejor puntaje
    }

    @Test
    fun sameUrlIsNeverAssignedToTwoChannels() {
        val list = pl(
            "#EXTINF:-1 tvg-id=\"One.ar\",One",
            "https://same.example.com/live.m3u8",
            "#EXTINF:-1 tvg-id=\"Two.ar\",Two",
            "https://same.example.com/live.m3u8",
        )
        val channels = CatalogBuilder(official = emptyList()).build(listOf(PlaylistSource.ARGENTINA to list))
        assertThat(channels.map { it.name }).containsExactly("One")
    }

    @Test
    fun channelsWithoutTvgIdAreDedupedByNormalizedName() {
        val list = pl(
            "#EXTINF:-1 tvg-id=\"\",Canal Río Cuarto (720p)",
            "https://x.example.com/1.m3u8",
            "#EXTINF:-1 tvg-id=\"\",CANAL RIO CUARTO [Not 24/7]",
            "https://x.example.com/2.m3u8",
        )
        val channels = CatalogBuilder(official = emptyList()).build(listOf(PlaylistSource.ARGENTINA to list))
        assertThat(channels).hasSize(1)
        assertThat(channels[0].streamUrl).isEqualTo("https://x.example.com/1.m3u8") // la 24/7 gana
        assertThat(channels[0].alternateUrls).containsExactly("https://x.example.com/2.m3u8")
    }

    @Test
    fun geoBlockedStreamIsDemotedButKeptAsAlternate() {
        val list = pl(
            "#EXTINF:-1 tvg-id=\"G.ar\",G (1080p) [Geo-blocked]",
            "https://geo.example.com/g.m3u8",
            "#EXTINF:-1 tvg-id=\"G.ar\",G (480p)",
            "https://open.example.com/g.m3u8",
        )
        val ch = CatalogBuilder(official = emptyList()).build(listOf(PlaylistSource.ARGENTINA to list)).single()
        assertThat(ch.streamUrl).isEqualTo("https://open.example.com/g.m3u8")
        assertThat(ch.labels).doesNotContain(StreamLabel.GEO_BLOCKED)
        assertThat(ch.alternateUrls).containsExactly("https://geo.example.com/g.m3u8")
    }

    @Test
    fun excludesAdultContentAndCountryGroupIsNotACategory() {
        val byCountry = pl(
            "#EXTINF:-1 tvg-id=\"\" group-title=\"Spain\",Canal Sin Id",
            "https://es.example.com/1.m3u8",
            "#EXTINF:-1 tvg-id=\"Adult.us\" group-title=\"XXX\",Adult",
            "https://adult.example.com/1.m3u8",
        )
        val byCategory = pl(
            "#EXTINF:-1 tvg-id=\"Adult.us\" group-title=\"XXX\",Adult",
            "https://adult.example.com/1.m3u8",
        )
        val channels = CatalogBuilder(official = emptyList()).build(listOf(
            PlaylistSource.INTERNATIONAL_BY_COUNTRY to byCountry,
            PlaylistSource.INTERNATIONAL_BY_CATEGORY to byCategory,
        ))
        assertThat(channels.map { it.name }).containsExactly("Canal Sin Id")
        assertThat(channels[0].countryCode).isEqualTo("es")
        assertThat(channels[0].categories).isEmpty()
    }

    @Test
    fun argentineChannelsAreNumberedFirst() {
        val intl = pl(
            "#EXTINF:-1 tvg-id=\"Aaa.us\",Aaa",
            "https://us.example.com/a.m3u8",
        )
        val ar = pl(
            "#EXTINF:-1 tvg-id=\"Zeta.ar\",Zeta",
            "https://ar.example.com/z.m3u8",
        )
        val channels = CatalogBuilder(official = emptyList()).build(listOf(
            PlaylistSource.INTERNATIONAL_BY_CATEGORY to intl,
            PlaylistSource.ARGENTINA to ar,
        ))
        assertThat(channels.map { it.name to it.number }).containsExactly("Zeta" to 1, "Aaa" to 2).inOrder()
    }
}
