package com.castrolabs.kbsupernova.core.data

import com.castrolabs.kbsupernova.core.data.repo.CatalogRepository
import com.castrolabs.kbsupernova.core.data.sync.CatalogSyncer
import com.castrolabs.kbsupernova.core.iptv.PlaylistSource
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.core.model.VerificationLevel
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CatalogSyncerTest {
    private val db = inMemoryDb()
    private val syncer = CatalogSyncer(db)
    private val repo = CatalogRepository(db)

    @After
    fun close() = db.close()

    private val base = m3u(
        Triple("A.ar", "Canal A", "https://a.example/a.m3u8"),
        Triple("B.ar", "Canal B", "https://b.example/b.m3u8"),
        Triple("C.ar", "Canal C", "https://c.example/c.m3u8"),
    )

    @Test
    fun firstSyncInsertsAndLogs() = runTest {
        val r = syncer.sync(fakeImporter(allSources(base)), "manual")
        assertThat(r.success).isTrue()
        assertThat(r.newChannels).isEqualTo(3)
        assertThat(repo.observeActiveCount().first()).isEqualTo(3)
        val log = repo.observeLatestSync().first()!!
        assertThat(log.trigger).isEqualTo("manual")
        assertThat(log.totalChannels).isEqualTo(3)
    }

    @Test
    fun failedUpdateKeepsPreviousCatalog() = runTest {
        syncer.sync(fakeImporter(allSources(base)), "manual")
        val r = syncer.sync(fakeImporter(allSources(null, null)), "mensual")
        assertThat(r.success).isFalse()
        assertThat(r.message).contains("Se conserva el catálogo anterior")
        assertThat(repo.observeActiveCount().first()).isEqualTo(3)
        assertThat(repo.recentSyncs()).hasSize(2)
    }

    @Test
    fun detectsNewChangedAndRemovedChannels() = runTest {
        syncer.sync(fakeImporter(allSources(base)), "manual")
        repo.reportPlayback("id:b.ar", ChannelStatus.PLAYABLE, "ok")
        repo.reportPlayback("id:a.ar", ChannelStatus.PLAYABLE, "ok")

        val next = m3u(
            Triple("A.ar", "Canal A", "https://a.example/a-v2.m3u8"), // enlace modificado
            Triple("B.ar", "Canal B", "https://b.example/b.m3u8"),    // sin cambios
            Triple("D.ar", "Canal D", "https://d.example/d.m3u8"),    // nuevo
            // C desaparece
        )
        val r = syncer.sync(fakeImporter(allSources(next)), "mensual")
        assertThat(r.newChannels).isEqualTo(1)
        assertThat(r.updatedChannels).isEqualTo(1)
        assertThat(r.removedChannels).isEqualTo(1)

        val a = repo.channel("id:a.ar")!!
        assertThat(a.streamUrl).isEqualTo("https://a.example/a-v2.m3u8")
        assertThat(a.status).isEqualTo(ChannelStatus.PENDING) // nuevo enlace: hay que volver a probar
        val b = repo.channel("id:b.ar")!!
        assertThat(b.status).isEqualTo(ChannelStatus.PLAYABLE) // conserva diagnóstico
        assertThat(b.verification).isEqualTo(VerificationLevel.PLAYBACK)
        assertThat(repo.observeAll().first().map { it.key }).doesNotContain("id:c.ar")
    }

    @Test
    fun partialFailureDoesNotRemoveChannels() = runTest {
        syncer.sync(fakeImporter(allSources(base)), "manual")
        val content = PlaylistSource.entries.associateWith<PlaylistSource, String?> { null } +
            (PlaylistSource.ARGENTINA to m3u(Triple("A.ar", "Canal A", "https://a.example/a.m3u8")))
        val r = syncer.sync(fakeImporter(content), "mensual")
        assertThat(r.success).isTrue()
        assertThat(r.removedChannels).isEqualTo(0)
        assertThat(r.sourcesFailed).isEqualTo(PlaylistSource.entries.size - 1)
        assertThat(repo.observeActiveCount().first()).isEqualTo(3)
    }

    @Test
    fun repeatedSyncDoesNotDuplicate() = runTest {
        repeat(3) { syncer.sync(fakeImporter(allSources(base, base)), "manual") }
        assertThat(repo.observeActiveCount().first()).isEqualTo(3)
    }

    @Test
    fun categorySectionsUseRealMetadata() = runTest {
        val text = m3u(Triple("N.ar", "Noticias", "https://n.example/n.m3u8"), group = "News") +
            m3u(Triple("S.ar", "Deportes", "https://s.example/s.m3u8"), group = "Sports").removePrefix("#EXTM3U\n")
        syncer.sync(fakeImporter(allSources(text)), "manual")
        val news = repo.observeCategory(com.castrolabs.kbsupernova.core.model.ChannelCategory.NEWS).first()
        assertThat(news.map { it.name }).containsExactly("Noticias")
        val music = repo.observeCategory(com.castrolabs.kbsupernova.core.model.ChannelCategory.MUSIC).first()
        assertThat(music).isEmpty()
    }
}
