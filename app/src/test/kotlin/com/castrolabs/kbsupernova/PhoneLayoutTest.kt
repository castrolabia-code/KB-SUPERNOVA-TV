package com.castrolabs.kbsupernova

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.castrolabs.kbsupernova.core.data.repo.NavigationMode
import com.castrolabs.kbsupernova.ui.favorites.FavoritesScreen
import com.castrolabs.kbsupernova.ui.grid.GridScreen
import com.castrolabs.kbsupernova.ui.home.HomeScreen
import com.castrolabs.kbsupernova.ui.player.PlayerScreen
import com.castrolabs.kbsupernova.ui.settings.SettingsScreen
import com.castrolabs.kbsupernova.ui.theme.KbTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Celular en vertical (411×891 dp, táctil): diseño de una columna y toques. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
class PhoneLayoutTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<KbApplication>()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking { app.dataGraph.liveChecksEnabled = false; app.dataGraph.seedFromBundleIfEmpty() }
    }

    private fun shot(name: String) {
        val dir = System.getProperty("kb.screenshots") ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun homeRespondsToTapAndLongPress() {
        val argentina = runBlocking { app.dataGraph.catalog.observeArgentina(50).first() }
        var played: String? = null
        rule.setContent { KbTheme { HomeScreen(onPlay = { played = it }, {}, {}, {}) } }
        rule.waitUntil(20_000) { exists("row:Canales de Argentina") }
        rule.mainClock.advanceTimeBy(1_000)
        shot("phone_home")

        // Sin control remoto no se fuerza el foco en ninguna tarjeta.
        assertThat(rule.onAllNodes(isFocused()).fetchSemanticsNodes()).isEmpty()

        val card = rule.onAllNodesWithTag("card:" + argentina[0].key).onFirst()
        card.performTouchInput { longClick() }
        rule.waitUntil(5_000) { runBlocking { argentina[0].key in app.dataGraph.favorites.observeFavoriteKeys().first() } }

        rule.onAllNodesWithTag("card:" + argentina[1].key).onFirst().performTouchInput { click() }
        rule.runOnIdle { assertThat(played).isEqualTo(argentina[1].key) }
    }

    @Test
    fun guideSettingsAndFavoritesFitThePhone() {
        val argentina = runBlocking { app.dataGraph.catalog.observeArgentina(10).first() }
        runBlocking { app.dataGraph.favorites.add(argentina[0].key); app.dataGraph.favorites.add(argentina[1].key) }
        var screen by mutableStateOf("grid")
        var played: String? = null
        rule.setContent {
            KbTheme {
                when (screen) {
                    "grid" -> GridScreen("all", { played = it }, {})
                    "settings" -> SettingsScreen({})
                    else -> FavoritesScreen({}, {})
                }
            }
        }
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("guide-list").onFirst().fetchSemanticsNode().children.size > 3 }
        // Las secciones se eligen tocando la fila superior.
        rule.onAllNodesWithTag("section:ar").onFirst().performTouchInput { click() }
        rule.waitUntil(10_000) { exists("card:" + argentina[0].key) || rule.onAllNodesWithText(argentina[0].name).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_000)
        shot("phone_guide")
        rule.onAllNodesWithText(argentina[0].name).onFirst().performTouchInput { click() }
        rule.runOnIdle { assertThat(played).isEqualTo(argentina[0].key) }

        rule.runOnIdle { screen = "settings" }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Modo de navegación durante la reproducción").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(800)
        shot("phone_settings")
        rule.onAllNodesWithTag("mode:GRID").onFirst().performTouchInput { click() }
        // La descripción del modo elegido aparece al tocar el botón.
        rule.waitUntil(10_000) { rule.onAllNodesWithText(NavigationMode.GRID.description).fetchSemanticsNodes().isNotEmpty() }

        rule.runOnIdle { screen = "favorites" }
        rule.waitUntil(10_000) { exists("up:" + argentina[1].key) }
        rule.mainClock.advanceTimeBy(800)
        shot("phone_favorites")
        rule.onAllNodesWithTag("up:" + argentina[1].key).onFirst().performTouchInput { click() }
        rule.waitUntil(5_000) {
            runBlocking { app.dataGraph.favorites.observeFavorites().first().firstOrNull()?.key == argentina[1].key }
        }
    }

    @Test
    fun portraitPlayerShowsVideoInfoAndChannelList() {
        val argentina = runBlocking { app.dataGraph.catalog.observeArgentina(30).first() }
        app.playbackQueue.set(argentina.map { it.key })
        rule.setContent { KbTheme { PlayerScreen(initialKey = argentina[0].key, onExit = {}) } }
        rule.waitUntil(10_000) { exists("portrait-video") }
        rule.waitUntil(10_000) { exists("card:" + argentina[1].key) }
        rule.mainClock.advanceTimeBy(1_000)
        shot("phone_player")

        // Tocar otro canal de la lista lo sintoniza.
        rule.onAllNodesWithTag("card:" + argentina[1].key).onFirst().performTouchInput { click() }
        rule.waitUntil(5_000) {
            rule.onAllNodesWithText(argentina[1].name).fetchSemanticsNodes().size >= 2 // en la info y en la lista
        }

        // "Pantalla completa" gira a horizontal.
        rule.onAllNodesWithTag("btn-fullscreen").onFirst().performTouchInput { click() }
        rule.runOnIdle {
            assertThat(rule.activity.requestedOrientation).isEqualTo(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)
        }
    }
}

/** Celular en horizontal: video a pantalla completa; un toque abre la barra de canales. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w891dp-h411dp-land-xhdpi")
class PhoneLandscapeTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<KbApplication>()

    @Test
    fun tapTogglesChannelBar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking {
            app.dataGraph.liveChecksEnabled = false
            app.dataGraph.seedFromBundleIfEmpty()
            app.dataGraph.settings.setNavigationMode(NavigationMode.BAR)
        }
        val argentina = runBlocking { app.dataGraph.catalog.observeArgentina(30).first() }
        app.playbackQueue.set(argentina.map { it.key })
        rule.setContent { KbTheme { PlayerScreen(initialKey = argentina[0].key, onExit = {}) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("player-root").fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(800)
        rule.onAllNodesWithTag("player-root").onFirst().performTouchInput { click() }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("channel-bar").fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("card:" + argentina[1].key).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.advanceTimeBy(1_500)
        System.getProperty("kb.screenshots")?.let { dir ->
            File(dir).mkdirs()
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "phone_landscape_bar.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        // Tocar un canal de la barra lo sintoniza y la barra se cierra.
        rule.onAllNodesWithTag("card:" + argentina[1].key).onFirst().performTouchInput { click() }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("channel-bar").fetchSemanticsNodes().isEmpty() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText(argentina[1].name).fetchSemanticsNodes().isNotEmpty() }
    }
}
