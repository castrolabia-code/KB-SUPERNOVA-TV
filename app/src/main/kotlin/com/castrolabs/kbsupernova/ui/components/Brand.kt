package com.castrolabs.kbsupernova.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.ui.theme.KbColors

/** Isotipo de KB SUPERNOVA TV: núcleo luminoso con destellos (dibujado, escala a 4K sin pérdida). */
@Composable
fun SupernovaMark(size: Dp, modifier: Modifier = Modifier, rotation: Float = 0f, glow: Float = 1f) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(KbColors.Violet.copy(alpha = 0.55f * glow), KbColors.ElectricBlue.copy(alpha = 0.18f * glow), Color.Transparent),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        rotate(rotation, c) {
            for (i in 0 until 4) {
                rotate(i * 45f, c) {
                    val long = i % 2 == 0
                    val len = if (long) r * 0.95f else r * 0.6f
                    val w = if (long) r * 0.13f else r * 0.09f
                    val path = Path().apply {
                        moveTo(c.x, c.y - len); lineTo(c.x + w, c.y); lineTo(c.x, c.y + len); lineTo(c.x - w, c.y); close()
                    }
                    drawPath(path, Brush.linearGradient(listOf(KbColors.ElectricBlueLight, Color.White, KbColors.VioletLight),
                        start = Offset(c.x, c.y - len), end = Offset(c.x, c.y + len)))
                }
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color.White, KbColors.ElectricBlueLight, Color.Transparent), c, r * 0.28f), r * 0.28f, c)
    }
}

@Composable
fun BrandWordmark(
    modifier: Modifier = Modifier,
    markSize: Dp = 40.dp,
    titleSize: TextUnit = 26.sp,
    showByline: Boolean = true,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (markSize > 0.dp) SupernovaMark(markSize)
        Column {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = KbColors.TextPrimary, fontWeight = FontWeight.Black)) { append("KB ") }
                    withStyle(SpanStyle(brush = KbColors.AccentGradient, fontWeight = FontWeight.Black)) { append("SUPERNOVA") }
                    withStyle(SpanStyle(color = KbColors.TextPrimary, fontWeight = FontWeight.Light)) { append(" TV") }
                },
                fontSize = titleSize,
                letterSpacing = 1.5.sp,
            )
            if (showByline) {
                Text("by Castro Labs", color = KbColors.TextMuted, fontSize = (titleSize.value * 0.42f).sp, letterSpacing = 2.sp)
            }
        }
    }
}
