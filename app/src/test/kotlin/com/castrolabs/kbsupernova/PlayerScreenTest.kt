package com.castrolabs.kbsupernova

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.castrolabs.kbsupernova.core.data.repo.NavigationMode
import com.castrolabs.kbsupernova.ui.player.PlayerScreen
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
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Reproductor con control remoto: OK abre la barra (modo A) o la grilla (modo B). */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-land-television-xhdpi")
class PlayerScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<KbApplication>()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking { app.dataGraph.seedFromBundleIfEmpty() }
    }

    private fun shot(name: String) {
        val dir = System.getProperty("kb.screenshots") ?: return
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun okOpensChannelBarOrGridDependingOnPreference() {
        val argentina = runBlocking { app.dataGraph.catalog.observeArgentina(40).first() }
        app.playbackQueue.set(argentina.map { it.key })
        var mode by androidx.compose.runtime.mutableStateOf(NavigationMode.BAR)
        runBlocking { app.dataGraph.settings.setNavigationMode(NavigationMode.BAR) }
        rule.setContent { KbTheme { PlayerScreen(initialKey = argentina[2].key, onExit = {}) } }
        rule.waitUntil(10_000) { exists("player-root") }
        rule.mainClock.advanceTimeBy(800)
        shot("player_info")

        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitUntil(5_000) { exists("channel-bar") }
        rule.waitUntil(10_000) { exists("card:" + argentina[2].key) }
        rule.mainClock.advanceTimeBy(2_000)
        shot("player_bar")
        // El canal en reproducción queda enfocado en la barra.
        rule.onAllNodesWithTag("card:" + argentina[2].key).onFirst().assertIsFocused()
        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.onAllNodesWithTag("card:" + argentina[3].key).onFirst().assertIsFocused()
        assertThat(exists("grid-overlay")).isFalse()

        // Atrás cierra la barra; con preferencia de grilla, OK abre la grilla tradicional.
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitUntil(5_000) { !exists("channel-bar") }
        runBlocking { app.dataGraph.settings.setNavigationMode(NavigationMode.GRID) }
        rule.mainClock.advanceTimeBy(800)
        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitUntil(5_000) { exists("grid-overlay") }
        rule.mainClock.advanceTimeBy(1_500)
        shot("player_grid")
        assertThat(exists("channel-bar")).isFalse()
    }
}
