package com.castrolabs.kbsupernova

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.castrolabs.kbsupernova.ui.nav.KbNavHost
import com.castrolabs.kbsupernova.ui.theme.KbTheme

/**
 * Única actividad. Siempre abre en la pantalla principal (nunca reanuda el último canal):
 * el destino inicial es fijo y no se restaura un estado de reproducción previo.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            KbTheme { KbNavHost() }
        }
    }
}
