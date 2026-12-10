package com.castrolabs.kbsupernova.core.iptv

import com.castrolabs.kbsupernova.core.model.StreamLabel
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ChannelNormalizerTest {
    @Test
    fun cleansTitle() {
        val c = ChannelNormalizer.cleanTitle("AlternaTV (720p) [Not 24/7] [Geo-blocked]")
        assertThat(c.name).isEqualTo("AlternaTV")
        assertThat(c.quality).isEqualTo("720p")
        assertThat(c.labels).containsExactly(StreamLabel.NOT_24_7, StreamLabel.GEO_BLOCKED)
    }

    @Test
    fun extractsCountry() {
        assertThat(ChannelNormalizer.countryFromTvgId("A24.ar@SD")).isEqualTo("ar")
        assertThat(ChannelNormalizer.countryFromTvgId("AMCLatinAmerica.us@Panregional")).isEqualTo("us")
        assertThat(ChannelNormalizer.countryFromTvgId("NoCountry")).isNull()
        assertThat(ChannelNormalizer.countryFromName("United States")).isEqualTo("us")
        assertThat(ChannelNormalizer.countryFromName("Argentina")).isEqualTo("ar")
        assertThat(ChannelNormalizer.countryFromName("International")).isNull()
    }

    @Test
    fun comparableNameIgnoresAccentsAndPunctuation() {
        assertThat(ChannelNormalizer.comparableName("Canal 9 Río-Cuarto!"))
            .isEqualTo(ChannelNormalizer.comparableName("canal 9 rio cuarto"))
    }
}
