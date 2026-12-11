package com.castrolabs.kbsupernova.core.data

import com.castrolabs.kbsupernova.core.data.repo.CatalogRepository
import com.castrolabs.kbsupernova.core.data.repo.FavoritesRepository
import com.castrolabs.kbsupernova.core.data.repo.ImportOutcome
import com.castrolabs.kbsupernova.core.data.repo.UserListsRepository
import com.castrolabs.kbsupernova.core.data.sync.CatalogSyncer
import com.castrolabs.kbsupernova.core.iptv.OfficialChannels
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UserListsRepositoryTest {
    private val db = inMemoryDb()
    private val lists = UserListsRepository(db, OkHttpClient())
    private val catalog = CatalogRepository(db)
    private val favorites = FavoritesRepository(db)

    @After
    fun close() = db.close()

    private val playlist = "#EXTM3U\n" +
        "#EXTINF:-1 tvg-logo=\"https://l.example/uno.png\" group-title=\"Noticias\",Uno\nhttps://u.example/uno.m3u8\n" +
        "#EXTINF:-1 group-title=\"Deportes\",Dos\nhttps://u.example/dos.m3u8\n"

    @Test
    fun importFromTextCreatesListAndChannels() = runTest {
        val r = lists.importText("Mi proveedor", playlist) as ImportOutcome.Success
        assertThat(r.channels).isEqualTo(2)
        val saved = lists.observeLists().first().single()
        assertThat(saved.name).isEqualTo("Mi proveedor")
        assertThat(saved.channelCount).isEqualTo(2)
        val channels = lists.observeChannels(saved.id).first()
        assertThat(channels.map { it.name }).containsExactly("Uno", "Dos").inOrder()
        assertThat(channels.first().userListId).isEqualTo(saved.id)
        // Las listas propias no se mezclan con las secciones del catálogo público.
        assertThat(catalog.observeAll().first()).isEmpty()
        assertThat(catalog.search("uno").first().map { it.name }).containsExactly("Uno")
    }

    @Test
    fun invalidTextIsRejectedWithoutCreatingAList() = runTest {
        val r = lists.importText("Basura", "<html>no es una lista</html>")
        assertThat(r).isInstanceOf(ImportOutcome.Failure::class.java)
        assertThat(lists.observeLists().first()).isEmpty()
    }

    @Test
    fun importFromUrlAndRefreshKeepsDiagnosticsOfUnchangedLinks() = runTest {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(playlist))
        server.enqueue(
            MockResponse().setBody(
                "#EXTM3U\n#EXTINF:-1,Uno\nhttps://u.example/uno.m3u8\n#EXTINF:-1,Tres\nhttps://u.example/tres.m3u8\n",
            ),
        )
        server.start()
        val ok = lists.importFromUrl("", server.url("/lista.m3u").toString()) as ImportOutcome.Success
        assertThat(ok.list.name).startsWith("Lista de")
        val uno = lists.observeChannels(ok.list.id).first().first { it.name == "Uno" }
        catalog.reportPlayback(uno.key, ChannelStatus.PLAYABLE, "ok")

        val refreshed = lists.refresh(ok.list.id) as ImportOutcome.Success
        assertThat(refreshed.channels).isEqualTo(2)
        val after = lists.observeChannels(ok.list.id).first()
        assertThat(after.map { it.name }).containsExactly("Uno", "Tres")
        assertThat(after.first { it.name == "Uno" }.status).isEqualTo(ChannelStatus.PLAYABLE)
        server.shutdown()
    }

    @Test
    fun deleteRemovesChannelsAndTheirFavorites() = runTest {
        val r = lists.importText("L", playlist) as ImportOutcome.Success
        val key = lists.observeChannels(r.list.id).first().first().key
        favorites.add(key)
        lists.delete(r.list.id)
        assertThat(lists.observeLists().first()).isEmpty()
        assertThat(catalog.channel(key)).isNull()
        assertThat(favorites.observeFavoriteKeys().first()).doesNotContain(key)
    }

    @Test
    fun catalogSyncNeverRemovesUserChannelsAndCarriesOfficialFlag() = runTest {
        val r = lists.importText("L", playlist) as ImportOutcome.Success
        val syncer = CatalogSyncer(db)
        val base = m3u(Triple("A.ar", "Canal A", "https://a.example/a.m3u8"))
        syncer.sync(fakeImporter(allSources(base), official = OfficialChannels.ALL), "manual")
        syncer.sync(fakeImporter(allSources(m3u(Triple("B.ar", "Canal B", "https://b.example/b.m3u8"))), OfficialChannels.ALL), "mensual")
        assertThat(lists.observeChannels(r.list.id).first()).hasSize(2)
        val official = catalog.observeOfficial().first()
        assertThat(official.map { it.name }).isEqualTo(OfficialChannels.ALL.map { it.name })
        assertThat(official.first().number).isEqualTo(1)
    }
}
