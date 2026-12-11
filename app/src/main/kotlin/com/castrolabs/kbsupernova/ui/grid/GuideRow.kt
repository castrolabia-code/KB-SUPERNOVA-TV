package com.castrolabs.kbsupernova.ui.grid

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.core.model.Programme
import com.castrolabs.kbsupernova.ui.components.ChannelLogo
import com.castrolabs.kbsupernova.ui.components.ProgressLine
import com.castrolabs.kbsupernova.ui.components.StatusDot
import com.castrolabs.kbsupernova.ui.theme.KbColors
import com.castrolabs.kbsupernova.ui.components.KbIcon
import com.castrolabs.kbsupernova.ui.components.KbIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RowShape = RoundedCornerShape(12.dp)
private val hhmm = SimpleDateFormat("HH:mm", Locale.getDefault())

/** Fila de la grilla tradicional: número, logo, nombre y programación (si existe). */
@Composable
fun GuideRow(
    channel: Channel,
    programmes: List<Programme>?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isFavorite: Boolean = false,
    isCurrent: Boolean = false,
    now: Long = System.currentTimeMillis(),
) {
    val compact = LocalKbLayout.current.compact
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.touchClick(onClick, onLongClick).fillMaxWidth().height(if (compact) 72.dp else 76.dp),
        shape = ClickableSurfaceDefaults.shape(RowShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isCurrent) KbColors.Accent.copy(alpha = 0.18f) else KbColors.Surface.copy(alpha = 0.75f),
            focusedContainerColor = KbColors.SurfaceHigh,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, KbColors.Accent), shape = RowShape),
        ),
    ) {
        if (compact) {
            CompactGuideRow(channel, programmes, isFavorite, now)
            return@Surface
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (channel.number > 0) channel.number.toString() else "",
                modifier = Modifier.width(52.dp),
                style = MaterialTheme.typography.titleMedium,
                color = KbColors.TextMuted,
            )
            Box(Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.04f))) {
                ChannelLogo(channel, Modifier.fillMaxSize().padding(6.dp), requestSizePx = 192)
            }
            Column(Modifier.width(260.dp).padding(start = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isFavorite) KbIcon(KbIcons.Star, KbColors.Accent2, size = 16.dp)
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, color = KbColors.TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    StatusDot(channel.status)
                }
                Text(
                    listOfNotNull(channel.countryCode?.uppercase(), channel.categories.firstOrNull()?.displayName, channel.quality)
                        .joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = KbColors.TextMuted, maxLines = 1,
                )
            }
            ProgrammeCells(programmes, now, Modifier.weight(1f).padding(start = 12.dp))
        }
    }
}

/** Versión para celular: número y logo a la izquierda; nombre, datos y "ahora" apilados. */
@Composable
private fun CompactGuideRow(channel: Channel, programmes: List<Programme>?, isFavorite: Boolean, now: Long) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(84.dp).height(48.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.04f))) {
            ChannelLogo(channel, Modifier.fillMaxSize().padding(5.dp), requestSizePx = 168)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (channel.number > 0) Text("${channel.number}", style = MaterialTheme.typography.labelLarge, color = KbColors.TextMuted)
                Text(channel.name, style = MaterialTheme.typography.titleMedium, color = KbColors.TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (isFavorite) KbIcon(KbIcons.Star, KbColors.Accent2, size = 16.dp)
                StatusDot(channel.status)
            }
            val current = programmes?.firstOrNull { it.isAiring(now) }
            Text(
                current?.let { "Ahora: ${it.title}" }
                    ?: listOfNotNull(channel.countryCode?.uppercase(), channel.categories.firstOrNull()?.displayName, channel.quality)
                        .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = KbColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProgrammeCells(programmes: List<Programme>?, now: Long, modifier: Modifier) {
    val current = programmes?.firstOrNull { it.isAiring(now) }
    val next = programmes?.firstOrNull { it.startMillis > now }
    if (current == null && next == null) {
        Text("Sin información de programación", modifier = modifier, color = KbColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        return
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1.3f)) {
            if (current != null) {
                Text(current.title, color = KbColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${hhmm.format(Date(current.startMillis))}–${hhmm.format(Date(current.endMillis))}",
                        color = KbColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                    ProgressLine(current.progress(now), Modifier.width(120.dp))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            if (next != null) {
                Text("A continuación", color = KbColors.TextMuted, style = MaterialTheme.typography.labelSmall)
                Text("${hhmm.format(Date(next.startMillis))} ${next.title}", color = KbColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
