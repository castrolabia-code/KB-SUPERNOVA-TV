package com.castrolabs.kbsupernova

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.theme.KbTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-port", application = android.app.Application::class)
/** Los botones de Compose for TV responden también al toque (no sólo al OK del control). */
class TouchInputTest {
    @get:Rule val rule = createComposeRule()
    @Test fun buttonTap() {
        var n = 0
        rule.setContent { KbTheme { KbButton("Hola", { n++ }, modifier = Modifier.testTag("b")) } }
        rule.onNodeWithTag("b").performTouchInput { click() }
        assertThat(n).isEqualTo(1)
    }
}
