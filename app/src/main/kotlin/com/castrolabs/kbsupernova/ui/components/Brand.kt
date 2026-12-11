package com.castrolabs.kbsupernova.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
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

/**
 * Isotipo de KB SUPERNOVA TV: una estrella de cuatro puntas que estalla desde un núcleo
 * blanco, con halo ámbar y una órbita fina. Dibujado en vector: escala a 4K sin pérdida.
 */
@Composable
fun SupernovaMark(size: Dp, modifier: Modifier = Modifier, rotation: Float = 0f, glow: Float = 1f) {
    Canvas(modifier.size(size)) {
        val c = center
        val r = this.size.minDimension / 2f
        // Halo
        drawCircle(
            brush = Brush.radialGradient(
                listOf(KbColors.Accent.copy(alpha = 0.50f * glow), KbColors.Accent2.copy(alpha = 0.12f * glow), Color.Transparent),
                center = c, radius = r,
            ),
            radius = r, center = c,
        )
        // Órbita
        drawCircle(
            brush = Brush.sweepGradient(listOf(Color.Transparent, KbColors.Accent2.copy(alpha = 0.9f), Color.Transparent), c),
            radius = r * 0.78f, center = c, style = Stroke(width = r * 0.045f),
        )
        rotate(rotation, c) {
            // Destellos diagonales cortos
            for (i in 0 until 4) {
                rotate(45f + i * 90f, c) {
                    val len = r * 0.48f
                    val w = r * 0.06f
                    val path = Path().apply {
                        moveTo(c.x, c.y - len); lineTo(c.x + w, c.y); lineTo(c.x, c.y + len * 0.2f); lineTo(c.x - w, c.y); close()
                    }
                    drawPath(path, Brush.linearGradient(listOf(KbColors.Accent2Light, KbColors.Accent),
                        start = Offset(c.x, c.y - len), end = c))
                }
            }
            // Estrella principal: puntas cóncavas
            val long = r * 0.92f
            val waist = r * 0.16f
            val star = Path().apply {
                moveTo(c.x, c.y - long)
                quadraticTo(c.x + waist * 0.35f, c.y - waist * 0.35f, c.x + long, c.y)
                quadraticTo(c.x + waist * 0.35f, c.y + waist * 0.35f, c.x, c.y + long)
                quadraticTo(c.x - waist * 0.35f, c.y + waist * 0.35f, c.x - long, c.y)
                quadraticTo(c.x - waist * 0.35f, c.y - waist * 0.35f, c.x, c.y - long)
                close()
            }
            drawPath(star, Brush.radialGradient(listOf(Color.White, KbColors.Accent2Light, KbColors.Accent2, KbColors.Accent), c, long))
        }
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0.6f), Color.Transparent), c, r * 0.22f), r * 0.22f, c)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = KbColors.TextPrimary, fontWeight = FontWeight.Black)) { append("KB ") }
                        withStyle(SpanStyle(brush = KbColors.AccentGradient, fontWeight = FontWeight.Black)) { append("SUPERNOVA") }
                    },
                    fontSize = titleSize,
                    letterSpacing = 1.sp,
                )
                Box(
                    Modifier.padding(start = (titleSize.value * 0.3f).dp)
                        .clip(RoundedCornerShape((titleSize.value * 0.22f).dp))
                        .background(KbColors.TextPrimary)
                        .padding(horizontal = (titleSize.value * 0.22f).dp),
                ) {
                    Text("TV", color = KbColors.Background, fontWeight = FontWeight.Black,
                        fontSize = (titleSize.value * 0.62f).sp, letterSpacing = 0.5.sp)
                }
            }
            if (showByline) {
                Text("by Castro Labs", color = KbColors.TextMuted, fontSize = (titleSize.value * 0.42f).sp, letterSpacing = 2.sp)
            }
        }
    }
}
