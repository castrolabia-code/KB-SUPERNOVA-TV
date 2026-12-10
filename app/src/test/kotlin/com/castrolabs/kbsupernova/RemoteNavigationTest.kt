package com.castrolabs.kbsupernova

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.ui.components.SectionRow
import com.castrolabs.kbsupernova.ui.theme.KbTheme
import com.google.common.truth.Truth.assertThat
import androidx.compose.foundation.layout.Column
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Navegación con flechas y OK sobre los carruseles, sin pantalla táctil. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-television", application = android.app.Application::class)
class RemoteNavigationTest {
    @get:Rule val rule = createComposeRule()

    private fun ch(i: Int) = Channel(
        key = "k$i", tvgId = null, name = "Canal $i", logoUrl = null, streamUrl = "https://x.example/$i.m3u8",
        countryCode = "ar", number = i,
    )

    @Test
    fun dpadMovesFocusAcrossCardsAndRowsAndOkOpensChannel() {
        val rowA = (1..5).map(::ch)
        val rowB = (6..9).map(::ch)
        var opened: String? = null
        var longPressed: String? = null
        rule.setContent {
            KbTheme {
                Column {
                    SectionRow("Fila A", rowA, emptySet(), { c, _ -> opened = c.key }, { longPressed = it.key })
                    SectionRow("Fila B", rowB, emptySet(), { c, _ -> opened = c.key }, { longPressed = it.key })
                }
            }
        }
        rule.onNodeWithTag("card:k1").requestFocus()
        rule.onNodeWithTag("card:k1").assertIsFocused()

        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithTag("card:k2").assertIsFocused()

        rule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        rule.onNodeWithTag("card:k3").assertIsFocused()

        rule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        rule.onNodeWithTag("card:k2").assertIsFocused()

        rule.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        rule.waitForIdle()
        // El foco baja a la segunda fila.
        val focusedInB = rowB.any { c ->
            runCatching { rule.onNodeWithTag("card:${c.key}").assertIsFocused() }.isSuccess
        }
        assertThat(focusedInB).isTrue()

        rule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        rule.waitForIdle()
        assertThat(opened).isIn(rowB.map { it.key })
    }
}
