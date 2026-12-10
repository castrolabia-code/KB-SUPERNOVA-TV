package com.castrolabs.kbsupernova.ui.components

import androidx.compose.ui.text.style.TextOverflow
import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.ui.theme.KbColors

/** Carrusel horizontal virtualizado (sólo compone las tarjetas visibles). */
@Composable
fun SectionRow(
    title: String,
    channels: List<Channel>,
    favoriteKeys: Set<String>,
    onChannelClick: (Channel, List<Channel>) -> Unit,
    onChannelLongClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onFocusChannel: (Channel) -> Unit = {},
    trailing: (@Composable () -> Unit)? = null,
    firstItemModifier: Modifier = Modifier,
) {
    val layout = LocalKbLayout.current
    Column(modifier.testTag("row:$title")) {
        Row(
            Modifier.padding(start = layout.hPad, end = layout.hPad, bottom = if (layout.compact) 4.dp else 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = if (layout.compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                color = KbColors.TextPrimary, maxLines = 1)
            Text("${channels.size}", style = MaterialTheme.typography.labelLarge, color = KbColors.TextMuted)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = KbColors.TextMuted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = layout.hPad, vertical = if (layout.compact) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(layout.cardSpacing),
        ) {
            itemsIndexed(channels, key = { _, c -> c.key }) { index, channel ->
                ChannelCard(
                    channel = channel,
                    isFavorite = channel.key in favoriteKeys,
                    onClick = { onChannelClick(channel, channels) },
                    onLongClick = { onChannelLongClick(channel) },
                    onFocused = { onFocusChannel(channel) },
                    modifier = (if (index == 0) firstItemModifier else Modifier).testTag("card:${channel.key}"),
                )
            }
            if (trailing != null) item { trailing() }
        }
    }
}
