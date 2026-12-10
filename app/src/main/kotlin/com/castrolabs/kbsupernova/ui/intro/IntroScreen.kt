package com.castrolabs.kbsupernova.ui.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.ui.components.BrandWordmark
import com.castrolabs.kbsupernova.ui.components.SupernovaMark
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.launch

/** Presentación breve (~1,4 s) con la identidad de la marca; luego siempre va al inicio. */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val burst = remember { Animatable(0.3f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { burst.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        fade.animateTo(1f, tween(700, delayMillis = 250))
        kotlinx.coroutines.delay(450)
        onFinished()
    }
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(KbColors.SurfaceHigh, KbColors.Background))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val compact = com.castrolabs.kbsupernova.ui.theme.LocalKbLayout.current.compact
            SupernovaMark(if (compact) 140.dp else 180.dp, Modifier.scale(burst.value), rotation = burst.value * 45f, glow = burst.value)
            BrandWordmark(Modifier.alpha(fade.value), markSize = 0.dp, titleSize = if (compact) 28.sp else 44.sp)
            Text("Televisión en vivo", color = KbColors.TextMuted, modifier = Modifier.alpha(fade.value), letterSpacing = 4.sp)
        }
    }
}
