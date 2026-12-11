package com.castrolabs.kbsupernova

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.castrolabs.kbsupernova.core.data.repo.ImportOutcome
import com.castrolabs.kbsupernova.ui.grid.GridScreen
import com.castrolabs.kbsupernova.ui.lists.ListsScreen
import com.castrolabs.kbsupernova.ui.theme.KbTheme
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** "Mis listas IPTV" en un celular: importar, ver y abrir una lista propia. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-port-xhdpi")
class ListsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<KbApplication>()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        app.dataGraph.liveChecksEnabled = false
    }

    private fun shot(name: String) {
        val dir = System.getProperty("kb.screenshots") ?: return
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun importedListIsShownAndOpensInTheGuide() {
        val outcome = runBlocking {
            app.dataGraph.userLists.importText(
                "Mi proveedor",
                "#EXTM3U\n#EXTINF:-1 group-title=\"Noticias\",Canal Uno\nhttps://u.example/uno.m3u8\n" +
                    "#EXTINF:-1 group-title=\"Deportes\",Canal Dos\nhttps://u.example/dos.m3u8\n",
            )
        } as ImportOutcome.Success
        var opened: Long? = null
        rule.setContent { KbTheme { ListsScreen(onBack = {}, onOpenList = { opened = it }) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("list:${outcome.list.id}").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("2 canales", substring = true).onFirst().assertExists()

        // Una URL inválida se rechaza con un mensaje claro y sin crear la lista.
        rule.onAllNodes(hasSetTextAction() and hasAnyAncestor(hasTestTag("list-url"))).onFirst().performTextInput("ftp://algo")
        rule.onAllNodesWithTag("import-url").onFirst().performClick()
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("lists-message").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithText("http://", substring = true).onFirst().assertExists()
        shot("phone_lists")

        rule.onAllNodesWithText("Ver canales").onFirst().performClick()
        assertThat(opened).isEqualTo(outcome.list.id)
    }

    @Test
    fun guideShowsUserListSection() {
        val outcome = runBlocking {
            app.dataGraph.userLists.importText("Lista Demo", "#EXTM3U\n#EXTINF:-1,Canal Demo\nhttps://d.example/demo.m3u8\n")
        } as ImportOutcome.Success
        rule.setContent { KbTheme { GridScreen("list:${outcome.list.id}", {}, {}) } }
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Canal Demo").fetchSemanticsNodes().isNotEmpty() }
    }
}
