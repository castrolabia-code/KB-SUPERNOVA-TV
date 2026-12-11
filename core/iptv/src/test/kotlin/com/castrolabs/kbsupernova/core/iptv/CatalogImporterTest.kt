package com.castrolabs.kbsupernova.core.iptv

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class CatalogImporterTest {
    @Test
    fun partialFailureKeepsSuccessfulSourcesAndReportsErrors() = runTest {
        val importer = CatalogImporter(fetcher = { source ->
            when (source) {
                PlaylistSource.ARGENTINA -> "#EXTM3U\n#EXTINF:-1 tvg-id=\"A.ar\" group-title=\"News\",A\nhttps://a.example.com/a.m3u8\n"
                else -> throw IOException("sin red")
            }
        }, builder = CatalogBuilder(official = emptyList()))
        val result = importer.import()
        assertThat(result.channels.map { it.name }).containsExactly("A")
        assertThat(result.anySucceeded).isTrue()
        assertThat(result.allSucceeded).isFalse()
        assertThat(result.failedSources).hasSize(PlaylistSource.entries.size - 1)
    }
}
