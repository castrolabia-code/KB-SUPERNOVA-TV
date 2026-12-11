package com.castrolabs.kbsupernova

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.input.key.Key
import androidx.test.core.app.ApplicationProvider
import com.castrolabs.kbsupernova.core.data.repo.NavigationMode
import com.castrolabs.kbsupernova.core.model.ChannelCategory
import com.castrolabs.kbsupernova.ui.grid.GridScreen
import com.castrolabs.kbsupernova.ui.home.HomeScreen
import com.castrolabs.kbsupernova.ui.settings.SettingsScreen
import com.castrolabs.kbsupernova.ui.theme.KbTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Integración con la app real: carga la instantánea del catálogo incluida en la APK,
 * comprueba las secciones y renderiza las pantallas (capturas opcionales con
 * -Dkb.screenshots=/ruta).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
class AppIntegrationTest {
    @get:Rule val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<KbApplication>()

    @org.junit.Before
    fun initWorkManager() {
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private fun seed() = runBlocking {
        val graph = app.dataGraph
        graph.liveChecksEnabled = false
        graph.seedFromBundleIfEmpty()
        graph
    }

    private fun shot(name: String) {
        val dir = System.getProperty("kb.screenshots") ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun bundledCatalogSeedsRealSectionsAndHomeRenders() {
        val graph = seed()
        val total = runBlocking { graph.catalog.observeActiveCount().first() }
        val argentina = runBlocking { graph.catalog.observeArgentina(1_000).first() }
        val news = runBlocking { graph.catalog.observeCategory(ChannelCategory.NEWS, 10_000).first() }
        val official = runBlocking { graph.catalog.observeOfficial().first() }
        println("KB_REPORT total=$total argentina=${argentina.size} news=${news.size} official=${official.size}")
        println("KB_REPORT official=" + official.joinToString { "${it.number}:${it.name}" })
        ChannelCategory.entries.forEach { c ->
            val n = runBlocking { graph.catalog.observeCategory(c, 100_000).first().size }
            println("KB_REPORT category ${c.iptvId}=$n")
        }
        assertThat(total).isGreaterThan(5_000)
        assertThat(argentina.size).isGreaterThan(100)
        assertThat(argentina.first().number).isEqualTo(1)
        // Los canales de aire y noticias oficiales encabezan el catálogo con su logo incluido.
        assertThat(official.map { it.name }).containsAtLeast("América TV", "El Nueve", "El Trece", "C5N", "TN", "A24").inOrder()
        assertThat(official.first().number).isEqualTo(1)
        assertThat(official.all { it.logoUrl!!.startsWith("file:///android_asset/logos/") }).isTrue()
        // Las categorías provienen de los metadatos reales: un canal de noticias declara "news".
        assertThat(news.all { ChannelCategory.NEWS in it.categories }).isTrue()

        runBlocking { graph.favorites.add(argentina[0].key); graph.favorites.add(argentina[3].key) }
        rule.setContent { KbTheme { HomeScreen({}, {}, {}, {}) } }
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("row:Canales de aire y noticias").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("row:Mis favoritos").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000)
        shot("home")
        // Recorrer con el control remoto: bajar a Argentina y mostrar el canal enfocado en la cabecera.
        fun focusedTag(): String? = rule.onAllNodes(androidx.compose.ui.test.isFocused()).fetchSemanticsNodes()
            .firstOrNull()?.config?.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }
        fun rowTop(title: String) = rule.onAllNodesWithTag("row:$title").fetchSemanticsNodes().first().boundsInRoot.top

        // Foco inicial: primer canal de aire (primera fila con contenido).
        assertThat(focusedTag()).isEqualTo("card:" + official[0].key)
        val listTop = rowTop("Canales de aire y noticias")
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.mainClock.advanceTimeBy(500)
        assertThat(rowTop("Mis favoritos")).isEqualTo(listTop)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.mainClock.advanceTimeBy(500)
        // La fila de Argentina pasa a ocupar la posición fija superior (desplazamiento con pivote).
        assertThat(rowTop("Canales de Argentina")).isEqualTo(listTop)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.mainClock.advanceTimeBy(500)
        assertThat(focusedTag()).isEqualTo("card:" + argentina[1].key)
        rule.mainClock.advanceTimeBy(1_000)
        shot("home_focus")
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.mainClock.advanceTimeBy(1_000)
        shot("home_focus2")
    }

    @Test
    fun guideAndSettingsRender() {
        seed()
        runBlocking { app.dataGraph.settings.setNavigationMode(NavigationMode.GRID) }
        var screen by androidx.compose.runtime.mutableStateOf("grid")
        rule.setContent {
            KbTheme {
                when (screen) {
                    "grid" -> GridScreen("ar", {}, {})
                    else -> SettingsScreen({})
                }
            }
        }
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("guide-list").onFirst().fetchSemanticsNode().children.size > 3 }
        rule.mainClock.advanceTimeBy(1_000)
        shot("guide")
        rule.runOnIdle { screen = "settings" }
        rule.waitUntil(20_000) { rule.onAllNodesWithText("Modo de navegación durante la reproducción").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000)
        shot("settings")
    }
}

fun hasTestTagStartingWith(prefix: String) = androidx.compose.ui.test.SemanticsMatcher("tag starts with $prefix") {
    it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }?.startsWith(prefix) == true
}
