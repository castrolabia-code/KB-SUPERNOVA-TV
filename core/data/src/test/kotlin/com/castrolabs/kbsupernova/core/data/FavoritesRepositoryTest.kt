package com.castrolabs.kbsupernova.core.data

import com.castrolabs.kbsupernova.core.data.repo.FavoritesRepository
import com.castrolabs.kbsupernova.core.data.sync.CatalogSyncer
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FavoritesRepositoryTest {
    private val db = inMemoryDb()
    private val favorites = FavoritesRepository(db)

    @Before
    fun seed() = runTest {
        CatalogSyncer(db).sync(fakeImporter(allSources(m3u(
            Triple("A.ar", "Canal A", "https://a.example/a.m3u8"),
            Triple("B.ar", "Canal B", "https://b.example/b.m3u8"),
            Triple("C.ar", "Canal C", "https://c.example/c.m3u8"),
        ))), "test")
    }

    @After
    fun close() = db.close()

    private suspend fun names() = favorites.observeFavorites().first().map { it.name }

    @Test
    fun addRemoveAndToggle() = runTest {
        favorites.add("id:a.ar")
        favorites.add("id:b.ar")
        favorites.add("id:a.ar") // duplicado ignorado
        assertThat(names()).containsExactly("Canal A", "Canal B").inOrder()
        favorites.remove("id:a.ar")
        assertThat(names()).containsExactly("Canal B")
        assertThat(favorites.toggle("id:c.ar")).isTrue()
        assertThat(favorites.toggle("id:b.ar")).isFalse()
        assertThat(names()).containsExactly("Canal C")
    }

    @Test
    fun reorder() = runTest {
        listOf("id:a.ar", "id:b.ar", "id:c.ar").forEach { favorites.add(it) }
        favorites.move("id:c.ar", -2)
        assertThat(names()).containsExactly("Canal C", "Canal A", "Canal B").inOrder()
        favorites.move("id:c.ar", 1)
        assertThat(names()).containsExactly("Canal A", "Canal C", "Canal B").inOrder()
        favorites.move("id:b.ar", 5) // fuera de rango: queda al final
        assertThat(names()).containsExactly("Canal A", "Canal C", "Canal B").inOrder()
    }

    @Test
    fun favoritesSurviveCatalogUpdateWithChangedUrls() = runTest {
        favorites.add("id:b.ar")
        favorites.add("id:a.ar")
        CatalogSyncer(db).sync(fakeImporter(allSources(m3u(
            Triple("A.ar", "Canal A", "https://a.example/NEW.m3u8"),
            Triple("B.ar", "Canal B (nuevo nombre)", "https://b.example/b.m3u8"),
        ))), "test")
        val favs = favorites.observeFavorites().first()
        assertThat(favs.map { it.key }).containsExactly("id:b.ar", "id:a.ar").inOrder()
        assertThat(favs[1].streamUrl).isEqualTo("https://a.example/NEW.m3u8")
        assertThat(favs[0].name).isEqualTo("Canal B (nuevo nombre)")
    }
}
