package com.castrolabs.kbsupernova.ui.favorites

import com.castrolabs.kbsupernova.ui.theme.LocalKbLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.castrolabs.kbsupernova.KbApplication
import com.castrolabs.kbsupernova.PlaybackQueue
import com.castrolabs.kbsupernova.core.data.DataGraph
import com.castrolabs.kbsupernova.core.model.Channel
import com.castrolabs.kbsupernova.ui.components.ChannelLogo
import com.castrolabs.kbsupernova.ui.components.KbButton
import com.castrolabs.kbsupernova.ui.components.StatusChip
import com.castrolabs.kbsupernova.ui.theme.KbColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FavoritesViewModel(private val graph: DataGraph, private val queue: PlaybackQueue) : ViewModel() {
    val favorites = graph.favorites.observeFavorites().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun move(c: Channel, delta: Int) = viewModelScope.launch { graph.favorites.move(c.key, delta) }
    fun remove(c: Channel) = viewModelScope.launch { graph.favorites.remove(c.key) }
    fun prepareQueue() = queue.set(favorites.value.map { it.key })

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as KbApplication
                FavoritesViewModel(app.dataGraph, app.playbackQueue)
            }
        }
    }
}

/** Gestión de MIS FAVORITOS: abrir, reordenar y quitar. */
@Composable
fun FavoritesScreen(onBack: () -> Unit, onPlay: (String) -> Unit, vm: FavoritesViewModel = viewModel(factory = FavoritesViewModel.Factory)) {
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val layout = LocalKbLayout.current
    LazyColumn(
        Modifier.fillMaxSize().background(KbColors.BackdropGradient).testTag("favorites"),
        contentPadding = if (layout.compact) PaddingValues(horizontal = 12.dp, vertical = 14.dp) else PaddingValues(horizontal = 72.dp, vertical = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (layout.compact) KbButton("Volver", onBack, icon = "←", iconOnly = true, modifier = Modifier.padding(end = 12.dp))
                Text("Mis favoritos", style = if (layout.compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                    color = KbColors.TextPrimary, modifier = Modifier.weight(1f))
                if (!layout.compact) KbButton("Volver", onBack, icon = "←")
            }
            Text("Usá ▲ ▼ para cambiar el orden. El orden se refleja en la pantalla principal.", color = KbColors.TextSecondary,
                modifier = Modifier.padding(top = 8.dp))
        }
        if (favorites.isEmpty()) item {
            Text(
                if (layout.touch) "Todavía no agregaste favoritos. Mantené presionado un canal para agregarlo."
                else "Todavía no agregaste favoritos. Mantené presionado OK sobre un canal para agregarlo.",
                color = KbColors.TextSecondary,
            )
        }
        itemsIndexed(favorites, key = { _, c -> c.key }) { i, c ->
            if (layout.compact) {
                CompactFavorite(i, c, onPlay = { vm.prepareQueue(); onPlay(c.key) }, onMove = { d -> vm.move(c, d) }, onRemove = { vm.remove(c) })
                return@itemsIndexed
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KbColors.Surface.copy(alpha = 0.7f)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("${i + 1}", style = MaterialTheme.typography.titleLarge, color = KbColors.TextMuted, modifier = Modifier.width(36.dp))
                Box(Modifier.width(112.dp).height(63.dp).clip(RoundedCornerShape(8.dp)).background(KbColors.SurfaceHigh)) {
                    ChannelLogo(c, Modifier.fillMaxSize().padding(8.dp), requestSizePx = 224)
                }
                Text(c.name, style = MaterialTheme.typography.titleLarge, color = KbColors.TextPrimary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                StatusChip(c.status)
                KbButton("Ver", { vm.prepareQueue(); onPlay(c.key) }, icon = "▶")
                KbButton("Subir", { vm.move(c, -1) }, icon = "▲", modifier = Modifier.testTag("up:${c.key}"))
                KbButton("Bajar", { vm.move(c, 1) }, icon = "▼")
                KbButton("Quitar", { vm.remove(c) }, icon = "✕")
            }
        }
    }
}

@Composable
private fun CompactFavorite(index: Int, c: Channel, onPlay: () -> Unit, onMove: (Int) -> Unit, onRemove: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(KbColors.Surface.copy(alpha = 0.7f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${index + 1}", style = MaterialTheme.typography.titleMedium, color = KbColors.TextMuted)
            Box(Modifier.width(84.dp).height(48.dp).clip(RoundedCornerShape(8.dp)).background(KbColors.SurfaceHigh)) {
                ChannelLogo(c, Modifier.fillMaxSize().padding(6.dp), requestSizePx = 168)
            }
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, color = KbColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                StatusChip(c.status)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KbButton("Ver", onPlay, icon = "▶")
            KbButton("Subir", { onMove(-1) }, icon = "▲", iconOnly = true, modifier = Modifier.testTag("up:${c.key}"))
            KbButton("Bajar", { onMove(1) }, icon = "▼", iconOnly = true)
            KbButton("Quitar", onRemove, icon = "✕", iconOnly = true)
        }
    }
}
