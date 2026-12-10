package com.castrolabs.kbsupernova.ui.components

import com.castrolabs.kbsupernova.ui.theme.touchClick
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.ChannelStatus
import com.castrolabs.kbsupernova.ui.theme.KbColors

val CardShape = RoundedCornerShape(14.dp)

/**
 * Tarjeta de canal para carruseles. El foco se indica con escala, borde azul eléctrico
 * y un brillo violeta moderado (sin sombras costosas).
 */
@Composable
fun ChannelCard(
    channel: Channel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    width: Dp = LocalKbLayout.current.cardWidth,
    onFocused: (() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.width(width)) {
        Card(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier
                .touchClick(onClick, onLongClick)
                .fillMaxWidth()
                .height(width * 9 / 16)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused?.invoke()
                },
            shape = CardDefaults.shape(CardShape),
            colors = CardDefaults.colors(containerColor = KbColors.Surface, focusedContainerColor = KbColors.SurfaceHigh),
            scale = CardDefaults.scale(focusedScale = 1.08f),
            border = CardDefaults.border(
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)), shape = CardShape),
                focusedBorder = Border(BorderStroke(3.dp, KbColors.ElectricBlue), shape = CardShape),
            ),
            glow = CardDefaults.glow(focusedGlow = Glow(KbColors.Violet.copy(alpha = 0.55f), 14.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(KbColors.SurfaceHigh, KbColors.Surface))),
            ) {
                ChannelLogo(channel, Modifier.fillMaxSize().padding(horizontal = width * 0.11f, vertical = width * 0.08f))
                Row(
                    Modifier.align(Alignment.TopStart).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (channel.number > 0) NumberBadge(channel.number)
                }
                Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isFavorite) Text("★", color = KbColors.Warning, style = MaterialTheme.typography.labelLarge)
                    StatusDot(channel.status)
                }
            }
        }
        Text(
            channel.name,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
            style = MaterialTheme.typography.titleSmall,
            color = if (focused) KbColors.TextPrimary else KbColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Logo con carga diferida y tamaño acotado; si falla, iniciales del canal. */
@Composable
fun ChannelLogo(channel: Channel, modifier: Modifier = Modifier, requestSizePx: Int? = null) {
    val context = LocalContext.current
    val sizePx = requestSizePx ?: with(LocalDensity.current) { 220.dp.roundToPx() }
    if (channel.logoUrl == null) {
        Initials(channel.name, modifier)
        return
    }
    val request = remember(channel.logoUrl, sizePx) {
        ImageRequest.Builder(context)
            .data(channel.logoUrl)
            .size(sizePx, sizePx * 9 / 16)
            .crossfade(false)
            .build()
    }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = channel.name,
        contentScale = ContentScale.Fit,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize()) },
        error = { Initials(channel.name, Modifier.fillMaxSize()) },
    )
}

@Composable
private fun Initials(name: String, modifier: Modifier) {
    val initials = name.split(' ', '-', '.').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            initials.ifEmpty { "TV" },
            style = if (LocalKbLayout.current.compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
            color = KbColors.ElectricBlueLight,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun NumberBadge(number: Int) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(number.toString(), style = MaterialTheme.typography.labelSmall, color = KbColors.TextSecondary)
    }
}

@Composable
fun StatusDot(status: ChannelStatus) {
    val color = statusColor(status) ?: return
    Box(Modifier.size(9.dp).clip(CircleShape).background(color))
}

fun statusColor(status: ChannelStatus): Color? = when (status) {
    ChannelStatus.PLAYABLE -> KbColors.Success
    ChannelStatus.PENDING -> null
    ChannelStatus.GEO_BLOCKED -> KbColors.Warning
    ChannelStatus.AUTH_REQUIRED, ChannelStatus.UNSUPPORTED -> KbColors.Error
    ChannelStatus.UNREACHABLE -> KbColors.TextMuted
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(KbColors.Live).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
        Text("EN VIVO", style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
fun StatusChip(status: ChannelStatus, modifier: Modifier = Modifier) {
    val color = statusColor(status) ?: KbColors.TextSecondary
    Box(
        modifier.clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxSize().background(KbColors.AccentGradient))
    }
}
